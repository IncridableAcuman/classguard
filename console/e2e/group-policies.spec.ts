import { expect, test, type Page } from '@playwright/test';
import { readFileSync } from 'node:fs';
import { join } from 'node:path';

// Groups and policy assignments as one capability (FR-DEV-007, FR-POL-002, SRS §6.3) against the real server and
// PostgreSQL. No device exists (D-110): membership with real devices is BLOCKED and not tried here.
const accounts = process.env.CLASSGUARD_E2E_ACCOUNTS;
test.skip(!accounts, 'CLASSGUARD_E2E_ACCOUNTS is not set: no running test server');
test.describe.configure({ mode: 'serial' });

const password = (name: string) => readFileSync(join(accounts!, `${name}-password`), 'utf8').trim();
const run = Date.now();
const groupName = `Linked Room ${run}`;
const policyName = `Linked policy ${run}`;
const ids: { group?: string; policy?: string } = {};

async function signIn(page: Page, email: string, account: string, organization = 'e2e-school') {
  await page.goto('/groups');
  await expect(page).toHaveURL(/\/sign-in$/);
  await page.getByLabel('Organization sign-in name').fill(organization);
  await page.getByLabel('E-mail address').fill(email);
  await page.getByLabel('Password').fill(password(account));
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: 'Groups', level: 1 })).toBeVisible();
}

const origin = (page: Page) => ({ Origin: new URL(page.url()).origin });
const nav = (page: Page, name: string) => page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name });

