import { describe, expect, it } from 'vitest';
import { dictionaries } from './dictionaries';

/**
 * Map 20.16 (D-274): the wording a native reviewer would otherwise have to catch by hand. The Uzbek o', g' and the
 * tutuq belgisi use one apostrophe; user texts carry no developer words; and the console's key terms keep one
 * translation everywhere (the glossary of docs/product/CONSOLE_REVIEW.md).
 */
const SOURCES = import.meta.glob<string>(
  ['../**/*.{ts,tsx}', '!../**/*.test.{ts,tsx}', '!../test/**', '!./**'],
  { query: '?raw', import: 'default', eager: true },
);

const forms = (entry: string | readonly string[]) => (typeof entry === 'string' ? [entry] : [...entry]);

/** Placeholders and code-like words (device.revoked, read_only_operator) say nothing about the wording. */
const words = (text: string) => text.replace(/\{\w+\}/g, ' ').replace(/\b[\w-]+(?:[._][\w-]+)+\b/g, ' ');

/** English term → the stem its translation must contain. The same choices the dictionaries already make. */
const GLOSSARY: { term: RegExp; uz: RegExp; ru: RegExp }[] = [
  { term: /\borganizations?\b/i, uz: /tashkilot/i, ru: /организац/i },
  { term: /\brooms?\b/i, uz: /xona/i, ru: /кабинет/i },
  { term: /\bbranch(es)?\b/i, uz: /filial/i, ru: /филиал/i },
  { term: /\bdepartments?\b/i, uz: /bo'lim/i, ru: /отдел|подразделен/i },
  { term: /\bgroups?\b/i, uz: /guruh/i, ru: /групп/i },
  { term: /\bpolic(y|ies)\b/i, uz: /siyosat|qoida/i, ru: /политик|правил/i },
  { term: /\balerts?\b/i, uz: /ogohlantir|xabar/i, ru: /оповещ/i },
  { term: /\baudit log\b/i, uz: /jurnal/i, ru: /журнал/i },
  { term: /\bwebsite rules?\b/i, uz: /sayt qoida/i, ru: /правил/i },
  { term: /\bmaintenance\b/i, uz: /texnik xizmat/i, ru: /обслуживан/i },
  { term: /\bplatform operator\b/i, uz: /platforma operator/i, ru: /оператор[а-я]* платформ/i },
  { term: /\bagent\b/i, uz: /agent|dastur/i, ru: /агент/i },
  { term: /\benrollment\b/i, uz: /ro'yxat/i, ru: /регистрац/i },
  { term: /\bcomputers?\b/i, uz: /kompyuter|qurilma/i, ru: /компьютер|устройств/i },
  { term: /\bdevices?\b/i, uz: /qurilma|kompyuter/i, ru: /устройств|компьютер/i },
];

/** Texts where the term is an English name that must stay as it is: the API paths on the API reference page. */
const GLOSSARY_EXCEPTIONS = new Set(['For example: devices']);

/** Words of the builders, not of the users: decision and requirement numbers, protocol names. */
const DEVELOPER_WORDS = /\bheartbeat\b|\b(?:D|PA|FR-[A-Z]+|NFR-[A-Z]+)-\d+\b/i;

function usedTexts(): string[] {
  const pattern = /\b(?:t|L)\(\s*(?:'((?:[^'\\]|\\.)*)'|"((?:[^"\\]|\\.)*)")/g;
  const out: string[] = [];
  for (const text of Object.values(SOURCES)) for (const m of text.matchAll(pattern)) out.push(m[1] ?? m[2] ?? '');
  return out;
}

describe('wording (map 20.16, D-274)', () => {
  it('Uzbek writes o\', g\' and the tutuq belgisi with the ASCII apostrophe, and has no Cyrillic letter', () => {
    const wrong: string[] = [];
    for (const entry of Object.values(dictionaries.uz)) {
      for (const text of forms(entry)) {
        if (/[A-Za-z][‘ʻ’`][A-Za-z]/.test(text)) wrong.push(`apostrophe: ${text}`);
        if (/[А-Яа-яЁё]/.test(text)) wrong.push(`Cyrillic: ${text}`);
      }
    }
    expect(wrong).toEqual([]);
  });

  it('texts shown to users carry no developer words, in any language', () => {
    const wrong = usedTexts().filter((t) => DEVELOPER_WORDS.test(t));
    for (const language of ['uz', 'ru'] as const) {
      for (const entry of Object.values(dictionaries[language])) {
        for (const text of forms(entry)) if (DEVELOPER_WORDS.test(text)) wrong.push(`${language}: ${text}`);
      }
    }
    expect(wrong).toEqual([]);
  });

  it('each key term keeps its one translation (the glossary)', () => {
    const wrong: string[] = [];
    for (const language of ['uz', 'ru'] as const) {
      for (const [english, entry] of Object.entries(dictionaries[language])) {
        if (GLOSSARY_EXCEPTIONS.has(english)) continue;
        const source = words(english);
        const text = words(forms(entry).join(' '));
        for (const g of GLOSSARY) {
          if (g.term.test(source) && !g[language].test(text)) wrong.push(`${language} ${g.term.source}: ${english} → ${text}`);
        }
      }
    }
    expect(wrong).toEqual([]);
  });
});
