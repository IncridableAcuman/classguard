import type { AlertKind } from '../api/endpoints';

/** Group and sentence of each alert kind (map section 12). */
export const ALERT_KINDS: { kind: AlertKind; group: string; text: string }[] = [
  { kind: 'offline_long', group: 'Offline', text: 'Offline for more than 24 hours' },
  { kind: 'metrics_missing', group: 'Agent', text: 'Online but sends no metrics' },
  { kind: 'agent_restarts', group: 'Agent', text: 'Agent started three times or more in 24 hours' },
  { kind: 'rules_failing', group: 'Rules', text: 'Website rules cannot be applied' },
  { kind: 'disk_low', group: 'Storage', text: 'System disk almost full' },
  { kind: 'cpu_high', group: 'Performance', text: 'Processor above 90 % for 15 minutes' },
  { kind: 'memory_high', group: 'Performance', text: 'Memory above 90 % for 15 minutes' },
  { kind: 'suspected_copy', group: 'Security', text: 'Looks like a copy of another computer' },
];

export function alertText(kind: AlertKind): string {
  return ALERT_KINDS.find((k) => k.kind === kind)?.text ?? kind;
}