test('IT Administrator: a group shows its assigned policy and links both ways', async ({ page }) => {
  await signIn(page, 'admin@e2e.test', 'admin');
  await page.getByLabel('New group name').fill(groupName);
  await page.getByRole('button', { name: 'Create group' }).click();
  await expect(page.getByText(`Group ${groupName} created.`)).toBeVisible();
  await page.getByRole('link', { name: groupName }).click();
  ids.group = page.url().split('/').at(-1)!;
  const card = page.getByRole('region', { name: 'Assigned policies' });
  await expect(card.getByText(/No policy is assigned to this group/)).toBeVisible();
  // Members: the real empty state; no device can exist yet (D-110).
  await expect(page.getByText('No devices in this group')).toBeVisible();

  await nav(page, 'Policies').click();
  await page.getByLabel('New policy name').fill(policyName);
  await page.getByRole('button', { name: 'Create draft' }).click();
  await expect(page.getByRole('heading', { name: policyName, level: 1 })).toBeVisible();
  ids.policy = page.url().split('/').at(-1)!;
  await page.getByRole('checkbox', { name: 'Turn the firewall on' }).check();
  await page.getByRole('button', { name: 'Save draft' }).click();
  await expect(page.getByText('Draft saved. It is not published yet.')).toBeVisible();
  await page.getByRole('button', { name: 'Publish…' }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Publish version 1' }).click();
  await expect(page.getByText(`Version 1 of ${policyName} published.`)).toBeVisible();
  await page.getByRole('button', { name: 'Change…' }).click();
  const dialog = page.getByRole('dialog', { name: `Assign ${policyName}` });
  await dialog.getByRole('checkbox', { name: new RegExp(groupName) }).check();
  await dialog.getByRole('button', { name: 'Preview' }).click();
  await dialog.getByRole('button', { name: 'Confirm assignment' }).click();
  await expect(page.getByText(`Assignments of ${policyName} saved.`)).toBeVisible();

  // The group list and the group page now carry the policy from the server (GET /api/v1/groups `policies`).
  await nav(page, 'Groups').click();
  await expect(page.getByRole('row').filter({ has: page.getByRole('link', { name: groupName }) })).toContainText(policyName);
  await page.getByRole('link', { name: groupName }).click();
  await expect(card.getByText('Version 1')).toBeVisible();
  await card.getByRole('link', { name: policyName }).click();
  await expect(page.getByRole('heading', { name: policyName, level: 1 })).toBeVisible();
  await page.getByRole('region', { name: 'Assigned groups' }).getByRole('link', { name: groupName }).click();
  await expect(page.getByRole('heading', { name: groupName, level: 1 })).toBeVisible();
});

test('the server refuses to delete an assigned group without confirm (409); with confirm the assignment ends', async ({ page }) => {
  await signIn(page, 'admin@e2e.test', 'admin');
  const refused = await page.request.delete(`/api/v1/groups/${ids.group}`, { headers: origin(page) });
  expect(refused.status()).toBe(409);
  const body = await refused.json();
  expect(body.code).toBe('state_conflict');
  expect(body.field).toBe('confirm');
  // Nothing changed: group and assignment are still there.
  const groups = (await (await page.request.get('/api/v1/groups')).json()).items as { id: string; policies: string[] }[];
  expect(groups.find((g) => g.id === ids.group)?.policies).toEqual([policyName]);

  await page.goto(`/groups/${ids.group}`);
  await page.getByRole('button', { name: 'Delete…' }).click();
  const remove = page.getByRole('dialog', { name: 'Delete group' });
  await expect(remove.getByText(policyName)).toBeVisible();
  await expect(remove.getByRole('button', { name: 'Delete group' })).toBeDisabled();
  await remove.getByRole('checkbox', { name: /End the policy assignment/ }).check();
  await remove.getByRole('button', { name: 'Delete group' }).click();
  await expect(page).toHaveURL(/\/groups$/);
  await expect(page.getByText(`Group ${groupName} deleted; its policy assignments ended.`)).toBeVisible();
  await page.goto(`/policies/${ids.policy}`);
  await expect(page.getByRole('region', { name: 'Assigned groups' }).getByText(/Not assigned/)).toBeVisible();
});

test('Owner: the audit log shows the group delete and the ended assignment with the actor', async ({ page }) => {
  await signIn(page, 'owner@e2e.test', 'owner');
  type Event = { action: string; actor: { name: string } };
  const groupEvents = (await (await page.request.get(`/api/v1/audit-events?target=${ids.group}&limit=20`)).json()).items as Event[];
  expect(groupEvents.some((r) => r.action === 'group.deleted' && r.actor.name === 'Ilhom IT')).toBe(true);
  const policyEvents = (await (await page.request.get(`/api/v1/audit-events?target=${ids.policy}&limit=50`)).json()).items as Event[];
  // One record for the assignment, one for its end by the group delete (details checked in SQL: reason, group).
  expect(policyEvents.filter((r) => r.action === 'policy.assignment_changed' && r.actor.name === 'Ilhom IT')).toHaveLength(2);
});

test('Read-only Operator sees group policies but cannot delete; another organization cannot touch the group', async ({ page, browser }) => {
  await signIn(page, 'admin@e2e.test', 'admin');
  const h = origin(page);
  const group = await (await page.request.post('/api/v1/groups', { data: { name: `Guarded ${run}` }, headers: h })).json();
  await page.request.put(`/api/v1/policies/${ids.policy}/assignments`, { data: { groupIds: [group.id] }, headers: h });

  const reader = await browser.newPage();
  await signIn(reader, 'reader@e2e.test', 'reader');
  await reader.goto(`/groups/${group.id}`);
  await expect(reader.getByRole('region', { name: 'Assigned policies' }).getByRole('link', { name: policyName })).toBeVisible();
  await expect(reader.getByRole('button', { name: 'Delete…' })).toHaveCount(0);
  const forged = await reader.request.delete(`/api/v1/groups/${group.id}?confirm=true`, { headers: origin(reader) });
  expect(forged.status()).toBe(403);
  expect((await forged.json()).code).toBe('permission_missing');
  await reader.close();

  const other = await browser.newPage();
  await signIn(other, 'other@e2e.test', 'other', 'e2e-other');
  const oh = origin(other);
  const theirGroups = (await (await other.request.get('/api/v1/groups')).json()).items as { id: string }[];
  expect(theirGroups.some((g) => g.id === group.id)).toBe(false);
  expect((await other.request.delete(`/api/v1/groups/${group.id}?confirm=true`, { headers: oh })).status()).toBe(404);
  expect((await other.request.patch(`/api/v1/groups/${group.id}`, { data: { name: 'Taken', revision: 1 }, headers: oh })).status()).toBe(404);
  expect((await other.request.put(`/api/v1/policies/${ids.policy}/assignments`, { data: { groupIds: [] }, headers: oh })).status()).toBe(404);
  await other.goto(`/groups/${group.id}`);
  await expect(other.getByText('Group not found')).toBeVisible();
  await other.close();

  // Still intact for its own organization.
  const ours = (await (await page.request.get('/api/v1/groups')).json()).items as { id: string; policies: string[] }[];
  expect(ours.find((g) => g.id === group.id)?.policies).toEqual([policyName]);
});
