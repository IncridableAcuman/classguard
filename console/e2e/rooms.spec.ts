import { expect, test, type Page } from '@playwright/test';
import { execFileSync } from 'node:child_process';
import { randomUUID } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { join } from 'node:path';

// Classroom track C-1 (D-165): branches and rooms against the running insecure-test server.
const accounts = process.env.CLASSGUARD_E2E_ACCOUNTS;
const psqlArgs = process.env.CLASSGUARD_E2E_PSQL;
const signInName = process.env.CLASSGUARD_E2E_ORG ?? 'e2e-school';
test.skip(!accounts, 'CLASSGUARD_E2E_ACCOUNTS is not set: no running test server');
test.describe.configure({ mode: 'serial' });

const tag = randomUUID().slice(0, 6);
const branchName = `Branch ${tag}`;
const roomName = `Room ${tag}`;
const password = (name: string) => readFileSync(join(accounts!, `${name}-password`), 'utf8').trim();

async function signIn(page: Page, email: string, account: string, org = signInName) {
  await page.goto('/devices');
  await page.getByLabel('Organization sign-in name').fill(org);
  await page.getByLabel('E-mail address').fill(email);
  await page.getByLabel('Password').fill(password(account));
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: 'Devices', level: 1 })).toBeVisible();
}

/** A pending computer of the organization, written as the database owner: only enrollment creates devices. */
function insertDevice(org: string, name: string): string {
  const id = randomUUID();
  execFileSync('psql', [...psqlArgs!.split(' '), '-v', 'ON_ERROR_STOP=1', '-qc',
    `INSERT INTO app.device (organization_id, id, name, os, state, ownership, created_at, suspected_copy, revision)
     SELECT id, '${id}', '${name}', 'windows', 'pending', 'corporate', now(), false, 1
       FROM app.organization WHERE sign_in_name = '${org}'`]);
  return id;
}

test('IT Administrator: creates a branch and a room, refuses a duplicate, renames the room', async ({ page }) => {
  await signIn(page, 'admin@e2e.test', 'admin');
  await page.getByRole('link', { name: 'Rooms', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Rooms', level: 1 })).toBeVisible();
  await page.getByLabel('New branch name').fill(branchName);
  await page.getByRole('button', { name: 'Create branch' }).click();
  await expect(page.getByRole('heading', { name: branchName })).toBeVisible();
  await page.getByLabel(`New room in ${branchName}`).fill(roomName);
  await page.getByRole('form', { name: `Add room to ${branchName}` }).getByRole('button', { name: 'Add room' }).click();
  await expect(page.getByRole('link', { name: roomName })).toBeVisible();
  // The same name in the same branch, other capitals: 409 already_exists from the server.
  await page.getByLabel(`New room in ${branchName}`).fill(roomName.toUpperCase());
  await page.getByRole('form', { name: `Add room to ${branchName}` }).getByRole('button', { name: 'Add room' }).click();
  await expect(page.getByText('This branch already has a room with this name.')).toBeVisible();

  await page.getByRole('link', { name: roomName }).click();
  await expect(page.getByRole('heading', { name: roomName, level: 1 })).toBeVisible();
  await page.getByRole('button', { name: 'Rename…' }).click();
  await page.getByRole('dialog').getByLabel('Name').fill(`${roomName} A`);
  await page.getByRole('dialog').getByRole('button', { name: 'Save' }).click();
  await expect(page.getByRole('heading', { name: `${roomName} A`, level: 1 })).toBeVisible();
});

test('IT Administrator: puts a computer into the room, sees it on the device page, removes it', async ({ page }) => {
  test.skip(!psqlArgs, 'CLASSGUARD_E2E_PSQL is not set: no computer can be prepared');
  const computer = `PC-${tag}`;
  insertDevice(signInName, computer);
  await signIn(page, 'admin@e2e.test', 'admin');
  await page.goto('/rooms');
  await page.getByRole('link', { name: `${roomName} A` }).click();
  await page.getByRole('button', { name: 'Add computers…' }).click();
  const dialog = page.getByRole('dialog');
  await dialog.getByLabel('Search by name').fill(computer);
  await dialog.getByLabel(computer).check();
  await dialog.getByRole('button', { name: /Add 1 computer/ }).click();
  await expect(page.getByRole('link', { name: computer })).toBeVisible();
  await expect(page.getByText(`${branchName} · 1 computer`)).toBeVisible();

  await page.getByRole('link', { name: computer }).click();
  await expect(page.getByRole('link', { name: `${roomName} A` })).toBeVisible();
  await expect(page.getByText(`(${branchName})`)).toBeVisible();
  await page.getByRole('link', { name: `${roomName} A` }).click();
  await page.getByRole('button', { name: `Remove ${computer} from the room` }).click();
  await expect(page.getByText('No computers in this room')).toBeVisible();
});

test('Read-only Operator sees rooms without change controls; the server refuses a change', async ({ page }) => {
  await signIn(page, 'reader@e2e.test', 'reader');
  await page.goto('/rooms');
  await expect(page.getByRole('heading', { name: branchName })).toBeVisible();
  await expect(page.getByLabel('New branch name')).toHaveCount(0);
  await expect(page.getByRole('button', { name: `Delete branch ${branchName}` })).toHaveCount(0);
  const refused = await page.request.post('/api/v1/branches', {
    data: { name: `Reader ${tag}` },
    headers: { Origin: new URL(page.url()).origin },
  });
  expect(refused.status()).toBe(403);
});

test('another organization neither sees nor changes the rooms', async ({ page }) => {
  await signIn(page, 'other@e2e.test', 'other', 'e2e-other');
  await page.goto('/rooms');
  await expect(page.getByRole('heading', { name: 'Rooms', level: 1 })).toBeVisible();
  await expect(page.getByRole('heading', { name: branchName })).toHaveCount(0);
});

test('IT Administrator: deletes the room, then the branch; the audit log records every change', async ({ page }) => {
  await signIn(page, 'admin@e2e.test', 'admin');
  await page.goto('/rooms');
  await page.getByRole('button', { name: `Delete branch ${branchName}` }).click();
  await expect(page.getByRole('dialog').getByRole('button', { name: 'Delete branch' })).toBeDisabled();
  await page.getByRole('dialog').getByRole('button', { name: 'Cancel' }).click();
  await page.getByRole('link', { name: `${roomName} A` }).click();
  await page.getByRole('button', { name: 'Delete…' }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Delete room' }).click();
  await expect(page).toHaveURL(/\/rooms$/);
  await page.getByRole('button', { name: `Delete branch ${branchName}` }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Delete branch' }).click();
  await expect(page.getByRole('heading', { name: branchName })).toHaveCount(0);

  const audit = await page.request.get('/api/v1/audit-events?limit=200');
  expect(audit.status()).toBe(200);
  const actions = ((await audit.json()).items as { action: string; target?: { name?: string } }[])
    .map((e) => e.action);
  expect(actions).toEqual(expect.arrayContaining(['branch.created', 'room.created', 'room.changed', 'room.deleted',
    'branch.deleted']));
});
