import { expect, test, type Page } from '@playwright/test';
import { execFileSync } from 'node:child_process';
import { createPublicKey } from 'node:crypto';
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { request as https } from 'node:https';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

// M4-1: real device enrollment (FR-DEV-002, D-110 A, D-156, D-158, D-159, D-160, PA-11) against the running server
// and PostgreSQL. The "agent" here is a test client, not the ClassGuard agent (which does not exist, M4-2): it makes
// its own P-256 device key, presents it as a self-signed certificate in TLS on the agent name, and posts the token.
// Nothing is mocked. The network limit of D-159 is in memory: a second run needs a restarted server.
const accounts = process.env.CLASSGUARD_E2E_ACCOUNTS;
const agentName = process.env.CLASSGUARD_E2E_AGENT_NAME;
// Optional: psql arguments for a superuser connection to the scratch database, to age one token (expiry check).
const psqlArgs = process.env.CLASSGUARD_E2E_PSQL;
const evidence = process.env.CLASSGUARD_E2E_EVIDENCE;
test.skip(!accounts || !agentName, 'CLASSGUARD_E2E_ACCOUNTS or CLASSGUARD_E2E_AGENT_NAME is not set');
test.describe.configure({ mode: 'serial' });

const base = new URL(process.env.CLASSGUARD_E2E_URL ?? 'https://localhost:8443');
const password = (name: string) => readFileSync(join(accounts!, `${name}-password`), 'utf8').trim();
const tag = Date.now().toString(36);
const label = `Lab ${tag}`;
const pc = `Lab-PC-${tag}`;
const seen: string[] = [];

type Key = { key: string; cert: string; publicKey: string };
type Answer = { status: number; headers: Record<string, string | string[] | undefined>; body: Record<string, unknown> };

function deviceKey(algorithm: 'p256' | 'rsa' = 'p256'): Key {
  const dir = mkdtempSync(join(tmpdir(), 'cg-device-'));
  try {
    const newKey = algorithm === 'p256' ? ['-newkey', 'ec', '-pkeyopt', 'ec_paramgen_curve:P-256'] : ['-newkey', 'rsa:2048'];
    execFileSync('openssl', ['req', '-x509', ...newKey, '-nodes', '-keyout', join(dir, 'k.pem'), '-out',
      join(dir, 'c.pem'), '-days', '2', '-subj', '/CN=classguard-device'], { stdio: 'ignore' });
    const cert = readFileSync(join(dir, 'c.pem'), 'utf8');
    const publicKey = createPublicKey(cert).export({ type: 'spki', format: 'der' }).toString('base64');
    seen.push(publicKey);
    return { key: readFileSync(join(dir, 'k.pem'), 'utf8'), cert, publicKey };
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
}

/** One request on the agent TLS name (SNI and Host), optionally presenting a device key. */
function agent(body: unknown, tls?: Key, path = '/agent/v1/enroll'): Promise<Answer> {
  const data = JSON.stringify(body);
  return new Promise((resolve, reject) => {
    const req = https({
      host: base.hostname === 'localhost' ? '127.0.0.1' : base.hostname,
      port: Number(base.port || 443),
      servername: agentName,
      method: 'POST',
      path,
      headers: { Host: agentName, 'Content-Type': 'application/json', 'Content-Length': Buffer.byteLength(data) },
      key: tls?.key,
      cert: tls?.cert,
      rejectUnauthorized: false,
      agent: false,
    }, (res) => {
      let text = '';
      res.setEncoding('utf8');
      res.on('data', (c) => (text += c));
      res.on('end', () => resolve({ status: res.statusCode ?? 0, headers: res.headers,
        body: text ? JSON.parse(text) : {} }));
    });
    req.on('error', reject);
    req.end(data);
  });
}

const facts = (token: string, key: Key, name = pc) => ({
  token, publicKey: key.publicKey, name, os: 'linux', osVersion: '24.04', agentVersion: '0.0.0-e2e',
  keyProtection: 'file',
});

async function signIn(page: Page, email: string, account: string, organization = 'e2e-school') {
  await page.goto('/devices');
  await expect(page).toHaveURL(/\/sign-in$/);
  await page.getByLabel('Organization sign-in name').fill(organization);
  await page.getByLabel('E-mail address').fill(email);
  await page.getByLabel('Password').fill(password(account));
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: 'Devices', level: 1 })).toBeVisible();
}

const origin = (page: Page) => ({ Origin: new URL(page.url()).origin });

