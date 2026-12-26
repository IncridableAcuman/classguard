import { expect, test, type Page } from '@playwright/test';
import { execFileSync } from 'node:child_process';
import { createHash, createPublicKey } from 'node:crypto';
import { appendFileSync, mkdtempSync, readFileSync } from 'node:fs';
import { request as httpsRequest } from 'node:https';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

// Device enrollment (FR-DEV-002, M4-1: D-110 A, D-156, D-158 A, D-159, D-160) against the real server and PostgreSQL.
// The "agent" is a real TLS client with its own self-signed EC P-256 key (made by openssl), connecting to the agent TLS
// name; the console shows what the server stored. Needs the server started with the agent name (see
// docs/implementation/M4_1_DEVICE_ENROLLMENT.md) and CLASSGUARD_E2E_CA = the test authority of the run.
const accounts = process.env.CLASSGUARD_E2E_ACCOUNTS;
const ca = process.env.CLASSGUARD_E2E_CA;
const evidence = process.env.CLASSGUARD_E2E_EVIDENCE;
const agentName = process.env.CLASSGUARD_E2E_AGENT_NAME ?? 'agent.localhost';
const port = Number(new URL(process.env.CLASSGUARD_E2E_URL ?? 'https://localhost:8443').port || 443);
test.skip(!accounts || !ca, 'CLASSGUARD_E2E_ACCOUNTS or CLASSGUARD_E2E_CA is not set: no running test server');
test.describe.configure({ mode: 'serial' });

const password = (name: string) => readFileSync(join(accounts!, `${name}-password`), 'utf8').trim();
const keys = mkdtempSync(join(evidence ?? tmpdir(), 'device-keys-'));
const label = `Lab ${Date.now()}`;
const hostName = `e2e-lab-pc-${Date.now()}`;
const run: { token?: string; deviceId?: string; fingerprint?: string } = {};

type Key = { key: string; cert: string; spki: Buffer; fingerprint: string };
type Answer = { status: number; body: Record<string, unknown>; headers: Record<string, unknown> };

/** A new self-signed EC P-256 device key, as the agent makes it (the private key stays in the key directory). */
function deviceKey(name: string): Key {
  const keyFile = join(keys, `${name}.key`);
  const certFile = join(keys, `${name}.crt`);
  execFileSync('openssl', ['req', '-x509', '-newkey', 'ec', '-pkeyopt', 'ec_paramgen_curve:P-256', '-nodes',
    '-keyout', keyFile, '-out', certFile, '-days', '1', '-subj', '/CN=classguard-device'], { stdio: 'ignore' });
  const cert = readFileSync(certFile, 'utf8');
  const spki = createPublicKey(cert).export({ type: 'spki', format: 'der' }) as Buffer;
  return { key: readFileSync(keyFile, 'utf8'), cert, spki, fingerprint: createHash('sha256').update(spki).digest('hex') };
}

/** One HTTPS request to 127.0.0.1 with the given TLS name and Host; the server certificate is checked. */
function call(options: { sni: string; host: string; key?: Key; method: string; path: string; body?: unknown }):
    Promise<Answer> {
  const payload = options.body === undefined ? undefined : JSON.stringify(options.body);
  return new Promise((resolve, reject) => {
    const req = httpsRequest({
      host: '127.0.0.1', port, servername: options.sni, method: options.method, path: options.path,
      ca: readFileSync(ca!), key: options.key?.key, cert: options.key?.cert, rejectUnauthorized: true,
      checkServerIdentity: (_host, certificate) =>
        (certificate.subjectaltname ?? '').includes(`DNS:${options.sni}`) ? undefined
          : new Error(`server certificate is not for ${options.sni}`),
      headers: { Host: options.host, ...(payload ? { 'Content-Type': 'application/json',
        'Content-Length': Buffer.byteLength(payload) } : {}) },
    }, (res) => {
      let text = '';
      res.on('data', (chunk) => { text += chunk; });
      // Tomcat's own 400 of the strict name check (before the application) is an HTML page, not JSON.
      res.on('end', () => resolve({ status: res.statusCode ?? 0, headers: res.headers,
        body: (res.headers['content-type'] ?? '').includes('json') ? JSON.parse(text) as Record<string, unknown>
          : { text } }));
    });
    req.on('error', reject);
    if (payload) req.write(payload);
    req.end();
  });
}

