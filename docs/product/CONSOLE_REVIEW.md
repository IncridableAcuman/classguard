# Console: screen reader check and translation review (map 20.15, 20.16, D-274)

Two checks that only people can finish. The automated part runs with the console tests; this page says what is left for the Product Owner and how to do it.

## What is already checked automatically

- **Screen reader structure** (`console/layout/screen-reader.spec.ts`): 23 pages and the sign-in page in uz, ru and en, read through Chromium's own accessibility tree (the tree NVDA and other screen readers get). It checks:
  - each page has its own title in the chosen language;
  - there is one main area, the menu and the top bar as landmarks, and one top heading;
  - nothing that takes focus is left without a name;
  - the skip link comes first;
  - after a page change, focus is on the new page's heading;
  - on a phone, the closed menu is out of reach;
  - a refused sign-in is read out at once.
- **Wording** (`console/src/i18n/wording.test.ts`):
  - every text has uz and ru translations, with the same placeholders;
  - Uzbek writes o', g' and the tutuq belgisi with the ASCII apostrophe and has no Cyrillic;
  - no user text contains "heartbeat" or a decision number;
  - the key terms below keep one translation everywhere.

Run the screen reader check:

```
cd console
npx vite build --outDir /tmp/console-layout
CLASSGUARD_LAYOUT_DIST=/tmp/console-layout CLASSGUARD_SR_EVIDENCE=/tmp/console-sr npx playwright test -c playwright.layout.config.ts layout/screen-reader.spec.ts
```

`/tmp/console-sr/<language>/<page>.txt` then holds, per page, the lines a screen reader can read, in order.

## Left for the Product Owner

### 1. A real screen reader (about 30 minutes, Windows)

On a Windows computer with [NVDA](https://www.nvaccess.org) (free), open the console in Chrome or Edge and sign in. Do it once in Uzbek and once in Russian:

1. Press Tab once: NVDA says "Skip to content". Press Enter. The next Tab lands in the page, not in the menu.
2. Press D (next landmark): NVDA names the menu ("Main"), the top bar and the main area.
3. Press 1: NVDA reads the page's top heading. Press H for the other headings.
4. Open "Alerts" from the menu with Enter: NVDA says the new page title and its heading, without you moving.
5. On the Devices page, Tab through the filters: each field and button is read with its name.
6. On the Rooms page open a branch and press "Rename…": NVDA reads the dialog title; Escape closes it and NVDA is back on the button.
7. Sign out, then sign in with a wrong password: NVDA reads the refusal without you moving.

Write down each step where NVDA says something unclear, says nothing, or reads English on an Uzbek or Russian page.

### 2. Native review of the translations

Make the sheet (one row per text, 2 600+ rows):

```
cd console
CLASSGUARD_I18N_REVIEW=/tmp/classguard-review.csv npx vitest run src/i18n/review.test.ts
```

Open it in Excel or LibreOffice (UTF-8, comma). The columns are: part, pages, English, Uzbek, Russian, and empty "uz note" and "ru note" columns.

- A reviewer whose first language is Uzbek fills in "uz note".
- A reviewer whose first language is Russian fills in "ru note".
- Only the rows that need a change get a note: write the better text, or say why.
- Start with the parts a teacher or school administrator sees every day: devices, rooms, dashboard, signIn, alerts. Then the rest.

### Key terms (glossary)

| English | O'zbekcha | Русский |
|---|---|---|
| organization | tashkilot | организация |
| room | xona | кабинет |
| branch | filial | филиал |
| department | bo'lim | отдел |
| group | guruh | группа |
| policy | siyosat | политика |
| alert | ogohlantirish | оповещение |
| audit log | audit jurnali | журнал аудита |
| website rules | sayt qoidalari | правила для сайтов |
| maintenance | texnik xizmat | обслуживание |
| Platform Operator | platforma operatori | оператор платформы |
| agent | agent | агент |
| enrollment | ro'yxatga olish | регистрация |
| computer / device | kompyuter / qurilma | компьютер / устройство |

If the reviewer wants a different word for a key term, change it here and in `GLOSSARY` of `wording.test.ts`; the test then lists every text that still uses the old one.
