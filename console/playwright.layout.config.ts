import { defineConfig } from '@playwright/test';

/**
 * Layout checks (map 20.14): the built console in a real browser at phone, tablet and desktop widths, in Uzbek,
 * Russian and English. The server is replaced by answers inside the browser (layout/fake-api.ts), so the check needs
 * no database. It measures layout only; behaviour is covered by the unit tests and e2e/ against a real server.
 * Run: npx vite build --outDir /tmp/console-layout && CLASSGUARD_LAYOUT_DIST=/tmp/console-layout npx playwright test -c playwright.layout.config.ts
 */
const dist = process.env.CLASSGUARD_LAYOUT_DIST ?? 'dist';

export default defineConfig({
  testDir: './layout',
  timeout: 60_000,
  workers: 2,
  reporter: [['list']],
  use: {
    baseURL: 'http://127.0.0.1:4317',
    trace: 'off',
    launchOptions: process.env.CLASSGUARD_E2E_CHROMIUM ? { executablePath: process.env.CLASSGUARD_E2E_CHROMIUM } : {},
  },
  webServer: {
    command: `npx vite preview --outDir ${dist} --host 127.0.0.1 --port 4317 --strictPort`,
    url: 'http://127.0.0.1:4317/sign-in',
    reuseExistingServer: false,
  },
});