const enroll = (key: Key, token: string, extra: Record<string, unknown> = {}) => call({
  sni: agentName, host: agentName, key, method: 'POST', path: '/agent/v1/enroll',
  body: { token, publicKey: key.spki.toString('base64'), name: hostName, os: 'linux',
    osVersion: 'Ubuntu 24.04.1 LTS', agentVersion: '0.1.0-e2e', keyProtection: 'file', ...extra },
});

async function signIn(page: Page, email: string, account: string, organization = 'e2e-school', start = '/devices') {
  await page.goto(start);
  await expect(page).toHaveURL(/\/sign-in$/);
  await page.getByLabel('Organization sign-in name').fill(organization);
  await page.getByLabel('E-mail address').fill(email);
  await page.getByLabel('Password').fill(password(account));
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('navigation', { name: 'Main' })).toBeVisible();
}

const deviceKeyA = deviceKey('device-a');

test('IT Administrator creates a token; the agent enrolls with its own key over the agent TLS name', async ({ page }) => {
  await signIn(page, 'admin@e2e.test', 'admin', 'e2e-school', '/enrollment-tokens');
  const form = page.getByRole('form', { name: 'Create enrollment tokens' });
  await form.getByLabel('Label (optional)').fill(label);
  const created = page.waitForResponse((r) => r.url().endsWith('/api/v1/enrollment-tokens')
    && r.request().method() === 'POST');
  await form.getByRole('button', { name: 'Create tokens' }).click();
  run.token = (await (await created).json()).tokens[0].token as string;
  if (evidence) appendFileSync(join(evidence, 'enrollment-values'), `${run.token}\n`, { mode: 0o600 });
  await page.getByRole('button', { name: /hide$/ }).click();

  const answer = await enroll(deviceKeyA, run.token);
  expect(answer.status).toBe(200);
  expect(answer.headers['cache-control']).toContain('no-store');
  expect(answer.headers['set-cookie']).toBeUndefined();
  expect(answer.body.fingerprint).toBe(deviceKeyA.fingerprint);
  expect(new Date(answer.body.expiresAt as string).getTime() - Date.now()).toBeGreaterThan(89 * 86_400_000);
  run.deviceId = answer.body.deviceId as string;
  run.fingerprint = deviceKeyA.fingerprint;
});

test('a lost answer is repeated safely; another key and a false token get the same neutral refusal', async () => {
  const again = await enroll(deviceKeyA, run.token!);
  expect(again.status).toBe(200);
  expect(again.body.deviceId).toBe(run.deviceId);

  const other = await enroll(deviceKey('device-b'), run.token!);
  const falseToken = await enroll(deviceKey('device-c'), 'A'.repeat(43));
  for (const refused of [other, falseToken]) {
    expect(refused.status).toBe(401);
    expect(refused.body.code).toBe('credential_refused');
    expect(refused.body.message).toBe('Credential refused.');
  }
  // The key in the body must be the key of the connection (proof of possession).
  const mismatch = await enroll(deviceKeyA, run.token!, { publicKey: deviceKey('device-d').spki.toString('base64') });
  expect(mismatch.status).toBe(401);
});

