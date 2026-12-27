import { expect, test, type Page } from '@playwright/test';
import { mkdirSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { fakeApi } from './fake-api';

/**
 * Screen reader check (map 20.15): the built console in Chromium, read through Chromium's own accessibility tree
 * (DevTools Accessibility.getFullAXTree), the tree the browser hands to screen readers (NVDA, JAWS, Orca). On every
 * page in uz, ru and en it checks what a screen reader user meets: the page title, the landmarks to jump between, one
 * top heading, a name on everything that takes focus, the skip link, where focus goes after a page change, the phone
 * menu, and that a refusal is announced. It is not a run of a real screen reader: that stays with the Product Owner
 * (docs/product/CONSOLE_REVIEW.md).
 *
 * With CLASSGUARD_SR_EVIDENCE set to a directory, each page's tree is written there as the lines a screen reader can
 * read, in order (<language>/<page>.txt).
 */
const PAGES = ['/dashboard', '/devices', '/alerts', '/structure', '/monitoring', '/rooms', '/departments', '/groups',
  '/site-rules', '/site-rule-levels', '/site-rule-compliance', '/policies', '/unwanted-software', '/enrollment-tokens',
  '/users', '/roles', '/integrations', '/audit', '/security', '/incidents', '/reports', '/directory', '/profile'];
const LANGUAGES = ['uz', 'ru', 'en'] as const;
const evidence = process.env.CLASSGUARD_SR_EVIDENCE;

interface AXValue { value?: unknown }
interface AXNode {
  nodeId: string;
  ignored: boolean;
  role?: AXValue;
  name?: AXValue;
  properties?: { name: string; value: AXValue }[];
  childIds?: string[];
}

/** Chromium's accessibility tree: the nodes it does not ignore, in reading order, with role, name and depth. */
async function tree(page: Page) {
  const cdp = await page.context().newCDPSession(page);
  const { nodes } = (await cdp.send('Accessibility.getFullAXTree')) as unknown as { nodes: AXNode[] };
  await cdp.detach();
  const byId = new Map(nodes.map((n) => [n.nodeId, n]));
  const out: { role: string; name: string; depth: number; focusable: boolean; level?: number }[] = [];
  const walk = (id: string, depth: number) => {
    const n = byId.get(id);
    if (!n) return;
    const role = String(n.role?.value ?? '');
    const shown = !n.ignored && !['generic', 'none', 'InlineTextBox', 'LineBreak'].includes(role);
    if (shown) {
      const prop = (k: string) => n.properties?.find((p) => p.name === k)?.value.value;
      out.push({ role, name: String(n.name?.value ?? '').replace(/\s+/g, ' ').trim(), depth,
        focusable: prop('focusable') === true, level: prop('level') as number | undefined });
    }
    for (const child of n.childIds ?? []) walk(child, shown ? depth + 1 : depth);
  };
  if (nodes[0]) walk(nodes[0].nodeId, 0);
  return out;
}

/** The tree as text: one line per node; plain text is shown only where no named parent already says it. */
function transcript(nodes: Awaited<ReturnType<typeof tree>>) {
  const lines: string[] = [];
  const speaksContent = new Set(['link', 'button', 'heading', 'menuitem', 'tab', 'option', 'cell', 'columnheader',
    'rowheader', 'checkbox', 'radio', 'switch', 'listitem', 'label']);
  let quietBelow = Infinity;
  for (const n of nodes) {
    if (n.depth <= quietBelow) quietBelow = Infinity;
    if (n.depth > quietBelow) continue;
    if (n.role === 'StaticText') {
      if (n.name) lines.push(`${'  '.repeat(n.depth)}${n.name}`);
      continue;
    }
    const level = n.role === 'heading' && n.level ? ` ${n.level}` : '';
    lines.push(`${'  '.repeat(n.depth)}[${n.role}${level}]${n.name ? ` ${n.name}` : ''}`);
    if (speaksContent.has(n.role) && n.name) quietBelow = n.depth;
  }
  return lines.join('\n');
}

const count = (nodes: Awaited<ReturnType<typeof tree>>, role: string, level?: number) =>
  nodes.filter((n) => n.role === role && (level === undefined || n.level === level)).length;

/** Controls that take focus but have no name: a screen reader says only "button" or "edit". */
const CONTROLS = new Set(['button', 'link', 'textbox', 'combobox', 'checkbox', 'radio', 'switch', 'tab', 'menuitem',
  'searchbox', 'slider', 'spinbutton', 'listbox']);
const unnamed = (nodes: Awaited<ReturnType<typeof tree>>) =>
  nodes.filter((n) => CONTROLS.has(n.role) && !n.name).map((n) => n.role);

function keep(language: string, name: string, text: string) {
  if (!evidence) return;
  mkdirSync(join(evidence, language), { recursive: true });
  writeFileSync(join(evidence, language, `${name.replace(/^\//, '').replace(/\//g, '_')}.txt`), `${text}\n`);
}

async function useLanguage(page: Page, language: string) {
  await page.addInitScript((l) => window.localStorage.setItem('classguard.language', l), language);
}

const inMenu = (page: Page) => page.evaluate(() => !!document.activeElement?.closest('#console-menu'));

for (const language of LANGUAGES) {
  test.describe(language, () => {
    test('every page has its own title, landmarks, one top heading and names on its controls', async ({ page }) => {
      test.setTimeout(240_000);
      await useLanguage(page, language);
      await fakeApi(page);
      await page.setViewportSize({ width: 1280, height: 900 });
      const problems: string[] = [];
      const notMeasured: string[] = [];
      for (const path of PAGES) {
        await page.goto(path);
        await page.waitForLoadState('networkidle');
        const heading = page.locator('main h1');
        // A page that stays loading on the generic empty answers is listed, not counted.
        if (!(await heading.count())) {
          notMeasured.push(path);
          continue;
        }
        const name = (await heading.innerText()).replace(/\s+/g, ' ').trim();
        // WCAG 2.4.2: the title names the page, in the chosen language.
        await expect(page, path).toHaveTitle(`${name} · ClassGuard`);
        const nodes = await tree(page);
        // WCAG 1.3.1 / 2.4.1: one main area, the menu and the top bar to jump between; one top heading.
        if (count(nodes, 'main') !== 1) problems.push(`${path}: ${count(nodes, 'main')} main areas`);
        if (count(nodes, 'navigation') < 1) problems.push(`${path}: no navigation landmark`);
        if (count(nodes, 'banner') !== 1) problems.push(`${path}: ${count(nodes, 'banner')} banners`);
        if (count(nodes, 'heading', 1) !== 1) problems.push(`${path}: ${count(nodes, 'heading', 1)} top headings`);
        // WCAG 4.1.2: everything that can be reached has a name.
        for (const role of unnamed(nodes)) problems.push(`${path}: ${role} without a name`);
        keep(language, path, transcript(nodes));
      }
      if (notMeasured.length) test.info().annotations.push({ type: 'not measured', description: notMeasured.join(', ') });
      expect(problems).toEqual([]);
      expect(notMeasured.length, `pages measured: ${PAGES.length - notMeasured.length}`).toBeLessThan(3);
    });

    test('the skip link comes first and leads into the page; a page change puts focus on its heading', async ({ page }) => {
      await useLanguage(page, language);
      await fakeApi(page);
      await page.setViewportSize({ width: 1280, height: 900 });
      await page.goto('/devices');
      await expect(page.locator('main h1')).toBeVisible();
      await page.waitForLoadState('networkidle');
      await page.keyboard.press('Tab');
      await expect(page.locator('a[href="#main"]')).toBeFocused();
      await page.keyboard.press('Enter');
      expect(await page.evaluate(() => document.activeElement?.id)).toBe('main');

      // A move from the menu by keyboard: focus lands on the new page's heading, which the screen reader reads.
      await page.locator('nav a[href="/alerts"]').focus();
      await page.keyboard.press('Enter');
      await expect(page).toHaveURL(/\/alerts$/);
      const heading = page.locator('main h1');
      await expect(heading).toBeFocused();
      await expect(page).toHaveTitle(`${(await heading.innerText()).trim()} · ClassGuard`);
    });

    test('on a phone the closed menu is out of reach and the opened one takes focus', async ({ page }) => {
      await useLanguage(page, language);
      await fakeApi(page);
      await page.setViewportSize({ width: 360, height: 800 });
      await page.goto('/devices');
      await expect(page.locator('main h1')).toBeVisible();
      await page.waitForLoadState('networkidle');
      // The closed menu is not in the tree a screen reader reads, and Tab never lands in it.
      expect(count(await tree(page), 'navigation')).toBe(0);
      for (let i = 0; i < 15; i++) {
        await page.keyboard.press('Tab');
        expect(await inMenu(page), `Tab ${i + 1}`).toBe(false);
      }
      const open = page.locator('button[aria-controls="console-menu"]');
      await open.click();
      expect(await inMenu(page)).toBe(true);
      expect(count(await tree(page), 'navigation')).toBe(1);
      await page.keyboard.press('Escape');
      await expect(open).toBeFocused();
      expect(count(await tree(page), 'navigation')).toBe(0);
    });

    test('the sign-in page is titled and a refusal is announced', async ({ page }) => {
      await useLanguage(page, language);
      await fakeApi(page, false);
      await page.goto('/sign-in');
      const heading = page.getByRole('heading', { level: 1 });
      await expect(heading).toBeVisible();
      await page.waitForLoadState('networkidle');
      await expect(page).toHaveTitle(`${(await heading.innerText()).trim()} · ClassGuard`);
      const nodes = await tree(page);
      expect(unnamed(nodes)).toEqual([]);
      keep(language, 'sign-in', transcript(nodes));
      const fields = page.locator('form input:not([type="hidden"])');
      for (let i = 0; i < await fields.count(); i++) {
        await fields.nth(i).fill(i === 0 ? 'maktab-7' : i === 1 ? 'owner@example.org' : 'wrong-password');
      }
      await page.locator('form button[type="submit"]').click();
      // role="alert" is read out at once, without moving focus.
      const alert = page.locator('[role="alert"]');
      await expect(alert.first()).toBeVisible();
      expect((await alert.first().innerText()).trim().length).toBeGreaterThan(5);
    });
  });
}
