import { L, locale, t } from './i18n';
import type { Connection, DeviceState, Os, Ownership } from './api/types';

const STATE: Record<DeviceState, string> = {
  pending: L('Pending'),
  active: L('Active'),
  revoked: L('Revoked'),
  retired: L('Retired'),
};
const CONNECTION: Record<Connection, string> = {
  online: L('Online'),
  offline: L('Offline'),
  never_connected: L('Never connected'),
  checking: L('Checking'),
};
const OS: Record<Os, string> = { linux: 'Linux', windows: 'Windows', macos: 'macOS' };
const OWNERSHIP: Record<Ownership, string> = {
  corporate: L('Corporate'),
  byod: 'BYOD',
  shared: L('Shared'),
  kiosk: L('Kiosk'),
};

export const stateLabel = (s: DeviceState) => (STATE[s] ? t(STATE[s]) : s);
export const connectionLabel = (c: Connection) => (CONNECTION[c] ? t(CONNECTION[c]) : c);
export const osLabel = (o: Os) => OS[o] ?? o;
export const ownershipLabel = (o: Ownership) => (OWNERSHIP[o] ? t(OWNERSHIP[o]) : o);

export function dateTime(value: string | null | undefined): string {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return date.toLocaleString(locale(), {
    year: 'numeric',
    month: 'short',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  });
}

/** "5 min ago" relative to the server's time of the answer, never the browser clock alone. */
export function ago(value: string | null, serverTime?: string): string {
  if (!value) return t('Never');
  const now = serverTime ? new Date(serverTime).getTime() : Date.now();
  const seconds = Math.max(0, Math.round((now - new Date(value).getTime()) / 1000));
  if (seconds < 60) return t('{count} s ago', { count: seconds });
  if (seconds < 3600) return t('{count} min ago', { count: Math.floor(seconds / 60) });
  if (seconds < 86400) return t('{count} h ago', { count: Math.floor(seconds / 3600) });
  return t('{count} d ago', { count: Math.floor(seconds / 86400) });
}

export function eventTypeLabel(type: string): string {
  const text = type.replace(/_/g, ' ');
  return text.charAt(0).toUpperCase() + text.slice(1);
}
