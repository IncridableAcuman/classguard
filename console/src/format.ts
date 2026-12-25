import type { Connection, DeviceState, Os, Ownership } from './api/types';

const STATE: Record<DeviceState, string> = {
  pending: 'Pending',
  active: 'Active',
  revoked: 'Revoked',
  retired: 'Retired',
};
const CONNECTION: Record<Connection, string> = {
  online: 'Online',
  offline: 'Offline',
  never_connected: 'Never connected',
  checking: 'Checking',
};
const OS: Record<Os, string> = { linux: 'Linux', windows: 'Windows', macos: 'macOS' };
const OWNERSHIP: Record<Ownership, string> = {
  corporate: 'Corporate',
  byod: 'BYOD',
  shared: 'Shared',
  kiosk: 'Kiosk',
};

export const stateLabel = (s: DeviceState) => STATE[s] ?? s;
export const connectionLabel = (c: Connection) => CONNECTION[c] ?? c;
export const osLabel = (o: Os) => OS[o] ?? o;
export const ownershipLabel = (o: Ownership) => OWNERSHIP[o] ?? o;

export function dateTime(value: string | null | undefined): string {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return date.toLocaleString(undefined, {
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
  if (!value) return 'Never';
  const now = serverTime ? new Date(serverTime).getTime() : Date.now();
  const seconds = Math.max(0, Math.round((now - new Date(value).getTime()) / 1000));
  if (seconds < 60) return `${seconds} s ago`;
  if (seconds < 3600) return `${Math.floor(seconds / 60)} min ago`;
  if (seconds < 86400) return `${Math.floor(seconds / 3600)} h ago`;
  return `${Math.floor(seconds / 86400)} d ago`;
}

export function eventTypeLabel(type: string): string {
  const text = type.replace(/_/g, ' ');
  return text.charAt(0).toUpperCase() + text.slice(1);
}
