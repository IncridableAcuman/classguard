import type { Entry, Part } from './types';

// Each part of the console has its own file in dict/, so pages can be translated without touching each other.
const parts = import.meta.glob<{ default: Part }>('./dict/*.ts', { eager: true });

function merge(language: 'uz' | 'ru'): Record<string, Entry> {
  const all: Record<string, Entry> = {};
  for (const part of Object.values(parts)) Object.assign(all, part.default[language]);
  return all;
}

export const dictionaries: Record<'uz' | 'ru', Record<string, Entry>> = { uz: merge('uz'), ru: merge('ru') };
