import { t } from './i18n';

/** The server's rule for group names (FR-DEV-007, M3-C7): 1 to 100 characters, no surrounding spaces, no control characters. */
export function groupNameProblem(name: string): string | null {
  if (name.length === 0 || name.trim().length === 0) return t('Enter a name.');
  if (name.trim() !== name) return t('Remove the spaces at the start or end.');
  if (name.length > 100) return t('The name can have at most 100 characters.');
  // eslint-disable-next-line no-control-regex
  if (/[\u0000-\u001f\u007f]/.test(name)) return t('The name cannot contain control characters.');
  return null;
}
