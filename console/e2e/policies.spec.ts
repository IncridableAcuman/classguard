import { expect, test, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import { join } from 'node:path';

// Policy management against the real server and PostgreSQL (FR-POL-001, FR-POL-002). No device exists (D-110), so
// every reach is 0 and nothing is delivered or applied: the console must say so.
const accounts = process.env.CLASSGUARD_E2E_ACCOUNTS;
test.skip(!accounts, 'CLASSGUARD_E2E_ACCOUNTS is not set: no running test server');

const password = (name: string) => readFileSync(join(accounts!, `${name}-password`), 'utf8').trim();
const run = Date.now();
// Later tests read what earlier ones made: run in order, stop at the first failure.
test.describe.configure({ mode: 'serial' });

async function signIn(page: Page, email: string, account: string, organization = 'e2e-school') {
  await page.goto('/policies');
  await expect(page).toHaveURL(/\/sign-in$/);
  await page.getByLabel('Organization sign-in name').fill(organization);
  await page.getByLabel('E-mail address').fill(email);
  await page.getByLabel('Password').fill(password(account));
  await page.getByRole('button', { name: 'Sign in' }).click();
  // The console returns to the page that was asked for.
  await expect(page.getByRole('heading', { name: 'Policies', level: 1 })).toBeVisible();
}

const origin = (page: Page) => ({ Origin: new URL(page.url()).origin });

async function createPolicy(page: Page, name: string) {
  await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Policies' }).click();
  await page.getByLabel('New policy name').fill(name);
  await page.getByRole('button', { name: 'Create draft' }).click();
  await expect(page.getByRole('heading', { name, level: 1 })).toBeVisible();
  return page.url().split('/').at(-1)!;
}

test('IT Administrator: create, edit, publish, version history and restore', async ({ page }) => {
  await signIn(page, 'admin@e2e.test', 'admin');
  const name = `Lab policy ${run}`;
  await createPolicy(page, name);
  const status = page.getByRole('region', { name: 'Where this policy stands' });
  await expect(status.getByText('No version yet')).toBeVisible();
  // D-240: delivery waits for a published version and a group.
  await expect(status.getByText('Needs a published version and a group')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Publish…' })).toBeDisabled();

  // The server's limits are shown before sending.
  await page.getByLabel('Screen lock minutes').fill('61');
  await page.getByRole('button', { name: 'Save draft' }).click();
  await expect(page.getByText(/whole minutes from 1 to 60/)).toBeVisible();

  await page.getByLabel('Screen lock minutes').fill('5');
  await page.getByRole('checkbox', { name: 'Turn the firewall on' }).check();
  await page.getByRole('button', { name: 'Save draft' }).click();
  await expect(page.getByText('Draft saved. It is not published yet.')).toBeVisible();

  await page.getByRole('button', { name: 'Publish…' }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Publish version 1' }).click();
  await expect(page.getByText(`Version 1 of ${name} published.`)).toBeVisible();
  await expect(status.getByText('Version 1')).toBeVisible();
  // Nothing new to publish: the button stays off.
  await expect(page.getByRole('button', { name: 'Publish…' })).toBeDisabled();

  await page.getByLabel('Screen lock minutes').fill('15');
  await page.getByRole('button', { name: 'Save draft' }).click();
  await expect(page.getByText('Unpublished draft changes')).toBeVisible();
  await page.getByRole('button', { name: 'Publish…' }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Publish version 2' }).click();
  await expect(page.getByText(`Version 2 of ${name} published.`)).toBeVisible();

  const versions = page.getByRole('region', { name: 'Versions' });
  const v2 = versions.getByRole('row').nth(1);
  await expect(v2).toContainText('Screen lock: After 5 min → After 15 min');
  await expect(v2).toContainText('Ilhom IT');

  await versions.getByRole('row').nth(2).getByRole('button', { name: 'Restore…' }).click();
  await page.getByRole('dialog', { name: 'Restore version 1' }).getByRole('button', { name: 'Publish version 3' }).click();
  await expect(page.getByText(`Version 3 of ${name} published.`)).toBeVisible();
  await expect(versions.getByRole('row').nth(1)).toContainText('Restored from version 1');
  await expect(versions.getByRole('row').nth(1)).toContainText('Screen lock: After 15 min → After 5 min');
  await expect(page.getByLabel('Screen lock minutes')).toHaveValue('5');

  await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Policies' }).click();
  const row = page.getByRole('row').filter({ has: page.getByRole('link', { name }) });
  await expect(row).toContainText('Version 3');
  await expect(row).toContainText('Not assigned');

  // A second policy with the same name in other capitals is refused (409 already_exists).
  await page.getByLabel('New policy name').fill(name.toUpperCase());
  await page.getByRole('button', { name: 'Create draft' }).click();
  await expect(page.getByText(/already exists/)).toBeVisible();
});

test('IT Administrator: assign with preview, group delete removes the assignment, archive', async ({ page }) => {
  await signIn(page, 'admin@e2e.test', 'admin');
  const group = `Policy Room ${run}`;
  await page.getByRole('link', { name: 'Groups' }).click();
  await page.getByLabel('New group name').fill(group);
  await page.getByRole('button', { name: 'Create group' }).click();
  await expect(page.getByText(`Group ${group} created.`)).toBeVisible();

  const name = `Assigned policy ${run}`;
  await createPolicy(page, name);
  await expect(page.getByRole('button', { name: 'Change…' })).toBeDisabled();
  await page.getByLabel('Screen lock minutes').fill('10');
  await page.getByRole('button', { name: 'Save draft' }).click();
  await expect(page.getByText('Draft saved. It is not published yet.')).toBeVisible();
  await page.getByRole('button', { name: 'Publish…' }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Publish version 1' }).click();
  await expect(page.getByText(`Version 1 of ${name} published.`)).toBeVisible();

  await page.getByRole('button', { name: 'Change…' }).click();
  const dialog = page.getByRole('dialog', { name: `Assign ${name}` });
  await dialog.getByRole('checkbox', { name: new RegExp(group) }).check();
  await dialog.getByRole('button', { name: 'Preview' }).click();
  // The real reach: no device is enrolled yet (D-110).
  await expect(dialog.getByText('0 devices would be meant to receive this policy')).toBeVisible();
  await dialog.getByRole('button', { name: 'Confirm assignment' }).click();
  await expect(page.getByText(`Assignments of ${name} saved.`)).toBeVisible();
  const status = page.getByRole('region', { name: 'Where this policy stands' });
  await expect(status.getByText('1 group')).toBeVisible();
  // D-240: published and assigned, so the computers of the group get it with their signed rules.
  await expect(status.getByText('See the results on computers below')).toBeVisible();
  await expect(page.getByRole('region', { name: 'Results on computers' })).toBeVisible();
  await expect(page.getByRole('region', { name: 'Assigned groups' }).getByRole('link', { name: group })).toBeVisible();

  // Archive is blocked while assigned (client), and the server refuses it too (409 still_assigned).
  await page.getByRole('button', { name: 'Archive…' }).click();
  await expect(page.getByRole('dialog').getByRole('button', { name: 'Archive policy' })).toBeDisabled();
  await page.getByRole('dialog').getByRole('button', { name: 'Cancel' }).click();
  const id = page.url().split('/').at(-1)!;
  const refused = await page.request.delete(`/api/v1/policies/${id}`, { headers: origin(page) });
  expect(refused.status()).toBe(409);
  expect((await refused.json()).field).toBe('still_assigned');

  // Deleting the group names the policy, needs a confirmation and removes the assignment (FR-DEV-007).
  await page.getByRole('region', { name: 'Assigned groups' }).getByRole('link', { name: group }).click();
  await page.getByRole('button', { name: 'Delete…' }).click();
  const remove = page.getByRole('dialog', { name: 'Delete group' });
  await expect(remove.getByText(name)).toBeVisible();
  await expect(remove.getByRole('button', { name: 'Delete group' })).toBeDisabled();
  await remove.getByRole('checkbox', { name: /End the policy assignment/ }).check();
  await remove.getByRole('button', { name: 'Delete group' }).click();
  await expect(page).toHaveURL(/\/groups$/);

  await page.goto(`/policies/${id}`);
  await expect(page.getByRole('region', { name: 'Assigned groups' }).getByText(/Not assigned/)).toBeVisible();
  await page.getByRole('button', { name: 'Archive…' }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Archive policy' }).click();
  await expect(page).toHaveURL(/\/policies$/);
  await expect(page.getByRole('link', { name })).toHaveCount(0);
  // History stays readable; an archived policy cannot change.
  await page.goto(`/policies/${id}`);
  await expect(page.getByText('Archived', { exact: true })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Save draft' })).toHaveCount(0);
});

test('the server enforces settings, revisions and the published-version rule', async ({ page }) => {
  await signIn(page, 'admin@e2e.test', 'admin');
  const h = origin(page);
  for (const settings of [{ usbStorage: false }, { shell: 'rm -rf /' }, { screenLockMinutes: 0 }, { firewall: false }]) {
    const answer = await page.request.post('/api/v1/policies', { data: { name: `Bad ${run}`, settings }, headers: h });
    expect(answer.status()).toBe(422);
    expect((await answer.json()).field).toBe(`settings.${Object.keys(settings)[0]}`);
  }
  const created = await page.request.post('/api/v1/policies', {
    data: { name: `Revision ${run}`, settings: { screenLockMinutes: 3 } },
    headers: h,
  });
  expect(created.status()).toBe(201);
  const policy = await created.json();
  // Two editors with the same revision: the second gets 409 old_revision (FR-POL-001).
  const first = await page.request.patch(`/api/v1/policies/${policy.id}`, {
    data: { settings: { screenLockMinutes: 4 }, revision: policy.revision },
    headers: h,
  });
  expect(first.status()).toBe(200);
  const second = await page.request.patch(`/api/v1/policies/${policy.id}`, {
    data: { settings: { screenLockMinutes: 6 }, revision: policy.revision },
    headers: h,
  });
  expect(second.status()).toBe(409);
  expect((await second.json()).code).toBe('old_revision');
  // No published version: no assignment (409), but the preview of nothing is fine to refuse the same way.
  const assign = await page.request.put(`/api/v1/policies/${policy.id}/assignments`, {
    data: { groupIds: [] },
    headers: h,
  });
  expect(assign.status()).toBe(409);
  expect((await assign.json()).field).toBe('no_published_version');
  const results = await page.request.get(`/api/v1/policies/${policy.id}/results`);
  // FR-POL-004 (D-240): without a published version no computer has a result yet.
  expect(results.status()).toBe(200);
  expect(await results.json()).toEqual({ currentVersion: 0, items: [], nextCursor: null });
});

test('Read-only Operator: reads policies, no change controls, the server refuses changes', async ({ page }) => {
  await signIn(page, 'reader@e2e.test', 'reader');
  await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Policies' }).click();
  await expect(page.getByRole('heading', { name: 'Policies', level: 1 })).toBeVisible();
  await expect(page.getByLabel('New policy name')).toHaveCount(0);
  await page.getByRole('link', { name: `Lab policy ${run}` }).click();
  await expect(page.getByRole('region', { name: 'Versions' })).toContainText('Ilhom IT');
  for (const button of ['Publish…', 'Save draft', 'Archive…', 'Restore…', 'Change…']) {
    await expect(page.getByRole('button', { name: button })).toHaveCount(0);
  }
  const id = page.url().split('/').at(-1)!;
  const h = origin(page);
  for (const answer of [
    await page.request.post('/api/v1/policies', { data: { name: 'Not allowed' }, headers: h }),
    await page.request.post(`/api/v1/policies/${id}/versions`, { data: { revision: 1 }, headers: h }),
    await page.request.put(`/api/v1/policies/${id}/assignments`, { data: { groupIds: [], previewOnly: true }, headers: h }),
    await page.request.delete(`/api/v1/policies/${id}`, { headers: h }),
  ]) {
    expect(answer.status()).toBe(403);
    expect((await answer.json()).code).toBe('permission_missing');
  }
});

test('another organization cannot see or touch the policies and groups of this one', async ({ page, browser }) => {
  await signIn(page, 'admin@e2e.test', 'admin');
  const ours = await (await page.request.get('/api/v1/policies')).json();
  const ourPolicy = (ours.items as { id: string; name: string }[]).find((p) => p.name === `Lab policy ${run}`)!;
  const groupAnswer = await page.request.post('/api/v1/groups', { data: { name: `Tenant Room ${run}` }, headers: origin(page) });
  const ourGroup = (await groupAnswer.json()).id as string;

  const other = await browser.newPage();
  await signIn(other, 'other@e2e.test', 'other', 'e2e-other');
  await other.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Policies' }).click();
  await expect(other.getByRole('link', { name: `Lab policy ${run}` })).toHaveCount(0);
  await other.goto(`/policies/${ourPolicy.id}`);
  await expect(other.getByText('Policy not found')).toBeVisible();
  const h = origin(other);
  expect((await other.request.patch(`/api/v1/policies/${ourPolicy.id}`, { data: { name: 'Taken', revision: 1 }, headers: h })).status()).toBe(404);
  expect((await other.request.delete(`/api/v1/policies/${ourPolicy.id}`, { headers: h })).status()).toBe(404);

  // Their own published policy cannot be assigned to our group: the group does not exist for them (404).
  const created = await (await other.request.post('/api/v1/policies', {
    data: { name: `Other ${run}`, settings: { firewall: true } },
    headers: h,
  })).json();
  expect((await other.request.post(`/api/v1/policies/${created.id}/versions`, { data: { revision: created.revision }, headers: h })).status()).toBe(201);
  const foreign = await other.request.put(`/api/v1/policies/${created.id}/assignments`, {
    data: { groupIds: [ourGroup], previewOnly: true },
    headers: h,
  });
  expect(foreign.status()).toBe(404);
  await other.close();
});

test('Owner: the audit log records every policy change with the actor', async ({ page }) => {
  await signIn(page, 'owner@e2e.test', 'owner');
  const policies = await (await page.request.get('/api/v1/policies')).json();
  const lab = (policies.items as { id: string; name: string }[]).find((p) => p.name === `Lab policy ${run}`)!;
  const audit = await page.request.get(`/api/v1/audit-events?target=${lab.id}&limit=50`);
  expect(audit.status()).toBe(200);
  const items = (await audit.json()).items as { action: string; actor: { name: string } }[];
  const actions = items.map((i) => i.action);
  expect(actions).toEqual(expect.arrayContaining(['policy.draft_created', 'policy.draft_changed',
    'policy.version_published', 'policy.version_restored']));
  expect(items.every((i) => i.actor.name === 'Ilhom IT')).toBe(true);
  const assignment = await page.request.get('/api/v1/audit-events?action=policy.assignment_changed&limit=50');
  expect(((await assignment.json()).items as unknown[]).length).toBeGreaterThan(0);
  const archived = await page.request.get('/api/v1/audit-events?action=policy.archived&limit=50');
  expect(((await archived.json()).items as unknown[]).length).toBeGreaterThan(0);
  // The console shows the same records on the policy page.
  await page.goto(`/policies/${lab.id}`);
  await expect(page.getByText('policy.version_restored').first()).toBeVisible();
});
