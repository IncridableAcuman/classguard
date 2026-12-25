import { defineConfig } from '@playwright/test';

/**
 * End-to-end checks against a REAL running server (the insecure-test build on a test-marked scratch database, see
 * docs/implementation/M3_CONSOLE_E2E.md). Nothing is mocked: every request goes through the server's authorization,
 * business logic and database. The server address and the file with the test accounts come from the environment;
 * without CLASSGUARD_E2E_ACCOUNTS the tests are skipped, never reported as passed.
 */
export default defineConfig({
  testDir: './e2e',
  timeout: 30_000,
  workers: 1,
  reporter: [['list']],
  use: {
    baseURL: process.env.CLASSGUARD_E2E_URL ?? 'https://localhost:8443',
    // The scratch server's certificate comes from a local test authority made for the run.
    ignoreHTTPSErrors: true,
    trace: 'off',
    // Optional: an already installed Chromium, so a run needs no browser download.
    launchOptions: process.env.CLASSGUARD_E2E_CHROMIUM
      ? { executablePath: process.env.CLASSGUARD_E2E_CHROMIUM }
      : {},
  },
});