async function newTokens(page: Page, count: number, tokenLabel = label): Promise<{ id: string; token: string }[]> {
  const answer = await page.request.post('/api/v1/enrollment-tokens', { data: { count, label: tokenLabel },
    headers: origin(page) });
  expect(answer.status()).toBe(201);
  const tokens = (await answer.json()).tokens as { id: string; token: string }[];
  seen.push(...tokens.map((t) => t.token));
  return tokens;
}

type Listed = { id: string; state: string; deviceId: string | null; usedAt: string | null };
async function tokenRow(page: Page, id: string): Promise<Listed> {
  const items = (await (await page.request.get('/api/v1/enrollment-tokens?limit=200')).json()).items as Listed[];
  return items.find((t) => t.id === id)!;
}

const run: { tokens: { id: string; token: string }[]; key?: Key; device?: string; fingerprint?: string;
  otherDevice?: string; revokedToken?: { id: string; token: string }; revokedKey?: Key } = { tokens: [] };

test('a device enrolls with a token: 201, pending, credential, token used and linked, visible in the console', async ({ page }) => {
  await signIn(page, 'admin@e2e.test', 'admin');
  run.tokens = await newTokens(page, 8);
  run.key = deviceKey();
  const [first] = run.tokens;

  const answer = await agent(facts(first!.token, run.key), run.key);
  expect(answer.status).toBe(201);
  expect(answer.headers['cache-control']).toContain('no-store');
  run.device = answer.body.deviceId as string;
  run.fingerprint = answer.body.fingerprint as string;
  expect(run.fingerprint).toMatch(/^[0-9a-f]{64}$/);
  const days = (new Date(answer.body.expiresAt as string).getTime() - Date.now()) / 86_400_000;
  expect(days).toBeGreaterThan(89.9);
  expect(days).toBeLessThan(90.1);
  expect(JSON.stringify(answer.body)).not.toContain(first!.token);

  const row = await tokenRow(page, first!.id);
  expect(row.state).toBe('used');
  expect(row.deviceId).toBe(run.device);

  // Console: the token links to its device; the device is pending with its credential metadata.
  await page.goto('/enrollment-tokens');
  await page.getByLabel('State').selectOption('used');
  const link = page.getByRole('link', { name: `Device enrolled with token ${label}` });
  await expect(link).toHaveAttribute('href', `/devices/${run.device}`);
  await link.click();
  await expect(page.getByRole('heading', { name: pc, level: 1 })).toBeVisible();
  await expect(page.getByRole('note')).toContainText('Enrolled, waiting for the first contact');
  const card = page.locator('.card').filter({ has: page.getByRole('heading', { name: 'Credential' }) });
  await expect(card.getByLabel('Key fingerprint')).toHaveText(run.fingerprint);
  await expect(card.locator('.badge-credential-valid')).toHaveText('Valid');
  await expect(card).not.toContainText(run.key.publicKey.slice(20, 60));

  await page.goto('/devices');
  await page.getByRole('button', { name: 'Pending enrollment' }).click();
  await expect(page).toHaveURL(/state=pending/);
  await expect(page.getByRole('link', { name: pc })).toHaveAttribute('href', `/devices/${run.device}`);
});

test('the same token and key again answers the same device (200), never a second one (PA-11)', async ({ page }) => {
  const again = await agent(facts(run.tokens[0]!.token, run.key!), run.key);
  expect(again.status).toBe(200);
  expect(again.body.deviceId).toBe(run.device);
  await signIn(page, 'admin@e2e.test', 'admin');
  const devices = (await (await page.request.get(`/api/v1/devices?search=${pc}&limit=200`)).json()).items;
  expect(devices).toHaveLength(1);
});

