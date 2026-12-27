import { describe, expect, it } from 'vitest';
import type { Entry, Part } from './types';

/**
 * Map 20.16 (D-274): the sheet for the native review of the translations (docs/product/CONSOLE_REVIEW.md). With
 * CLASSGUARD_I18N_REVIEW set to a file path it writes one CSV row per text: the part of the console, the pages that
 * show it, the English text, the Uzbek and the Russian translation, and empty columns for the reviewer's notes.
 * Run: CLASSGUARD_I18N_REVIEW=/path/review.csv npx vitest run src/i18n/review.test.ts
 */
// The console is typed for the browser (no @types/node): only the Node parts the sheet needs.
declare const process: { env: Record<string, string | undefined> };
type FileSystem = { writeFileSync(path: string, data: string): void };

const parts = import.meta.glob<{ default: Part }>('./dict/*.ts', { eager: true });
const SOURCES = import.meta.glob<string>(
  ['../**/*.{ts,tsx}', '!../**/*.test.{ts,tsx}', '!../test/**', '!./**'],
  { query: '?raw', import: 'default', eager: true },
);

const cell = (value: string) => `"${value.replace(/"/g, '""')}"`;
const show = (entry: Entry | undefined) => (entry === undefined ? '' : typeof entry === 'string' ? entry : entry.join(' | '));

/** Every text with the source files that show it. */
function places(): Map<string, Set<string>> {
  const pattern = /\b(?:t|L)\(\s*(?:'((?:[^'\\]|\\.)*)'|"((?:[^"\\]|\\.)*)")/g;
  const where = new Map<string, Set<string>>();
  for (const [file, text] of Object.entries(SOURCES)) {
    const name = file.split('/').pop()!.replace(/\.tsx?$/, '');
    for (const m of text.matchAll(pattern)) {
      const key = (m[1] ?? m[2] ?? '').replace(/\\(.)/g, '$1');
      if (!where.has(key)) where.set(key, new Set());
      where.get(key)!.add(name);
    }
  }
  return where;
}

function reviewSheet(): string {
  const where = places();
  const rows = [['part', 'shown on', 'English', "O'zbekcha", 'Русский', 'uz note', 'ru note'].map(cell).join(',')];
  const seen = new Set<string>();
  for (const [file, part] of Object.entries(parts).sort(([a], [b]) => a.localeCompare(b))) {
    const name = file.replace(/^\.\/dict\//, '').replace(/\.ts$/, '');
    for (const english of Object.keys(part.default.uz)) {
      if (seen.has(english)) continue;
      seen.add(english);
      rows.push([name, [...(where.get(english) ?? [])].sort().join(' '), english, show(part.default.uz[english]),
        show(part.default.ru[english]), '', ''].map(cell).join(','));
    }
  }
  return `\uFEFF${rows.join('\r\n')}\r\n`;
}

describe('translation review sheet (map 20.16)', () => {
  it('has one row per text with both translations', async () => {
    const sheet = reviewSheet();
    const lines = sheet.trim().split('\r\n');
    expect(lines[0]).toContain('"English"');
    expect(lines.length).toBeGreaterThan(1000);
    expect(sheet).toContain('"Devices","Qurilmalar","Устройства"');
    const target = process.env.CLASSGUARD_I18N_REVIEW;
    if (target) {
      const fs = (await import(/* @vite-ignore */ 'node:fs' as string)) as FileSystem;
      fs.writeFileSync(target, sheet);
    }
  });
});
