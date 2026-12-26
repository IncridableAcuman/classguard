import { expect, test, type Page } from '@playwright/test';
import { randomUUID } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { join } from 'node:path';

// Classroom track C-3 (D-168): lesson timetables against the running insecure-test server. The Owner account is used
// because the specs before this one spend much of the IT Administrator's 300 requests a minute (NFR-SEC-005).
const accounts = process.env.CLASSGUARD_E2E_ACCOUNTS;
const signInName = process.env.CLASSGUARD_E2E_ORG ?? 'e2e-school';
test.skip(!accounts, 'CLASSGUARD_E2E_ACCOUNTS is not set: no running test server');
test.describe.configure({ mode: 'serial' });

const tag = randomUUID().slice(0, 6);
const lessonSet = `Lesson sites ${tag}`;
const branchName = `Timetable branch ${tag}`;
const roomName = `Timetable room ${tag}`;
let roomUrl = '';
const password = (name: string) => readFileSync(join(accounts!, `${name}-password`), 'utf8').trim();

async function signIn(page: Page, email: string, account: string, org = signInName) {
  await page.goto('/devices');
  await page.getByLabel('Organization sign-in name').fill(org);
  await page.getByLabel('E-mail address').fill(email);
  await page.getByLabel('Password').fill(password(account));
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: 'Devices', level: 1 })).toBeVisible();
}

test('Owner: publishes a rule set, makes a room and gives it a timetable; an overlap is named', async ({ page }) => {
  await signIn(page, 'owner@e2e.test', 'owner');
  await page.goto('/site-rules');
  await page.getByRole('textbox', { name: 'Name', exact: true }).fill(lessonSet);
  await page.getByLabel('Mode').selectOption('allow_only');
  await page.getByRole('button', { name: 'Create rule set' }).click();
  await page.getByLabel(/Domains, one per line/).fill('kundalik.com');
  await page.getByRole('button', { name: 'Save draft' }).click();
  await expect(page.getByLabel(/Domains, one per line/)).toHaveValue('kundalik.com');
  await page.getByRole('button', { name: 'Publish draft' }).click();
  await expect(page.getByText('Version 1 published', { exact: true })).toBeVisible();

  await page.goto('/rooms');
  await page.getByLabel('New branch name').fill(branchName);
  await page.getByRole('button', { name: 'Create branch' }).click();
  await page.getByLabel(`New room in ${branchName}`).fill(roomName);
  await page.getByRole('form', { name: `Add room to ${branchName}` }).getByRole('button', { name: 'Add room' }).click();
  await page.getByRole('link', { name: roomName }).click();
  await expect(page.getByRole('heading', { name: roomName, level: 1 })).toBeVisible();
  roomUrl = new URL(page.url()).pathname;
  await expect(page.getByTestId('room-site-rules')).toContainText('Website rules outside lessons: none');

  await page.getByRole('button', { name: 'Edit timetable…' }).click();
  const dialog = page.getByRole('dialog');
  await dialog.getByRole('button', { name: 'Add lesson' }).click();
  await dialog.getByLabel('Rule set of lesson 1').selectOption({ label: lessonSet });
  await dialog.getByRole('button', { name: 'Add lesson' }).click();
  await dialog.getByLabel('Start of lesson 2').fill('09:00');
  await dialog.getByRole('button', { name: 'Save timetable' }).click();
  // 08:30-09:15 and 09:00-10:05 on Monday overlap: 422 lessons[2] from the server.
  await expect(dialog.getByRole('alert')).toHaveText('Lesson 2 (Monday 09:00–10:05) overlaps another lesson on the same day.');
  await dialog.getByLabel('Start of lesson 2').fill('09:20');
  await dialog.getByLabel('End of lesson 2').fill('10:05');
  await dialog.getByRole('button', { name: 'Copy Monday to Tuesday–Friday' }).click();
  await dialog.getByRole('button', { name: 'Save timetable' }).click();
  await expect(page.getByText('Timetable saved.')).toBeVisible();
  await expect(page.getByRole('cell', { name: '09:20–10:05' })).toHaveCount(5);
  await expect(page.getByTestId('timetable-now')).toContainText('Now:');
});

test('Owner: a rule set used by lessons cannot be archived; the time zone changes and back', async ({ page }) => {
  await signIn(page, 'owner@e2e.test', 'owner');
  await page.goto('/site-rules');
  await page.getByRole('link', { name: lessonSet }).click();
  await page.getByRole('button', { name: 'Archive' }).click();
  await expect(page.getByRole('alert')).toContainText('Lessons use this rule set');

  await page.goto('/site-rules');
  const zone = page.getByLabel('Time zone of lesson timetables');
  await expect(zone).toHaveValue('Asia/Tashkent');
  await zone.selectOption('Asia/Samarkand');
  await page.getByRole('button', { name: 'Save time zone' }).click();
  await expect(page.getByText('Time zone set to Asia/Samarkand.')).toBeVisible();
  await page.goto(roomUrl);
  await expect(page.getByTestId('room-site-rules')).toContainText('Time zone Asia/Samarkand');
  await page.goto('/site-rules');
  await page.getByLabel('Time zone of lesson timetables').selectOption('Asia/Tashkent');
  await page.getByRole('button', { name: 'Save time zone' }).click();
  await expect(page.getByText('Time zone set to Asia/Tashkent.')).toBeVisible();
});

test('Read-only Operator sees the timetable without change controls', async ({ page }) => {
  await signIn(page, 'reader@e2e.test', 'reader');
  await page.goto(roomUrl);
  await expect(page.getByRole('cell', { name: '08:30–09:15' })).toHaveCount(5);
  await expect(page.getByRole('button', { name: 'Edit timetable…' })).toHaveCount(0);
  await page.goto('/site-rules');
  await expect(page.getByLabel('Time zone of lesson timetables')).toBeDisabled();
});

test('another organization cannot open the room or its timetable', async ({ page }) => {
  await signIn(page, 'other@e2e.test', 'other', 'e2e-other');
  await page.goto(roomUrl);
  await expect(page.getByText('This room does not exist or was deleted.')).toBeVisible();
  const answer = await page.request.get(`/api/v1${roomUrl}/timetable`);
  expect(answer.status()).toBe(404);
});
