import { expect, test, type Page } from '@playwright/test';
import { execFileSync, spawn } from 'node:child_process';
import { createPublicKey, randomUUID, verify } from 'node:crypto';
import { existsSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { request as https } from 'node:https';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

// Classroom track C-4 and C-5b against the running insecure-test server with a rules signing key: the server signs a
// device's effective rules, the signature verifies with the public key, 304 while unchanged; the real Go agent (Linux
// build) enrolls, installs the public key, fetches and verifies the rules and keeps them. C-6: the heartbeat stores the
// applied checksum, answers policyChanged, turns agent events into history, the room page shows the live status, and
// the Go agent gets a new rule version within one heartbeat. Applying rules in browsers needs Windows (D-169) and is
// not checked here. Nothing is mocked.
const accounts = process.env.CLASSGUARD_E2E_ACCOUNTS;
const agentName = process.env.CLASSGUARD_E2E_AGENT_NAME;
const publicKeyFile = process.env.CLASSGUARD_E2E_RULES_PUBLIC_KEY;
const agentBinary = process.env.CLASSGUARD_E2E_AGENT_BIN;
const agentCa = process.env.CLASSGUARD_E2E_AGENT_CA;
test.skip(!accounts || !agentName || !publicKeyFile, 'CLASSGUARD_E2E_ACCOUNTS, _AGENT_NAME or _RULES_PUBLIC_KEY is not set');
test.describe.configure({ mode: 'serial' });

const base = new URL(process.env.CLASSGUARD_E2E_URL ?? 'https://localhost:8443');
const password = (name: string) => readFileSync(join(accounts!, `${name}-password`), 'utf8').trim();
const tag = randomUUID().slice(0, 6);
const roomName = `Rules room ${tag}`;
type Key = { key: string; cert: string; publicKey: string };
type Answer = { status: number; headers: Record<string, string | string[] | undefined>; text: string };
const run: { roomId?: string; device?: string; key?: Key; checksum?: string; breaks?: string } = {};

function deviceKey(): Key {
  const dir = mkdtempSync(join(tmpdir(), 'cg-device-'));
  try {
    execFileSync('openssl', ['req', '-x509', '-newkey', 'ec', '-pkeyopt', 'ec_paramgen_curve:P-256', '-nodes', '-keyout',
      join(dir, 'k.pem'), '-out', join(dir, 'c.pem'), '-days', '2', '-subj', '/CN=classguard-device'], { stdio: 'ignore' });
    const cert = readFileSync(join(dir, 'c.pem'), 'utf8');
    return { key: readFileSync(join(dir, 'k.pem'), 'utf8'), cert,
      publicKey: createPublicKey(cert).export({ type: 'spki', format: 'der' }).toString('base64') };
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
}

/** One request on the agent TLS name, optionally with a device key. */
function agent(method: string, path: string, tls?: Key, body?: unknown, headers: Record<string, string> = {}): Promise<Answer> {
  const data = body === undefined ? '' : JSON.stringify(body);
  return new Promise((resolve, reject) => {
    const req = https({
      host: base.hostname === 'localhost' ? '127.0.0.1' : base.hostname, port: Number(base.port || 443),
      servername: agentName, method, path, key: tls?.key, cert: tls?.cert, rejectUnauthorized: false, agent: false,
      headers: { Host: agentName, ...(data ? { 'Content-Type': 'application/json', 'Content-Length': Buffer.byteLength(data) } : {}), ...headers },
    }, (res) => {
      let text = '';
      res.setEncoding('utf8');
      res.on('data', (c) => (text += c));
      res.on('end', () => resolve({ status: res.statusCode ?? 0, headers: res.headers, text }));
    });
    req.on('error', reject);
    req.end(data);
  });
}

async function signIn(page: Page) {
  await page.goto('/devices');
  await page.getByLabel('Organization sign-in name').fill('e2e-school');
  await page.getByLabel('E-mail address').fill('owner@e2e.test');
  await page.getByLabel('Password').fill(password('owner'));
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: 'Devices', level: 1 })).toBeVisible();
}

