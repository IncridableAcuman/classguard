import { expect, test, type Page } from '@playwright/test';
import { readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';

// Enrollment-token management (FR-DEV-001, M4-0, D-155) against the real server and PostgreSQL. Tokens are only
// created, listed and cancelled here; redemption by an agent is in device-enrollment.spec.ts (M4-1).
const accounts = process.env.CLASSGUARD_E2E_ACCOUNTS;
// Optional, outside the repository: the run writes the values it saw there (mode 600), so that the server log and
// the database can be searched for them afterwards. Every token of the run is cancelled at its end.
const evidence = process.env.CLASSGUARD_E2E_EVIDENCE;
test.skip(!accounts, 'CLASSGUARD_E2E_ACCOUNTS is not set: no running test server');
test.describe.configure({ mode: 'serial' });

const password = (name: string) => readFileSync(join(accounts!, `${name}-password`), 'utf8').trim();
const label = `Room ${Date.now()}`;
const made: { id: string; token: string }[] = [];
const picked: { cancelled?: string; open?: string } = {};

type Listed = { id: string; label: string | null; state: string; createdByName: string; expiresAt: string;
  createdAt: string };

async function signIn(page: Page, email: string, account: string, organization = 'e2e-school') {
  await page.goto('/enrollment-tokens');
  await expect(page).toHaveURL(/\/sign-in$/);
  await page.getByLabel('Organization sign-in name').fill(organization);
  await page.getByLabel('E-mail address').fill(email);
  await page.getByLabel('Password').fill(password(account));
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page).toHaveURL(/\/enrollment-tokens$/);
  await expect(page.getByRole('navigation', { name: 'Main' })).toBeVisible();
}

const origin = (page: Page) => ({ Origin: new URL(page.url()).origin });

async function listed(page: Page): Promise<Listed[]> {
  const answer = await page.request.get('/api/v1/enrollment-tokens?limit=200');
  expect(answer.status()).toBe(200);
  return (await answer.json()).items as Listed[];
}

test('IT Administrator: creates tokens, sees each value once, and the list never shows them', async ({ page, context }) => {
  await context.grantPermissions(['clipboard-read', 'clipboard-write']);
  await signIn(page, 'admin@e2e.test', 'admin');
  await expect(page.getByRole('heading', { name: 'Enrollment tokens', level: 1 })).toBeVisible();
  await expect(page.getByText(/Creating a token does not enroll any device by itself/)).toBeVisible();

  const form = page.getByRole('form', { name: 'Create enrollment tokens' });
  await form.getByLabel('Number of tokens').fill('2');
  await form.getByLabel('Label (optional)').fill(label);
  const answer = page.waitForResponse((r) => r.url().endsWith('/api/v1/enrollment-tokens')
    && r.request().method() === 'POST');
  await form.getByRole('button', { name: 'Create tokens' }).click();
  const response = await answer;
  expect(response.status()).toBe(201);
  expect(response.headers()['cache-control']).toContain('no-store');
  const body = await response.json();
  expect(body.agentAddress).toBeUndefined();
  for (const t of body.tokens) made.push({ id: t.id, token: t.token });
  expect(made).toHaveLength(2);

  const reveal = page.getByRole('region', { name: '2 new enrollment tokens' });
  await expect(reveal.getByRole('alert')).toContainText('shown only this once and cannot be viewed again');
  for (const t of made) {
    expect(t.token).toMatch(/^[A-Za-z0-9_-]{43}$/);
    await expect(reveal.getByText(t.token)).toBeVisible();
    const token = body.tokens.find((x: { id: string }) => x.id === t.id);
    expect(token.label).toBe(label);
  }
  await reveal.getByRole('button', { name: 'Copy token 1' }).click();
  expect(await page.evaluate(() => navigator.clipboard.readText())).toBe(made[0]!.token);

  const rows = (await listed(page)).filter((t) => t.label === label);
  expect(rows).toHaveLength(2);
  for (const r of rows) {
    expect(r.state).toBe('open');
    expect(r.createdByName).toBe('Ilhom IT');
    expect(new Date(r.expiresAt).getTime() - new Date(r.createdAt).getTime()).toBe(24 * 3600 * 1000);
  }
  const listText = JSON.stringify(await (await page.request.get('/api/v1/enrollment-tokens?limit=200')).json());
  for (const t of made) expect(listText).not.toContain(t.token);

  await reveal.getByRole('button', { name: 'I have copied them; hide' }).click();
  await expect(page.getByText(made[0]!.token)).toHaveCount(0);
  await page.reload();
  await expect(page.getByRole('table')).toBeVisible();
  for (const t of made) await expect(page.getByText(t.token)).toHaveCount(0);
  await expect(page.getByRole('table').getByText(label).first()).toBeVisible();
  if (evidence) writeFileSync(join(evidence, 'enrollment-values'), made.map((t) => t.token).join('\n'), { mode: 0o600 });
});

