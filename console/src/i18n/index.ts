import { dictionaries } from './dictionaries';
import { VOCABULARIES, vocabularyOf, type Vocabulary } from './vocabulary';
import type { Entry } from './types';

/**
 * Console languages (map 20.16, CORE-05): Uzbek (Latin script), Russian and English.
 *
 * The English text is the key: `t('Devices')`. A missing translation shows the English text, so a page never breaks.
 * Texts kept in constants are marked with `L('...')` and translated where they are shown with `t(value)`; the
 * completeness test (i18n.test.ts) reads every `t('...')` and `L('...')` in the source.
 *
 * The language is chosen once when the console loads: a choice made in the console, otherwise the browser's language,
 * otherwise Uzbek. Changing it reloads the page, so every text, date and number is drawn again in the new language.
 * Only the language code is kept in localStorage; it is not a secret and identifies no one.
 */
export type Language = 'uz' | 'ru' | 'en';

export const LANGUAGES: { code: Language; name: string }[] = [
  { code: 'uz', name: "O'zbekcha" },
  { code: 'ru', name: 'Русский' },
  { code: 'en', name: 'English' },
];

const STORAGE_KEY = 'classguard.language';
// English keeps the browser's own date format.
const LOCALE: Record<Language, string | undefined> = { uz: 'uz-Latn-UZ', ru: 'ru-RU', en: undefined };

function isLanguage(value: unknown): value is Language {
  return value === 'uz' || value === 'ru' || value === 'en';
}

function stored(): Language | null {
  try {
    const value = window.localStorage?.getItem(STORAGE_KEY);
    return isLanguage(value) ? value : null;
  } catch {
    return null;
  }
}

/** The first browser language the console has, or Uzbek. */
export function detectLanguage(preferred: readonly string[] = browserLanguages()): Language {
  for (const tag of preferred) {
    const base = tag.toLowerCase().split('-')[0];
    if (isLanguage(base)) return base;
  }
  return 'uz';
}

function browserLanguages(): readonly string[] {
  if (typeof navigator === 'undefined') return [];
  return navigator.languages?.length ? navigator.languages : navigator.language ? [navigator.language] : [];
}

let current: Language = typeof window === 'undefined' ? 'en' : (stored() ?? detectLanguage());

function applyToDocument() {
  if (typeof document !== 'undefined') document.documentElement.lang = current;
}
applyToDocument();

export function language(): Language {
  return current;
}

/** The locale for dates and numbers in the chosen language. */
export function locale(): string | undefined {
  return LOCALE[current];
}

/** Keeps the choice and reloads the console in the new language. */
export function chooseLanguage(next: Language, reload: () => void = () => window.location.reload()) {
  if (next === current) return;
  try {
    window.localStorage?.setItem(STORAGE_KEY, next);
  } catch {
    // Without storage the choice lasts until the page is reloaded.
  }
  current = next;
  applyToDocument();
  reload();
}

/** For tests: switch the language without storing it or reloading. */
export function setLanguageForTest(next: Language) {
  current = next;
  applyToDocument();
}

let vocabulary: Vocabulary = 'education';

/**
 * D-288: the words of the signed-in organization's kind (vocabulary.ts). Set when the session is known; texts drawn
 * afterwards use them.
 */
export function setVocabularyOf(kind: string | null | undefined) {
  vocabulary = vocabularyOf(kind);
}

export function currentVocabulary(): Vocabulary {
  return vocabulary;
}

export type Vars = Record<string, string | number>;

/** Russian plural form: 0 one (1, 21), 1 few (2-4, 22-24), 2 many (0, 5-20, 11-14). */
function russianForm(count: number): 0 | 1 | 2 {
  const n = Math.abs(Math.trunc(count));
  if (n % 10 === 1 && n % 100 !== 11) return 0;
  if (n % 10 >= 2 && n % 10 <= 4 && (n % 100 < 12 || n % 100 > 14)) return 1;
  return 2;
}

function fill(text: string, vars?: Vars): string {
  if (!vars) return text;
  return text.replace(/\{(\w+)\}/g, (whole, name: string) => (name in vars ? String(vars[name]) : whole));
}

/**
 * Translates an English text. `{name}` is replaced by vars.name. A Russian entry can give three forms
 * [one, few, many]; the form is chosen by vars.count.
 */
export function t(english: string, vars?: Vars): string {
  const entry = VOCABULARIES[vocabulary]?.[current][english]
    ?? (current === 'en' ? english : dictionaries[current][english]);
  return render(entry ?? english, vars);
}

function render(entry: Entry, vars?: Vars): string {
  if (typeof entry === 'string') return fill(entry, vars);
  const count = typeof vars?.count === 'number' ? vars.count : Number(vars?.count ?? 0);
  return fill(entry[current === 'ru' ? russianForm(count) : 0] ?? entry[0], vars);
}

/**
 * Translates an English word that means different things in different places, e.g. tc('action', 'Open') for a
 * button next to 'Open' as a state. The dictionary key is 'action|Open'; English shows the word itself.
 */
export function tc(context: string, english: string, vars?: Vars): string {
  if (current === 'en') return fill(english, vars);
  const key = `${context}|${english}`;
  return dictionaries[current][key] === undefined ? fill(english, vars) : t(key, vars);
}

/** Marks a text kept in a constant for translation; translate it where it is shown with t(value). */
export function L<T extends string>(english: T): T {
  return english;
}
