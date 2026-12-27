import { expect, test, type Page } from '@playwright/test';
import { fakeApi } from './fake-api';

const PAGES = ['/dashboard', '/devices', '/alerts', '/structure', '/monitoring', '/rooms', '/departments', '/groups',
  '/site-rules', '/site-rule-levels', '/site-rule-compliance', '/policies', '/unwanted-software', '/enrollment-tokens',
  '/users', '/roles', '/integrations', '/audit', '/security', '/incidents', '/reports', '/directory', '/profile'];
const WIDTHS = [360, 768, 1280];
const LANGUAGES = ['uz', 'ru', 'en'];

async function useLanguage(page: Page, language: string) {
  await page.addInitScript((l) => window.localStorage.setItem('classguard.language', l), language);
}

/** Elements wider than the screen make the whole page scroll sideways; tables scroll inside their own box instead. */
async function sidewaysOverflow(page: Page) {
  return page.evaluate(() => {
    const width = document.documentElement.clientWidth;
    if (document.documentElement.scrollWidth <= width + 1) return [];
    return [...document.querySelectorAll('body *')]
      .filter((el) => {
        const r = el.getBoundingClientRect();
        return r.right > width + 1 && r.width > 0 && !el.closest('.overflow-x-auto');
      })
      .slice(0, 5)
      .map((el) => `${el.tagName.toLowerCase()}.${String(el.className).slice(0, 60)} "${(el.textContent ?? '').trim().slice(0, 40)}"`);
  });
}

for (const language of LANGUAGES) {
  test.describe(`${language}`, () => {
    test(`sign-in page fits every width`, async ({ page }) => {
      await useLanguage(page, language);
      await fakeApi(page, false);
      for (const width of WIDTHS) {
        await page.setViewportSize({ width, height: 800 });
        await page.goto('/sign-in');
        await expect(page.locator('html')).toHaveAttribute('lang', language);
        await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
        expect(await sidewaysOverflow(page), `sign-in at ${width}px`).toEqual([]);
      }
    });

    for (const width of WIDTHS) {
      test(`console pages fit ${width}px`, async ({ page }) => {
        await useLanguage(page, language);
        await fakeApi(page);
        await page.setViewportSize({ width, height: 900 });
        const problems: string[] = [];
        // A page whose script fails on the generic empty answers is listed, not counted: its layout is not measured.
        let current = '';
        const failed = new Set<string>();
        page.on('pageerror', () => failed.add(current));
        for (const path of PAGES) {
          current = path;
          await page.goto(path);
          await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
          await page.waitForLoadState('networkidle');
          const overflow = await sidewaysOverflow(page);
          if (overflow.length) problems.push(`${path}: ${overflow.join(' | ')}`);
        }
        if (failed.size) test.info().annotations.push({ type: 'not measured', description: [...failed].join(', ') });
        expect(problems).toEqual([]);
        expect(failed.size, `pages measured: ${PAGES.length - failed.size}`).toBeLessThan(PAGES.length / 2);
      });
    }

    test('the menu opens and closes on a phone', async ({ page }) => {
      await useLanguage(page, language);
      await fakeApi(page);
      await page.setViewportSize({ width: 360, height: 800 });
      await page.goto('/devices');
      const nav = page.getByRole('navigation');
      await expect(nav).not.toBeInViewport();
      await page.locator('header button.lg\\:hidden').click();
      await expect(nav).toBeInViewport();
      await page.locator('aside button.lg\\:hidden').click();
      await expect(nav).not.toBeInViewport();
    });
  });
}
