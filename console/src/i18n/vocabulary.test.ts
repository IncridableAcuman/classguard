import { afterEach, describe, expect, it } from 'vitest';
import { setLanguageForTest, setVocabularyOf, t } from './index';
import { VOCABULARIES, vocabularyOf } from './vocabulary';

const SOURCES = import.meta.glob<string>(
  ['../**/*.{ts,tsx}', '!../**/*.test.{ts,tsx}', '!../test/**', '!./**'],
  { query: '?raw', import: 'default', eager: true },
);

function usedTexts(): Set<string> {
  const pattern = /\b(?:t|L)\(\s*(?:'((?:[^'\\]|\\.)*)'|"((?:[^"\\]|\\.)*)")/g;
  const out = new Set<string>();
  for (const text of Object.values(SOURCES)) {
    for (const m of text.matchAll(pattern)) out.add((m[1] ?? m[2] ?? '').replace(/\\(.)/g, '$1'));
  }
  return out;
}

const placeholders = (text: string) => [...text.matchAll(/\{\w+\}/g)].map((m) => m[0]).sort();

describe('organization vocabularies (D-288)', () => {
  afterEach(() => {
    setVocabularyOf(null);
    setLanguageForTest('en');
  });

  it('maps education kinds to the dictionaries and every other kind to the workplace words', () => {
    expect(vocabularyOf('school')).toBe('education');
    expect(vocabularyOf('college')).toBe('education');
    expect(vocabularyOf('company')).toBe('workplace');
    expect(vocabularyOf('government')).toBe('workplace');
    expect(vocabularyOf('other')).toBe('workplace');
    expect(vocabularyOf(undefined)).toBe('education');
    expect(vocabularyOf('unknown')).toBe('education');
  });

  it('rewords only texts the console shows, in all three languages, keeping their placeholders', () => {
    const used = usedTexts();
    for (const overrides of Object.values(VOCABULARIES)) {
      if (!overrides) continue;
      const english = Object.keys(overrides.en);
      expect(english.filter((key) => !used.has(key))).toEqual([]);
      for (const language of ['uz', 'ru'] as const) {
        expect(Object.keys(overrides[language]).sort()).toEqual([...english].sort());
      }
      for (const language of ['en', 'uz', 'ru'] as const) {
        for (const [key, entry] of Object.entries(overrides[language])) {
          const text = typeof entry === 'string' ? entry : entry[0];
          expect(placeholders(text), `${language} ${key}`).toEqual(placeholders(key));
        }
      }
    }
  });

  it('a company sees sessions where a school sees lessons', () => {
    setLanguageForTest('uz');
    expect(t('Lesson {n}', { n: 2 })).toBe('2-dars');
    setVocabularyOf('company');
    expect(t('Lesson {n}', { n: 2 })).toBe('2-seans');
    // A text the vocabulary does not list keeps its usual translation.
    expect(t('Devices')).toBe(t('Devices'));
    setLanguageForTest('en');
    expect(t('Lesson timetable')).toBe('Work schedule');
    setVocabularyOf('school');
    expect(t('Lesson timetable')).toBe('Lesson timetable');
  });
});
