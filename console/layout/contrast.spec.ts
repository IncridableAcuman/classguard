import { expect, test, type Page } from '@playwright/test';
import { fakeApi } from './fake-api';

const PAGES = ['/sign-in', '/dashboard', '/devices', '/alerts', '/rooms', '/site-rules', '/policies', '/users', '/roles',
  '/audit', '/security', '/reports', '/profile'];

/**
 * WCAG 2.2 1.4.3 (map 20.15): text contrast at least 4.5:1, or 3:1 for large text (24 px, or 18.66 px bold). Colours are
 * converted to sRGB through a canvas, so oklch() theme colours are measured as the browser paints them. Disabled
 * controls and hidden text are left out, as WCAG allows.
 */
async function lowContrast(page: Page) {
  return page.evaluate(() => {
    const ctx = document.createElement('canvas').getContext('2d', { willReadFrequently: true })!;
    const rgba = (color: string) => {
      ctx.clearRect(0, 0, 1, 1);
      ctx.fillStyle = '#000';
      ctx.fillStyle = color;
      ctx.fillRect(0, 0, 1, 1);
      const [r, g, b, a] = ctx.getImageData(0, 0, 1, 1).data;
      return [r!, g!, b!, a! / 255] as const;
    };
    const luminance = ([r, g, b]: readonly number[]) => {
      const c = [r!, g!, b!].map((v) => {
        const s = v / 255;
        return s <= 0.03928 ? s / 12.92 : ((s + 0.055) / 1.055) ** 2.4;
      });
      return 0.2126 * c[0]! + 0.7152 * c[1]! + 0.0722 * c[2]!;
    };
    const blend = (top: readonly number[], bottom: readonly number[]) =>
      [0, 1, 2].map((i) => top[i]! * top[3]! + bottom[i]! * (1 - top[3]!)).concat(1);
    /** The colour behind an element: its own and its ancestors' backgrounds, painted over white. */
    const background = (el: Element | null): number[] => {
      const layers: (readonly number[])[] = [];
      for (let e = el; e; e = e.parentElement) {
        const style = getComputedStyle(e);
        if (style.backgroundImage !== 'none') return [];
        const c = rgba(style.backgroundColor);
        if (c[3] > 0) layers.push(c);
        if (c[3] >= 1) break;
      }
      let color: number[] = [...rgba(getComputedStyle(document.body).backgroundColor)];
      if (color[3]! < 1) color = blend(color, [255, 255, 255, 1]);
      for (const layer of layers.reverse()) color = blend(layer, color);
      return color;
    };
    const found: string[] = [];
    const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
    const seen = new Set<Element>();
    while (walker.nextNode()) {
      const node = walker.currentNode;
      const el = node.parentElement;
      if (!el || seen.has(el) || !node.textContent?.trim()) continue;
      seen.add(el);
      if (el.closest('[aria-hidden="true"], .sr-only, :disabled, [aria-disabled="true"], option, select')) continue;
      const box = el.getBoundingClientRect();
      const style = getComputedStyle(el);
      if (box.width === 0 || box.height === 0 || style.visibility === 'hidden' || Number(style.opacity) < 0.1) continue;
      const back = background(el);
      if (!back.length) continue; // text over a gradient or picture: not measured
      const fore = blend(rgba(style.color), back);
      const [l1, l2] = [luminance(fore), luminance(back)].sort((a, b) => b - a);
      const ratio = (l1! + 0.05) / (l2! + 0.05);
      const size = parseFloat(style.fontSize);
      const large = size >= 24 || (size >= 18.66 && Number(style.fontWeight) >= 700);
      if (ratio < (large ? 3 : 4.5) - 0.05) {
        found.push(`${ratio.toFixed(2)}:1 "${node.textContent.trim().slice(0, 40)}" (${el.tagName.toLowerCase()}.${String(el.className).slice(0, 50)})`);
      }
    }
    return found;
  });
}

for (const theme of ['light', 'dark'] as const) {
  test(`text contrast in the ${theme} theme`, async ({ page }) => {
    await page.emulateMedia({ colorScheme: theme });
    await page.addInitScript(() => window.localStorage.setItem('classguard.language', 'uz'));
    const problems: string[] = [];
    for (const path of PAGES) {
      await fakeApi(page, path !== '/sign-in');
      await page.goto(path);
      await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
      await page.waitForLoadState('networkidle');
      for (const p of await lowContrast(page)) problems.push(`${path}: ${p}`);
      await page.unrouteAll({ behavior: 'ignoreErrors' });
    }
    expect([...new Set(problems)]).toEqual([]);
  });
}

/** WCAG 2.4.7 and 2.1.1 (map 20.15): the keyboard reaches the controls, and the focused one is visibly marked. */
for (const path of ['/sign-in', '/devices', '/policies']) {
  test(`keyboard focus is visible on ${path}`, async ({ page }) => {
    await fakeApi(page, path !== '/sign-in');
    await page.setViewportSize({ width: 1280, height: 900 });
    await page.goto(path);
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
    await page.waitForLoadState('networkidle');
    const unmarked: string[] = [];
    let reached = 0;
    for (let i = 0; i < 25; i++) {
      await page.keyboard.press('Tab');
      const result = await page.evaluate(() => {
        const el = document.activeElement as HTMLElement | null;
        if (!el || el === document.body) return null;
        const s = getComputedStyle(el);
        const marked = (s.outlineStyle !== 'none' && parseFloat(s.outlineWidth) > 0) || s.boxShadow !== 'none'
          || el.matches(':has(:focus-visible)') || s.textDecorationLine.includes('underline');
        return { marked, name: `${el.tagName.toLowerCase()} "${(el.getAttribute('aria-label') ?? el.textContent ?? '').trim().slice(0, 30)}"` };
      });
      if (!result) continue;
      reached++;
      if (!result.marked) unmarked.push(result.name);
    }
    expect(reached).toBeGreaterThan(3);
    expect([...new Set(unmarked)]).toEqual([]);
  });
}