test('the console shows the used token, the pending device and its credential', async ({ page }) => {
  await signIn(page, 'admin@e2e.test', 'admin', 'e2e-school', '/enrollment-tokens');
  const row = page.getByRole('row').filter({ hasText: label });
  await expect(row.getByText('Used')).toBeVisible();
  await row.getByRole('link', { name: 'View enrolled device' }).click();
  await expect(page).toHaveURL(new RegExp(`/devices/${run.deviceId}$`));
  await expect(page.getByRole('heading', { name: hostName, level: 1 })).toBeVisible();
  await expect(page.getByText('Waiting for the first heartbeat.')).toBeVisible();
  await expect(page.getByText('Linux Ubuntu 24.04.1 LTS')).toBeVisible();
  await expect(page.getByText('0.1.0-e2e')).toBeVisible();
  const credential = page.locator('.card').filter({ has: page.getByRole('heading', { name: 'Credential' }) });
  await expect(credential.getByText('Valid', { exact: true })).toBeVisible();
  await expect(credential.getByText('file', { exact: true })).toBeVisible();
  await expect(credential.getByLabel('Key fingerprint')).toHaveText(run.fingerprint!.match(/.{4}/g)!.join(' '));
  const history = page.getByRole('region', { name: 'History' });
  await expect(history.getByText(/Enrolled by the agent with an enrollment token/)).toBeVisible();

  await page.goto('/devices');
  const listed = page.getByRole('row').filter({ hasText: hostName });
  await expect(listed.getByText('Pending')).toBeVisible();
  await expect(listed.getByText('Never connected')).toBeVisible();

  const audit = await page.request.get(`/api/v1/audit-events?limit=200`);
  expect(audit.status()).toBe(200);
  const actions = ((await audit.json()).items as { action: string; target: { id: string } | null }[])
    .filter((e) => e.target?.id === run.deviceId).map((e) => e.action);
  expect(actions).toEqual(expect.arrayContaining(['device.enrolled', 'enrollment.repeated']));
});

test('another organization cannot see the device; the read-only role sees it but cannot manage tokens', async ({ browser }) => {
  const other = await browser.newPage();
  await signIn(other, 'other@e2e.test', 'other', 'e2e-other');
  expect((await other.request.get(`/api/v1/devices/${run.deviceId}`)).status()).toBe(404);
  const list = await (await other.request.get('/api/v1/devices?limit=200')).json();
  expect((list.items as { id: string }[]).map((d) => d.id)).not.toContain(run.deviceId);
  await other.close();

  const reader = await browser.newPage();
  await signIn(reader, 'reader@e2e.test', 'reader');
  expect((await reader.request.get(`/api/v1/devices/${run.deviceId}`)).status()).toBe(200);
  expect((await reader.request.get('/api/v1/enrollment-tokens')).status()).toBe(403);
  await reader.close();
});

test('console and agent names never mix', async () => {
  const consoleName = await call({ sni: 'localhost', host: 'localhost', key: deviceKeyA, method: 'POST',
    path: '/agent/v1/enroll', body: {} });
  expect(consoleName.status).toBe(404);
  const agentConsole = await call({ sni: agentName, host: agentName, key: deviceKeyA, method: 'GET',
    path: '/api/v1/me' });
  expect(agentConsole.status).toBe(404);
  const crossed = await call({ sni: agentName, host: 'localhost', key: deviceKeyA, method: 'GET', path: '/api/v1/me' });
  expect(crossed.status).toBe(400);
  const noKey = await call({ sni: agentName, host: agentName, method: 'POST', path: '/agent/v1/enroll', body: {} });
  expect(noKey.status).toBe(401);
});

test('after revocation the same token and key are refused (repeat only while not revoked)', async ({ page }) => {
  await signIn(page, 'admin@e2e.test', 'admin', 'e2e-school', `/devices/${run.deviceId}`);
  await page.goto(`/devices/${run.deviceId}`);
  await page.getByRole('button', { name: 'Revoke…' }).click();
  const dialog = page.getByRole('dialog');
  await dialog.getByLabel(/Reason/).fill('E2E: revoked to check the repeat rule');
  await dialog.getByRole('button', { name: /^Revoke/ }).click();
  await expect(page.locator('.badge-state-revoked').first()).toBeVisible();
  const credential = page.locator('.card').filter({ has: page.getByRole('heading', { name: 'Credential' }) });
  await expect(credential.getByText('Ended', { exact: true })).toBeVisible();

  const repeated = await enroll(deviceKeyA, run.token!);
  expect(repeated.status).toBe(401);
  expect(repeated.body.code).toBe('credential_refused');
});

test('ten refusals from one address give 429 with a waiting time (D-159)', async () => {
  // Earlier tests of this run already used up some of the 10 failures of this address.
  let limited: Answer | undefined;
  for (let i = 0; i < 12 && !limited; i++) {
    const answer = await enroll(deviceKey(`device-limit-${i}`), 'B'.repeat(43));
    if (answer.status === 429) limited = answer;
    else expect(answer.status).toBe(401);
  }
  expect(limited?.body.code).toBe('limit_reached');
  expect(Number(limited?.headers['retry-after'])).toBeGreaterThan(0);
});
