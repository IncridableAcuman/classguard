import type { PolicySettings } from './api/types';
import { t } from './i18n';

/** Words for the defined settings (FR-POL-001); "not managed" when a policy leaves a setting alone. */
export function settingLabel(setting: string): string {
  if (setting === 'firewall') return t('Firewall');
  if (setting === 'screenLockMinutes') return t('Screen lock');
  return setting;
}

export function settingValue(setting: string, value: unknown): string {
  if (value === null || value === undefined) return t('Not managed');
  if (setting === 'firewall') return value === true ? t('On') : String(value);
  if (setting === 'screenLockMinutes') return t('After {count} min', { count: String(value) });
  return String(value);
}

export function settingsSummary(settings: PolicySettings): string {
  const parts: string[] = [];
  if (settings.firewall) parts.push(t('Firewall on'));
  if (settings.screenLockMinutes !== null) parts.push(t('Screen lock after {count} min', { count: settings.screenLockMinutes }));
  return parts.length === 0 ? t('No settings') : parts.join(' · ');
}

/** The server's rule for policy names: 1 to 100 characters, no surrounding spaces, no control characters. */
export function policyNameProblem(name: string): string | null {
  if (name.trim().length === 0) return t('Enter a name.');
  if (name.trim() !== name) return t('Remove the spaces at the start or end.');
  if (name.length > 100) return t('The name can have at most 100 characters.');
  // eslint-disable-next-line no-control-regex
  if (/[\u0000-\u001f\u007f]/.test(name)) return t('The name cannot contain control characters.');
  return null;
}

/** Screen-lock input: empty = not managed; otherwise a whole number from 1 to 60. */
export function lockProblem(text: string): string | null {
  if (text.trim() === '') return null;
  if (!/^\d+$/.test(text.trim())) return t('Enter whole minutes from 1 to 60, or leave empty.');
  const value = Number(text.trim());
  if (value < 1 || value > 60) return t('Enter whole minutes from 1 to 60, or leave empty.');
  return null;
}

export const OS_NAMES: Record<string, string> = { linux: 'Linux', windows: 'Windows', macos: 'macOS' };
