/** A translation: one text, or for Russian three plural forms [one, few, many] chosen by vars.count. */
export type Entry = string | readonly [string, string, string];

/** The Uzbek and Russian texts of one part of the console, keyed by the English text. */
export interface Part {
  uz: Record<string, Entry>;
  ru: Record<string, Entry>;
}
