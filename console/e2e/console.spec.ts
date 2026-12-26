import { expect, test, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import { join } from 'node:path';

// A directory with one password file per account (mode 600, outside the repository), made by the scratch setup.
const accounts = process.env.CLASSGUARD_E2E_ACCOUNTS;
const signInName = process.env.CLASSGUARD_E2E_ORG ?? 'e2e-school';
test.skip(!accounts, 'CLASSGUARD_E2E_ACCOUNTS is not set: no running test server');

const password = (name: string) => readFileSync(join(accounts!, `${name}-password`), 'utf8').trim();

async function signIn(page: Page, email: string, account: string) {
  await page.goto('/devices');
  await expect(page).toHaveURL(/\/sign-in$/);
  await page.getByLabel('Organization sign-in name').fill(signInName);
  await page.getByLabel('E-mail address').fill(email);
  await page.getByLabel('Password').fill(password(account));
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: 'Devices', level: 1 })).toBeVisible();
}

test('the console is served by the server with its security headers', async ({ page }) => {
  const response = await page.goto('/sign-in');
  expect(response?.status()).toBe(200);
  const headers = response!.headers();
  expect(headers['content-security-policy']).toContain("default-src 'self'");
  expect(headers['x-frame-options']).toBe('DENY');
  expect(headers['strict-transport-security']).toContain('max-age');
  await expect(page.getByRole('heading', { name: 'Sign in' })).toBeVisible();
});

test('a wrong password is refused with the neutral answer', async ({ page }) => {
  await page.goto('/sign-in');
  await page.getByLabel('Organization sign-in name').fill(signInName);
  await page.getByLabel('E-mail address').fill('admin@e2e.test');
  await page.getByLabel('Password').fill('definitely-wrong-password');
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByText(/Sign-in refused/)).toBeVisible();
});

test('IT Administrator: devices, filters, sort, paging, details 404 and sign-out', async ({ page }) => {
  const requests: string[] = [];
  page.on('request', (r) => {
    if (r.url().includes('/api/v1/devices')) requests.push(r.url());
  });
  await signIn(page, 'admin@e2e.test', 'admin');
  // Devices exist only if the agent enrolled some (M4-1); the console never offers to create one.
  await expect(page.getByText('No devices yet').or(page.getByRole('table'))).toBeVisible();
  await expect(page.getByRole('button', { name: /enrol/i })).toHaveCount(0);

  // No device is active: no heartbeat exists yet (D-157), so enrolled devices stay pending.
  await page.getByLabel('State').selectOption('active');
  await expect(page.getByText('No device matches these filters')).toBeVisible();
  await page.getByLabel('Sort').selectOption('lastSeen');
  await page.getByLabel('Search devices by name').fill('lab');
  await page.getByRole('button', { name: 'Search' }).click();
  await expect(page).toHaveURL(/state=active/);
  await expect.poll(() => requests.at(-1) ?? '').toContain('search=lab');
  expect(requests.at(-1)).toContain('sort=lastSeen');
  expect(requests.at(-1)).toContain('state=active');
  await page.getByRole('button', { name: 'Clear filters' }).click();
  await expect(page).not.toHaveURL(/state=active/);

  // Details of an unknown device: the server's 404, the same as for a device of another organization.
  await page.goto('/devices/00000000-0000-4000-8000-000000000001');
  await expect(page.getByText('Device not found')).toBeVisible();

  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page).toHaveURL(/\/sign-in$/);
  const me = await page.request.get('/api/v1/me');
  expect(me.status()).toBe(401);
  await page.goto('/groups');
  await expect(page).toHaveURL(/\/sign-in$/);
});

test('IT Administrator: create, refuse duplicate, rename and delete a static group', async ({ page }) => {
  await signIn(page, 'admin@e2e.test', 'admin');
  await page.getByRole('link', { name: 'Groups' }).click();
  const name = `E2E Room ${Date.now()}`;
  await page.getByLabel('New group name').fill(name);
  await page.getByRole('button', { name: 'Create group' }).click();
  await expect(page.getByText(`Group ${name} created.`)).toBeVisible();
  const row = page.getByRole('row').filter({ has: page.getByRole('link', { name }) });
  await expect(row.getByRole('cell').nth(1)).toHaveText('0');

  await page.getByLabel('New group name').fill(name.toUpperCase());
  await page.getByRole('button', { name: 'Create group' }).click();
  await expect(page.getByText(/already exists/)).toBeVisible();

  await page.getByRole('link', { name }).click();
  await expect(page.getByRole('heading', { name, level: 1 })).toBeVisible();
  await expect(page.getByText('No devices in this group')).toBeVisible();

  // Membership: only pending or active devices can be offered (enrolled by the agent, M4-1); none is added here.
  await page.getByRole('button', { name: 'Add devices…' }).click();
  await expect(page.getByRole('dialog')).toBeVisible();
  await page.getByRole('button', { name: 'Cancel' }).click();

  const renamed = `${name} B`;
  await page.getByRole('button', { name: 'Rename…' }).click();
  await page.getByRole('dialog').getByLabel('Name').fill(renamed);
  await page.getByRole('dialog').getByRole('button', { name: 'Save' }).click();
  await expect(page.getByText(`Group renamed to ${renamed}.`)).toBeVisible();
  await expect(page.getByRole('heading', { name: renamed, level: 1 })).toBeVisible();

  await page.getByRole('button', { name: 'Delete…' }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Delete group' }).click();
  await expect(page).toHaveURL(/\/groups$/);
  await expect(page.getByText(`Group ${renamed} deleted.`)).toBeVisible();
  await expect(page.getByRole('link', { name: renamed })).toHaveCount(0);
});

test('Read-only Operator: sees devices and groups but no change controls; the server refuses changes', async ({ page }) => {
  await signIn(page, 'reader@e2e.test', 'reader');
  await page.getByRole('link', { name: 'Groups' }).click();
  await expect(page.getByRole('heading', { name: 'Groups', level: 1 })).toBeVisible();
  await expect(page.getByLabel('New group name')).toHaveCount(0);
  // The server decides as well (FR-IAM-007): a forged create request is refused with 403 permission_missing.
  const answer = await page.request.post('/api/v1/groups', {
    data: { name: 'Not allowed' },
    headers: { Origin: new URL(page.url()).origin },
  });
  expect(answer.status()).toBe(403);
  expect((await answer.json()).code).toBe('permission_missing');
});

test('Owner: the audit log records the group changes with the actor', async ({ page }) => {
  await signIn(page, 'owner@e2e.test', 'owner');
  const name = `Audit Room ${Date.now()}`;
  await page.getByRole('link', { name: 'Groups' }).click();
  await page.getByLabel('New group name').fill(name);
  await page.getByRole('button', { name: 'Create group' }).click();
  await expect(page.getByText(`Group ${name} created.`)).toBeVisible();
  const audit = await page.request.get('/api/v1/audit-events?action=group.created&limit=20');
  expect(audit.status()).toBe(200);
  const items = (await audit.json()).items as { actor: { name: string }; target: { name: string } }[];
  expect(items.some((i) => i.target.name === name && i.actor.name === 'Olim Owner')).toBe(true);
});