test('refusals: the same neutral 401 for a used token with another key, an unknown token, a cancelled token, a key in use, a key without proof', async ({ page }) => {
  await signIn(page, 'admin@e2e.test', 'admin');
  const refused = async (body: unknown, tls?: Key) => {
    const answer = await agent(body, tls);
    expect(answer.status).toBe(401);
    expect(answer.body.code).toBe('credential_refused');
    expect(answer.headers['cache-control']).toContain('no-store');
    return answer;
  };
  const other = deviceKey();
  // Replay of a used token by someone else.
  await refused(facts(run.tokens[0]!.token, other), other);
  // Unknown token.
  await refused(facts('A'.repeat(43), other), other);
  // Cancelled token.
  const cancelled = run.tokens[1]!;
  expect((await page.request.delete(`/api/v1/enrollment-tokens/${cancelled.id}`, { headers: origin(page) })).status())
    .toBe(204);
  await refused(facts(cancelled.token, other), other);
  // A key that already belongs to a device, with a fresh token.
  await refused(facts(run.tokens[2]!.token, run.key!), run.key);
  // A key in the body that the connection did not prove: no client certificate, then another certificate (both
  // refused and recorded as key_not_proven, D-160).
  await refused(facts(run.tokens[2]!.token, other));
  await refused(facts(run.tokens[2]!.token, other), run.key);
  // None of these used the fresh token.
  expect((await tokenRow(page, run.tokens[2]!.id)).state).toBe('open');
  // An RSA key is refused already in TLS on the agent name (D-156): no answer at all.
  await expect(agent(facts(run.tokens[2]!.token, other), deviceKey('rsa'))).rejects.toThrow();
  // Invalid facts are 422 with the field and do not use the token.
  const invalid = await agent({ ...facts(run.tokens[2]!.token, other), os: 'beos' }, other);
  expect(invalid.status).toBe(422);
  expect(invalid.body.field).toBe('os');
  expect((await tokenRow(page, run.tokens[2]!.id)).state).toBe('open');
});

test('an expired token is refused', async ({ page }) => {
  test.skip(!psqlArgs, 'CLASSGUARD_E2E_PSQL is not set: no way to age a token');
  const aged = run.tokens[3]!;
  execFileSync('psql', [...psqlArgs!.split(' '), '-v', 'ON_ERROR_STOP=1', '-qc',
    `UPDATE app.enrollment_token SET created_at = created_at - interval '25 hours', expires_at = expires_at - interval '25 hours' WHERE id = '${aged.id}'`]);
  await signIn(page, 'admin@e2e.test', 'admin');
  expect((await tokenRow(page, aged.id)).state).toBe('expired');
  const key = deviceKey();
  const answer = await agent(facts(aged.token, key), key);
  expect(answer.status).toBe(401);
  expect(answer.body.code).toBe('credential_refused');
});

test('two agents race for one token: exactly one device, the other is refused', async ({ page }) => {
  const race = run.tokens[4]!;
  const a = deviceKey();
  const b = deviceKey();
  const answers = await Promise.all([agent(facts(race.token, a, `Race-${tag}-A`), a),
    agent(facts(race.token, b, `Race-${tag}-B`), b)]);
  expect(answers.map((x) => x.status).sort()).toEqual([201, 401]);
  await signIn(page, 'admin@e2e.test', 'admin');
  const winner = answers.find((x) => x.status === 201)!.body.deviceId;
  expect((await tokenRow(page, race.id)).deviceId).toBe(winner);
  const names = ((await (await page.request.get(`/api/v1/devices?search=Race-${tag}&limit=200`)).json()).items as
    { name: string }[]).map((d) => d.name);
  expect(names).toHaveLength(1);
});

