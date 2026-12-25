import type { PolicySettings } from './api/types';

/** Words for the defined settings (FR-POL-001); "not managed" when a policy leaves a setting alone. */
export function settingLabel(setting: string): string {
  if (setting === 'firewall') return 'Firewall';
  if (setting === 'screenLockMinutes') return 'Screen lock';
  return setting;
}

export function settingValue(setting: string, value: unknown): string {
  if (value === null || value === undefined) return 'Not managed';
  if (setting === 'firewall') return value === true ? 'On' : String(value);
  if (setting === 'screenLockMinutes') return `After ${value} min`;
  return String(value);
}

export function settingsSummary(settings: PolicySettings): string {
  const parts: string[] = [];
  if (settings.firewall) parts.push('Firewall on');
  if (settings.screenLockMinutes !== null) parts.push(`Screen lock after ${settings.screenLockMinutes} min`);
  return parts.length === 0 ? 'No settings' : parts.join(' · ');
}

/** The server's rule for policy names: 1 to 100 characters, no surrounding spaces, no control characters. */
export function policyNameProblem(name: string): string | null {
  if (name.trim().length === 0) return 'Enter a name.';
  if (name.trim() !== name) return 'Remove the spaces at the start or end.';
  if (name.length > 100) return 'The name can have at most 100 characters.';
  // eslint-disable-next-line no-control-regex
  if (/[\u0000-\u001f\u007f]/.test(name)) return 'The name cannot contain control characters.';
  return null;
}

/** Screen-lock input: empty = not managed; otherwise a whole number from 1 to 60. */
export function lockProblem(text: string): string | null {
  if (text.trim() === '') return null;
  if (!/^\d+$/.test(text.trim())) return 'Enter whole minutes from 1 to 60, or leave empty.';
  const value = Number(text.trim());
  if (value < 1 || value > 60) return 'Enter whole minutes from 1 to 60, or leave empty.';
  return null;
}

export const OS_NAMES: Record<string, string> = { linux: 'Linux', windows: 'Windows', macos: 'macOS' };