test('IT Administrator: cancels a token once; a repeated cancel changes nothing; both are audited once', async ({ page }) => {
  await signIn(page, 'admin@e2e.test', 'admin');
  expect((await listed(page)).filter((t) => made.some((m) => m.id === t.id)).map((t) => t.state))
    .toEqual(['open', 'open']);
  await page.getByRole('button', { name: new RegExp(`^Cancel token ${label}`) }).first().click();
  const dialog = page.getByRole('dialog', { name: 'Cancel enrollment token' });
  await dialog.getByRole('button', { name: 'Cancel token' }).click();
  await expect(page.getByText('Token cancelled. It can no longer be used.')).toBeVisible();

  const cancelledId = (await listed(page)).filter((t) => t.label === label && t.state === 'cancelled').map((t) => t.id);
  expect(cancelledId).toHaveLength(1);
  picked.cancelled = cancelledId[0];
  picked.open = made.map((m) => m.id).find((id) => id !== picked.cancelled);
  const again = await page.request.delete(`/api/v1/enrollment-tokens/${cancelledId[0]}`, { headers: origin(page) });
  expect(again.status()).toBe(204);

  await page.getByLabel('State').selectOption('cancelled');
  await expect(page.getByRole('table').getByText(label)).toHaveCount(1);
  await expect(page.getByRole('table').getByText('Cancelled', { exact: true })).not.toHaveCount(0);

});

test('Owner: the audit log shows creation and exactly one cancellation with the actor', async ({ page }) => {
  await signIn(page, 'owner@e2e.test', 'owner');
  type Event = { action: string; actor: { name: string } };
  const rows = (await listed(page)).filter((t) => t.label === label);
  const cancelled = rows.find((t) => t.state === 'cancelled')!;
  const open = rows.find((t) => t.state === 'open')!;
  const events = (await (await page.request.get(`/api/v1/audit-events?target=${cancelled.id}&limit=20`)).json())
    .items as Event[];
  expect(events.filter((e) => e.action === 'enrollment.token_created' && e.actor.name === 'Ilhom IT')).toHaveLength(1);
  expect(events.filter((e) => e.action === 'enrollment.token_cancelled' && e.actor.name === 'Ilhom IT')).toHaveLength(1);
  const others = (await (await page.request.get(`/api/v1/audit-events?target=${open.id}&limit=20`)).json())
    .items as Event[];
  expect(others.map((e) => e.action)).toEqual(['enrollment.token_created']);
  const text = JSON.stringify(events) + JSON.stringify(others);
  for (const t of made) expect(text).not.toContain(t.token);
});

test('Read-only Operator: no navigation entry, page not permitted, routes refused', async ({ page }) => {
  await signIn(page, 'reader@e2e.test', 'reader');
  await expect(page.getByText('Not permitted')).toBeVisible();
  await expect(page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Enrollment tokens' }))
    .toHaveCount(0);
  expect((await page.request.get('/api/v1/enrollment-tokens')).status()).toBe(403);
  const create = await page.request.post('/api/v1/enrollment-tokens', { data: { count: 1 }, headers: origin(page) });
  expect(create.status()).toBe(403);
  expect((await create.json()).code).toBe('permission_missing');
  const cancel = await page.request.delete(`/api/v1/enrollment-tokens/${picked.open!}`, { headers: origin(page) });
  expect(cancel.status()).toBe(403);
});

test('Other organization: cannot see or cancel these tokens', async ({ page }) => {
  await signIn(page, 'other@e2e.test', 'other', 'e2e-other');
  await expect(page.getByRole('heading', { name: 'Enrollment tokens', level: 1 })).toBeVisible();
  const theirs = await listed(page);
  for (const t of made) expect(theirs.map((x) => x.id)).not.toContain(t.id);
  const foreign = await page.request.delete(`/api/v1/enrollment-tokens/${picked.open!}`, { headers: origin(page) });
  const unknown = await page.request.delete('/api/v1/enrollment-tokens/00000000-0000-4000-8000-000000000000',
    { headers: origin(page) });
  expect(foreign.status()).toBe(404);
  expect(unknown.status()).toBe(404);
  expect(await foreign.json()).toMatchObject({ code: 'not_found', message: 'Not found.' });
  expect((await unknown.json()).code).toBe('not_found');
});

test('IT Administrator: the foreign attempt changed nothing; the run cancels its remaining token', async ({ page }) => {
  await signIn(page, 'admin@e2e.test', 'admin');
  const second = (await listed(page)).find((t) => t.id === picked.open!)!;
  expect(second.state).toBe('open');
  const cancel = await page.request.delete(`/api/v1/enrollment-tokens/${second.id}`, { headers: origin(page) });
  expect(cancel.status()).toBe(204);
  expect((await listed(page)).filter((t) => t.label === label).map((t) => t.state)).toEqual(['cancelled', 'cancelled']);
  // The console name has no redemption route: the agent route answers only on the agent name (D-158).
  for (const path of ['/agent/v1/enroll', '/api/v1/enrollment-tokens/redeem']) {
    const answer = await page.request.post(path, { data: { token: made[0]!.token }, headers: origin(page) });
    expect([401, 403, 404, 405]).toContain(answer.status());
  }
  type Row = { id: string; deviceId: string | null };
  const rows = (await (await page.request.get('/api/v1/enrollment-tokens?limit=200')).json()).items as Row[];
  for (const t of made) expect(rows.find((r) => r.id === t.id)!.deviceId).toBeNull();
});