test('tenant isolation: a token of another organization enrolls only there; neither side sees the other', async ({ page }) => {
  await signIn(page, 'other@e2e.test', 'other', 'e2e-other');
  const [foreign] = await newTokens(page, 1, 'Other lab');
  const key = deviceKey();
  const answer = await agent(facts(foreign!.token, key, 'Other-PC'), key);
  expect(answer.status).toBe(201);
  run.otherDevice = answer.body.deviceId as string;
  expect((await page.request.get(`/api/v1/devices/${run.otherDevice}`)).status()).toBe(200);
  expect((await page.request.get(`/api/v1/devices/${run.device}`)).status()).toBe(404);

  await page.getByRole('button', { name: 'Sign out' }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Sign out' }).click();
  await signIn(page, 'admin@e2e.test', 'admin');
  expect((await page.request.get(`/api/v1/devices/${run.otherDevice}`)).status()).toBe(404);
  const ours = (await (await page.request.get('/api/v1/devices?limit=200')).json()).items as { id: string }[];
  expect(ours.map((d) => d.id)).not.toContain(run.otherDevice);
});

test('after revocation the repeat is refused and the credential is shown as ended (PA-11)', async ({ page }) => {
  await signIn(page, 'admin@e2e.test', 'admin');
  run.revokedToken = run.tokens[5]!;
  run.revokedKey = deviceKey();
  const enrolled = await agent(facts(run.revokedToken.token, run.revokedKey, 'Revoke-PC'), run.revokedKey);
  expect(enrolled.status).toBe(201);
  const id = enrolled.body.deviceId as string;

  await page.goto(`/devices/${id}`);
  await page.getByRole('button', { name: 'Revoke…' }).click();
  const dialog = page.getByRole('dialog', { name: 'Revoke device' });
  await dialog.getByLabel('Reason (required)').fill('E2E: lost device');
  await dialog.getByRole('button', { name: 'Revoke device' }).click();
  const card = page.locator('.card').filter({ has: page.getByRole('heading', { name: 'Credential' }) });
  await expect(card.locator('.badge-credential-ended')).toHaveText('Ended');
  await expect(card.getByText(/\(revoked\)/)).toBeVisible();

  const repeat = await agent(facts(run.revokedToken.token, run.revokedKey, 'Revoke-PC'), run.revokedKey);
  expect(repeat.status).toBe(401);
  expect(repeat.body.code).toBe('credential_refused');
});

test('audit: enrollment and every refusal are recorded with a reason, never with a token or key', async ({ page }) => {
  await signIn(page, 'owner@e2e.test', 'owner');
  type Event = { action: string; actor: { kind: string; id: string | null }; target: { id: string | null } | null;
    result: string };
  const events = async (query: string) =>
    (await (await page.request.get(`/api/v1/audit-events?${query}&limit=200`)).json()).items as Event[];
  const ofDevice = await events(`target=${run.tokens[0]!.id}`);
  expect(ofDevice.map((e) => e.action)).toEqual(expect.arrayContaining(['enrollment.token_created',
    'enrollment.token_used', 'enrollment.refused']));
  // D-160 proposal (plan §7 item 4): the repeat of the second test created no audit record.
  expect(ofDevice.map((e) => e.action)).not.toContain('enrollment.repeated');
  const enrolled = await events('action=device.enrolled');
  expect(enrolled.some((e) => e.actor.kind === 'device' && e.actor.id === run.device)).toBe(true);
  const refused = await events('action=enrollment.refused');
  // used (other key), cancelled, key in use, key not proven, revoked, the lost race; expired when psql is given.
  expect(refused.length).toBeGreaterThanOrEqual(6);
  expect(refused.every((e) => e.result === 'refused' && e.actor.kind === 'device')).toBe(true);
  // The reason is a detail of the record, not part of the console API: read it from the database when possible.
  if (psqlArgs) {
    const reasons = (log: string) => execFileSync('psql', [...psqlArgs.split(' '), '-Atc',
      `SELECT DISTINCT details->>'reason' FROM audit.${log} WHERE action = 'enrollment.refused' ORDER BY 1`],
    { encoding: 'utf8' }).trim().split('\n');
    expect(reasons('organization_record')).toEqual(expect.arrayContaining(['cancelled', 'expired', 'key_in_use',
      'key_not_proven', 'revoked', 'used']));
    expect(reasons('platform_record')).toEqual(['unknown']);
  }
  // The other organization's device and its records are not in this log.
  expect(JSON.stringify(enrolled)).not.toContain(run.otherDevice!);
  const all = JSON.stringify(await events('from=2000-01-01T00:00:00Z'));
  for (const value of seen) expect(all).not.toContain(value);
  if (evidence) writeFileSync(join(evidence, 'enrollment-secrets'), seen.join('\n') + '\n', { mode: 0o600 });
});

test('network limit (D-159): after 10 failures the address gets 429 with Retry-After, even with a valid token', async ({ page }) => {
  const key = deviceKey();
  let limited: Answer | undefined;
  for (let i = 0; i < 12 && !limited; i++) {
    const answer = await agent(facts('B'.repeat(42) + String(i % 10), key), key);
    if (answer.status === 429) limited = answer;
    else expect(answer.status).toBe(401);
  }
  expect(limited).toBeDefined();
  expect(limited!.body.code).toBe('limit_reached');
  expect(Number(limited!.headers['retry-after'])).toBeGreaterThan(0);
  const valid = await agent(facts(run.tokens[6]!.token, key), key);
  expect(valid.status).toBe(429);
  await signIn(page, 'admin@e2e.test', 'admin');
  expect((await tokenRow(page, run.tokens[6]!.id)).state).toBe('open');
  // The run leaves no open token behind.
  for (const t of run.tokens) {
    const row = await tokenRow(page, t.id);
    if (row.state === 'open' || row.state === 'expired')
      expect((await page.request.delete(`/api/v1/enrollment-tokens/${t.id}`, { headers: origin(page) })).status()).toBe(204);
  }
});

test('the agent route does not answer on the console name', async ({ page }) => {
  await signIn(page, 'admin@e2e.test', 'admin');
  const answer = await page.request.post('/agent/v1/enroll', { data: { token: run.tokens[7]!.token },
    headers: origin(page) });
  expect(answer.status()).toBe(404);
});