async function api<T>(page: Page, method: string, path: string, data?: unknown, status = 200): Promise<T> {
  const answer = await page.request.fetch(path, { method, data, headers: { Origin: new URL(page.url()).origin } });
  expect(answer.status(), `${method} ${path}: ${await answer.text()}`).toBe(status);
  return (answer.status() === 204 ? undefined : await answer.json()) as T;
}

async function token(page: Page): Promise<string> {
  const created = await api<{ tokens: { token: string }[] }>(page, 'POST', '/api/v1/enrollment-tokens', { count: 1, label: `Rules ${tag}` }, 201);
  return created.tokens[0].token;
}

async function publishedSet(page: Page, name: string, mode: string, domains: string[], pages: string[]): Promise<string> {
  const set = await api<{ id: string; revision: number }>(page, 'POST', '/api/v1/site-rules', { name, mode }, 201);
  const changed = await api<{ revision: number }>(page, 'PATCH', `/api/v1/site-rules/${set.id}`, { domains, pages, revision: set.revision });
  await api(page, 'POST', `/api/v1/site-rules/${set.id}/versions`, { revision: changed.revision }, 201);
  return set.id;
}

/** ISO weekday in Tashkent now (the organization's default time zone). */
function weekdayInTashkent(): number {
  const day = new Intl.DateTimeFormat('en-US', { timeZone: 'Asia/Tashkent', weekday: 'short' }).format(new Date());
  return ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'].indexOf(day) + 1;
}

test('the server signs the rules of an enrolled device in a room; they verify with the public key; 304 while unchanged', async ({ page }) => {
  await signIn(page);
  run.key = deviceKey();
  const enrolled = await agent('POST', '/agent/v1/enroll', run.key, { token: await token(page), publicKey: run.key.publicKey,
    name: `Rules-PC-${tag}`, os: 'windows', agentVersion: '0.0.0-e2e', keyProtection: 'file' });
  expect(enrolled.status, enrolled.text).toBe(201);
  run.device = JSON.parse(enrolled.text).deviceId as string;

  // Before the room: a document without rules.
  const empty = await agent('GET', '/agent/v1/rules', run.key);
  expect(empty.status, empty.text).toBe(200);
  expect(JSON.parse(Buffer.from(JSON.parse(empty.text).document, 'base64').toString('utf8')).room).toBeNull();

  const breaks = await publishedSet(page, `Breaks ${tag}`, 'block', ['games.example'], ['youtube.com/shorts']);
  const lessons = await publishedSet(page, `Lessons ${tag}`, 'allow_only', ['kundalik.com'], []);
  const branch = await api<{ id: string }>(page, 'POST', '/api/v1/branches', { name: `Rules branch ${tag}` }, 201);
  const room = await api<{ id: string }>(page, 'POST', `/api/v1/branches/${branch.id}/rooms`, { name: roomName }, 201);
  run.roomId = room.id;
  run.breaks = breaks;
  await api(page, 'POST', `/api/v1/rooms/${room.id}/devices`, { add: [run.device] });
  await api(page, 'PUT', `/api/v1/site-rules/${breaks}/rooms`, { roomIds: [room.id] });
  const weekday = weekdayInTashkent();
  await api(page, 'PUT', `/api/v1/rooms/${room.id}/timetable`, {
    lessons: [{ weekday, start: '00:00', end: '23:59', ruleSetId: lessons }], revision: 0 });

  const answer = await agent('GET', '/agent/v1/rules', run.key);
  expect(answer.status, answer.text).toBe(200);
  expect(answer.headers['cache-control']).toBe('no-store');
  const body = JSON.parse(answer.text) as { format: number; keyId: string; checksum: string; document: string; signature: string };
  expect(answer.headers.etag).toBe(`"${body.checksum}"`);
  const document = Buffer.from(body.document, 'base64');
  const publicKey = createPublicKey(readFileSync(publicKeyFile!, 'utf8'));
  expect(verify(null, document, publicKey, Buffer.from(body.signature, 'base64'))).toBe(true);
  const forged = Buffer.from(document);
  forged[forged.length - 3] ^= 1;
  expect(verify(null, forged, publicKey, Buffer.from(body.signature, 'base64'))).toBe(false);
  const doc = JSON.parse(document.toString('utf8'));
  expect(doc.deviceId).toBe(run.device);
  expect(doc.room).toEqual({ id: room.id, name: roomName });
  expect(doc.timeZone).toBe('Asia/Tashkent');
  expect(doc.outsideLessons).toBe(`${breaks}/1`);
  expect(doc.lessons).toEqual([{ weekday, start: '00:00', end: '23:59', ruleSet: `${lessons}/1` }]);
  expect(doc.ruleSets[`${breaks}/1`]).toEqual({ name: `Breaks ${tag}`, mode: 'block', domains: ['games.example'], pages: ['youtube.com/shorts'] });
  expect(doc.ruleSets[`${lessons}/1`].mode).toBe('allow_only');
  run.checksum = body.checksum;

  const unchanged = await agent('GET', '/agent/v1/rules', run.key, undefined, { 'If-None-Match': `"${body.checksum}"` });
  expect(unchanged.status).toBe(304);
  expect((await agent('GET', '/agent/v1/rules', deviceKey())).status).toBe(401);
  expect((await agent('GET', '/agent/v1/rules')).status).toBe(401);
  // Not on the console name.
  expect((await page.request.get('/agent/v1/rules')).status()).toBe(404);
});

