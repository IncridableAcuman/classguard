import { computeAccessibleName } from 'dom-accessibility-api';

/**
 * Accessibility rules checked on every page state the unit tests reach (map 20.15, WCAG 2.2 A: 1.1.1, 1.3.1, 4.1.2):
 * each control and link has a name, each image a text alternative, each id is unique, and labels point to real fields.
 * Returns one line per problem.
 */
export function accessibilityProblems(root: ParentNode = document.body): string[] {
  const problems: string[] = [];
  const describe = (el: Element) => {
    const html = el.outerHTML.replace(/\s+/g, ' ');
    return html.length > 160 ? `${html.slice(0, 160)}…` : html;
  };
  const hidden = (el: Element) => el.closest('[hidden], [aria-hidden="true"], [inert]') !== null;

  const controls = root.querySelectorAll(
    'button, a[href], input:not([type="hidden"]), select, textarea, [role="button"], [role="link"], [role="checkbox"], '
      + '[role="tab"], [role="switch"], [role="combobox"], [role="menuitem"], [role="radio"], [role="dialog"], [role="slider"]',
  );
  for (const el of controls) {
    if (hidden(el)) continue;
    if (!computeAccessibleName(el).trim()) problems.push(`no accessible name: ${describe(el)}`);
  }
  for (const img of root.querySelectorAll('img, svg[role="img"]')) {
    if (hidden(img) || img.getAttribute('role') === 'presentation') continue;
    if (img.tagName === 'IMG' ? img.getAttribute('alt') === null : !computeAccessibleName(img).trim()) {
      problems.push(`image without a text alternative: ${describe(img)}`);
    }
  }
  const seen = new Map<string, number>();
  for (const el of root.querySelectorAll('[id]')) seen.set(el.id, (seen.get(el.id) ?? 0) + 1);
  for (const [id, count] of seen) if (count > 1) problems.push(`id "${id}" is used ${count} times`);
  for (const label of root.querySelectorAll('label[for]')) {
    const id = label.getAttribute('for')!;
    if (!document.getElementById(id)) problems.push(`label for a missing field "${id}": ${describe(label)}`);
  }
  for (const el of root.querySelectorAll('[aria-labelledby], [aria-describedby], [aria-controls]')) {
    for (const attr of ['aria-labelledby', 'aria-describedby', 'aria-controls']) {
      for (const id of (el.getAttribute(attr) ?? '').split(/\s+/).filter(Boolean)) {
        if (!document.getElementById(id)) problems.push(`${attr} names a missing element "${id}": ${describe(el)}`);
      }
    }
  }
  // 1.3.1 / 2.4.6: a loaded console page has one top heading, and headings do not skip levels downwards.
  const main = root.querySelector('main');
  if (main && !main.querySelector('[role="status"]')) {
    const tops = main.querySelectorAll('h1');
    if (tops.length !== 1) problems.push(`the page has ${tops.length} h1 headings`);
  }
  let previous = 0;
  for (const h of root.querySelectorAll('h1, h2, h3, h4, h5, h6')) {
    if (hidden(h) || h.closest('[role="dialog"]')) continue;
    const level = Number(h.tagName[1]);
    if (previous && level > previous + 1) problems.push(`heading h${level} follows h${previous}: ${describe(h)}`);
    previous = level;
  }
  return problems;
}
