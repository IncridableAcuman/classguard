import { expect, test, type Page } from '@playwright/test';
import { randomUUID } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { join } from 'node:path';

// Classroom track C-2 (D-165): website rules against the running insecure-test server. The Owner account is used
// because the specs before this one spend much of the IT Administrator's 300 requests a minute (NFR-SEC-005).
const accounts = process.env.CLASSGUARD_E2E_ACCOUNTS;
const signInName = process.env.CLASSGUARD_E2E_ORG ?? 'e2e-school';
test.skip(!accounts, 'CLASSGUARD_E2E_ACCOUNTS is not set: no running test server');
test.describe.configure({ mode: 'serial' });

const tag = randomUUID().slice(0, 6);
const setName = `Lessons ${tag}`;
const branchName = `Sites branch ${tag}`;
const roomName = `Sites room ${tag}`;
const password = (name: string) => readFileSync(join(accounts!, `${name}-password`), 'utf8').trim();

async function signIn(page: Page, email: string, account: string, org = signInName) {
  await page.goto('/devices');
  await page.getByLabel('Organization sign-in name').fill(org);
  await page.getByLabel('E-mail address').fill(email);
  await page.getByLabel('Password').fill(password(account));
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: 'Devices', level: 1 })).toBeVisible();
}

test('Owner: creates an allow-only set, cannot publish it empty, fixes a bad line, publishes', async ({ page }) => {
  await signIn(page, 'owner@e2e.test', 'owner');
  await page.getByRole('link', { name: 'Website rules' }).click();
  await expect(page.getByRole('heading', { name: 'Website rules', level: 1 })).toBeVisible();
  await page.getByRole('textbox', { name: 'Name', exact: true }).fill(setName);
  await page.getByLabel('Mode').selectOption('allow_only');
  await page.getByRole('button', { name: 'Create rule set' }).click();
  await expect(page.getByRole('heading', { name: setName, level: 1 })).toBeVisible();

  // An empty "allow only" set would close the whole internet: 422 entries from the server.
  await page.getByRole('button', { name: 'Publish draft' }).click();
  await expect(page.getByRole('alert')).toHaveText('Add at least one domain or page before publishing.');

  await page.getByLabel(/Domains, one per line/).fill('Kundalik.com\nhttps://www.Google.com/\nnot a domain');
  await page.getByRole('button', { name: 'Save draft' }).click();
  await expect(page.getByRole('alert')).toContainText('Line 3 of domains is not a domain: “not a domain”');

  await page.getByLabel(/Domains, one per line/).fill('Kundalik.com\nhttps://www.Google.com/\nkundalik.com');
  await page.getByLabel(/Pages, one address per line/).fill('https://YouTube.com/watch?v=lesson1#t=5');
  await page.getByRole('button', { name: 'Save draft' }).click();
  // Saved in normal form: lower case, no scheme, repeats once, no fragment.
  await expect(page.getByLabel(/Domains, one per line/)).toHaveValue('kundalik.com\nwww.google.com');
  await expect(page.getByLabel(/Pages, one address per line/)).toHaveValue('youtube.com/watch?v=lesson1');

  await page.getByRole('button', { name: 'Publish draft' }).click();
  await expect(page.getByText('Version 1 published', { exact: true })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Publish draft' })).toBeDisabled();
  await expect(page.getByText(/Version 1: Allow only listed sites, 2 domain\(s\), 1 page\(s\)/)).toBeVisible();
});

test('Owner: gives the set to a room; the room page shows it; archiving waits for the room', async ({ page }) => {
  await signIn(page, 'owner@e2e.test', 'owner');
  await page.goto('/rooms');
  await page.getByLabel('New branch name').fill(branchName);
  await page.getByRole('button', { name: 'Create branch' }).click();
  await page.getByLabel(`New room in ${branchName}`).fill(roomName);
  await page.getByRole('form', { name: `Add room to ${branchName}` }).getByRole('button', { name: 'Add room' }).click();
  await expect(page.getByRole('link', { name: roomName })).toBeVisible();

  await page.goto('/site-rules');
  await page.getByRole('link', { name: setName }).click();
  await page.getByRole('button', { name: 'Choose rooms…' }).click();
  await page.getByRole('dialog').getByLabel(roomName).check();
  await page.getByRole('dialog').getByRole('button', { name: 'Save rooms' }).click();
  await expect(page.getByRole('link', { name: roomName })).toBeVisible();

  await page.getByRole('button', { name: 'Archive' }).click();
  await expect(page.getByRole('alert')).toHaveText('Rooms use this rule set. Take them off first.');

  await page.getByRole('link', { name: roomName }).click();
  await expect(page.getByTestId('room-site-rules')).toContainText(setName);
});

test('Read-only Operator sees the set but cannot change it', async ({ page }) => {
  await signIn(page, 'reader@e2e.test', 'reader');
  await page.goto('/site-rules');
  await page.getByRole('link', { name: setName }).click();
  await expect(page.getByLabel(/Domains, one per line/)).toBeDisabled();
  await expect(page.getByRole('button', { name: 'Publish draft' })).toHaveCount(0);
  await expect(page.getByRole('form', { name: 'New rule set' })).toHaveCount(0);
});

test('another organization neither sees nor opens the set', async ({ page }) => {
  await signIn(page, 'other@e2e.test', 'other', 'e2e-other');
  await page.goto('/site-rules');
  await expect(page.getByRole('heading', { name: 'Website rules', level: 1 })).toBeVisible();
  await expect(page.getByRole('link', { name: setName })).toHaveCount(0);
});