test('the device page shows what the computer gets, signed', async ({ page }) => {
  await signIn(page);
  await page.goto(`/devices/${run.device}`);
  const section = page.getByRole('region', { name: 'Website rules on this computer' });
  await expect(section.getByTestId('rules-room')).toHaveText(roomName);
  await expect(section).toContainText(`Breaks ${tag} (version 1, block`);
  await expect(section.getByTestId('rules-signature')).toContainText(`checksum ${run.checksum!.slice(0, 12)}`);
  await expect(section.getByTestId('rules-signature')).toContainText('Signed with key');
});

async function publishNewVersion(page: Page, id: string, domains: string[]) {
  const set = await api<{ revision: number }>(page, 'GET', `/api/v1/site-rules/${id}`);
  const changed = await api<{ revision: number }>(page, 'PATCH', `/api/v1/site-rules/${id}`, { domains, revision: set.revision });
  await api(page, 'POST', `/api/v1/site-rules/${id}/versions`, { revision: changed.revision }, 201);
}

const beat = (body: Record<string, unknown>) => agent('POST', '/agent/v1/heartbeat', run.key,
  { agentVersion: '0.0.0-e2e', ...body });

test('C-6: the heartbeat stores the applied rules, says policyChanged, and agent events become history', async ({ page }) => {
  await signIn(page);
  const stale = await beat({ policyChecksum: 'f'.repeat(64) });
  expect(stale.status, stale.text).toBe(200);
  expect(JSON.parse(stale.text).policyChanged).toBe(true);
  let live = await api<{ items: { id: string; rules: string; online: boolean }[] }>(page, 'GET', `/api/v1/rooms/${run.roomId}/live`);
  expect(live.items.find((d) => d.id === run.device)).toMatchObject({ rules: 'outdated', online: true });

  const current = await beat({ policyChecksum: run.checksum, sessionAccount: 'LAB\\student', sessionAccountAdmin: false,
    events: [{ type: 'browsers_stopped', processes: ['opera.exe'] }, { type: 'rules_refused', reason: 'older' }] });
  expect(JSON.parse(current.text).policyChanged).toBe(false);
  live = await api(page, 'GET', `/api/v1/rooms/${run.roomId}/live`);
  expect(live.items.find((d) => d.id === run.device)).toMatchObject({ rules: 'current', online: true,
    session: { account: 'LAB\\student', administrator: false } });
  const bad = await beat({ events: [{ type: 'browsers_stopped', processes: ['a\nb'] }] });
  expect(bad.status).toBe(422);

  // The room page shows it, the device page says the rules are applied, the history has the events.
  await page.goto(`/rooms/${run.roomId}`);
  const row = page.getByRole('row').filter({ has: page.getByRole('link', { name: `Rules-PC-${tag}` }) });
  await expect(row).toContainText('LAB\\student');
  await expect(row).toContainText('Applied');
  await page.goto(`/devices/${run.device}`);
  await expect(page.getByTestId('rules-applied')).toContainText('On the computer: applied since');
  await expect(page.getByText('Other browsers stopped while website rules are active: opera.exe.')).toBeVisible();
  await expect(page.getByText('The computer refused new website rules: they are older than the rules applied.')).toBeVisible();

  // A new version: the applied rules are older now, and the next heartbeat says policyChanged.
  await publishNewVersion(page, run.breaks!, ['games.example', 'cards.example']);
  await page.goto(`/rooms/${run.roomId}`);
  await expect(row).toContainText('Older rules');
  expect(JSON.parse((await beat({ policyChecksum: run.checksum })).text).policyChanged).toBe(true);
});

