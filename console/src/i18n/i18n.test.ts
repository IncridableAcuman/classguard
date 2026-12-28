import { afterEach, describe, expect, it } from 'vitest';
import { dictionaries } from './dictionaries';
import { detectLanguage, L, setLanguageForTest, t, tc } from './index';
import type { Part } from './types';

const PARTS = import.meta.glob<{ default: Part }>('./dict/*.ts', { eager: true });

// The console's own source files (tests, test helpers and this folder left out), read as text.
const SOURCES = import.meta.glob<string>(
  ['../**/*.{ts,tsx}', '!../**/*.test.{ts,tsx}', '!../test/**', '!./**'],
  { query: '?raw', import: 'default', eager: true },
);

/** Every literal text given to t() or L(): '...', "..." or `...` without ${}. */
function usedTexts(): Map<string, string> {
  const used = new Map<string, string>();
  const pattern = /\b(?:t|L)\(\s*(?:'((?:[^'\\]|\\.)*)'|"((?:[^"\\]|\\.)*)"|`((?:[^`\\$]|\\.)*)`)/g;
  for (const [file, text] of Object.entries(SOURCES)) {
    for (const match of text.matchAll(pattern)) {
      const raw = match[1] ?? match[2] ?? match[3] ?? '';
      used.set(raw.replace(/\\(.)/g, '$1'), file);
    }
  }
  const contextual = /\btc\(\s*'([^']*)',\s*'((?:[^'\\]|\\.)*)'/g;
  for (const [file, text] of Object.entries(SOURCES)) {
    for (const match of text.matchAll(contextual)) used.set(`${match[1]}|${(match[2] ?? '').replace(/\\(.)/g, '$1')}`, file);
  }
  return used;
}

const placeholders = (text: string) => [...text.matchAll(/\{(\w+)\}/g)].map((m) => m[1]).sort();

describe('translations (map 20.16)', () => {
  afterEach(() => setLanguageForTest('en'));

  it('every text in the console has an Uzbek and a Russian translation', () => {
    const missing: string[] = [];
    const used = usedTexts();
    expect(used.has('Pending')).toBe(true); // the source files are read
    for (const [text, file] of used) {
      for (const language of ['uz', 'ru'] as const) {
        if (dictionaries[language][text] === undefined) missing.push(`${language} ${file}: ${text}`);
      }
    }
    expect(missing).toEqual([]);
  });

  it('each text is translated in one dictionary file only', () => {
    // The files are merged in name order and the last one wins, so a second entry silently replaces the first
    // everywhere; the review sheet would also show a text users never see. A word that means different things in
    // different places gets a context key: tc('roomAlert', 'closed {time}') → 'roomAlert|closed {time}'.
    const twice: string[] = [];
    for (const language of ['uz', 'ru'] as const) {
      const first = new Map<string, string>();
      for (const [file, part] of Object.entries(PARTS)) {
        for (const english of Object.keys(part.default[language])) {
          const earlier = first.get(english);
          if (earlier) twice.push(`${language} ${JSON.stringify(english)}: ${earlier} and ${file}`);
          else first.set(english, file);
        }
      }
    }
    expect(twice).toEqual([]);
  });

  it('a translation keeps the placeholders of its English text', () => {
    const wrong: string[] = [];
    for (const language of ['uz', 'ru'] as const) {
      for (const [english, entry] of Object.entries(dictionaries[language])) {
        const forms = typeof entry === 'string' ? [entry] : entry;
        for (const form of forms) {
          if (placeholders(form).join() !== placeholders(english).join()) wrong.push(`${language}: ${english} → ${form}`);
        }
      }
    }
    expect(wrong).toEqual([]);
  });

  it('translates, fills placeholders and falls back to English', () => {
    expect(t('{count} new', { count: 3 })).toBe('3 new');
    setLanguageForTest('uz');
    expect(t('Devices')).toBe('Qurilmalar');
    expect(t('A text nobody translated')).toBe('A text nobody translated');
    setLanguageForTest('ru');
    expect(t(L('Devices'))).toBe('Устройства');
    expect(tc('action', 'Open')).toBe('Открыть');
    setLanguageForTest('en');
    expect(tc('action', 'Open')).toBe('Open');
  });

  it('chooses the Russian plural form by count', () => {
    setLanguageForTest('ru');
    expect(t('{count} devices', { count: 1 })).toBe('1 устройство');
    expect(t('{count} devices', { count: 3 })).toBe('3 устройства');
    expect(t('{count} devices', { count: 11 })).toBe('11 устройств');
    expect(t('{count} devices', { count: 25 })).toBe('25 устройств');
  });

  it('takes the first browser language it knows, otherwise Uzbek', () => {
    expect(detectLanguage(['de-DE', 'ru-RU', 'en'])).toBe('ru');
    expect(detectLanguage(['uz-Latn-UZ'])).toBe('uz');
    expect(detectLanguage(['fr'])).toBe('uz');
    expect(detectLanguage([])).toBe('uz');
  });
});