test('the Go agent enrolls with the public key, fetches and verifies the rules and keeps them', async ({ page }) => {
  test.setTimeout(120_000);
  test.skip(!agentBinary || !agentCa, 'CLASSGUARD_E2E_AGENT_BIN or CLASSGUARD_E2E_AGENT_CA is not set');
  await signIn(page);
  const dir = join(mkdtempSync(join(tmpdir(), 'cg-agent-')), 'data');
  const tokenFile = join(dir + '-token');
  writeFileSync(tokenFile, await token(page) + '\n', { mode: 0o600 });
  const server = `${agentName}:${base.port || 443}`;
  const address = `${base.hostname === 'localhost' ? '127.0.0.1' : base.hostname}:${base.port || 443}`;
  const out = execFileSync(agentBinary!, ['enroll', '-server', server, '-address', address, '-ca', agentCa!, '-token-file',
    tokenFile, '-data', dir, '-name', `Go-PC-${tag}`, '-rules-key', publicKeyFile!], { encoding: 'utf8' });
  expect(out).toMatch(/^enrolled: device [0-9a-f-]{36}/);
  const device = JSON.parse(readFileSync(join(dir, 'state.json'), 'utf8')).deviceId as string;
  await api(page, 'POST', `/api/v1/rooms/${run.roomId}/devices`, { add: [device] });

  const child = spawn(agentBinary!, ['run', '-data', dir], { stdio: ['ignore', 'ignore', 'pipe'] });
  let log = '';
  child.stderr.on('data', (c) => (log += c));
  await expect.poll(() => log, { timeout: 20_000 }).toContain('msg="new rules"');
  // C-6 (CT-3): a new version reaches the agent with the next heartbeat (about 30 s), not with its 2-minute poll.
  const before = (log.match(/msg="new rules"/g) ?? []).length;
  const changedAt = Date.now();
  await publishNewVersion(page, run.breaks!, ['games.example', 'cards.example', 'dice.example']);
  await expect.poll(() => (log.match(/msg="new rules"/g) ?? []).length, { timeout: 60_000, intervals: [1000] })
    .toBe(before + 1);
  expect(Date.now() - changedAt).toBeLessThan(60_000);
  child.kill('SIGTERM');
  expect(log).toContain(`room="${roomName}"`);
  expect(log).not.toContain('rules refused');
  // Linux build: browsers are not managed here; the rules are kept for offline use.
  expect(log).toContain('browser policies not applied');
  expect(existsSync(join(dir, 'rules.json'))).toBe(true);
  // The heartbeat made the device active.
  const details = await api<{ state: string }>(page, 'GET', `/api/v1/devices/${device}`);
  expect(details.state).toBe('active');
  rmSync(join(dir, '..'), { recursive: true, force: true });
  rmSync(tokenFile, { force: true });
});
