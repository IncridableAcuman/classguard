import type { AlertKind } from '../api/endpoints';
import { L, t } from '../i18n';

/** Group and sentence of each alert kind (map section 12); both are translated where they are shown. */
export const ALERT_KINDS: { kind: AlertKind; group: string; text: string }[] = [
  { kind: 'offline_long', group: L('Offline'), text: L('Offline for more than 24 hours') },
  { kind: 'metrics_missing', group: L('Agent'), text: L('Online but sends no metrics') },
  { kind: 'agent_restarts', group: L('Agent'), text: L('Agent started three times or more in 24 hours') },
  { kind: 'rules_failing', group: L('Rules'), text: L('Website rules cannot be applied') },
  { kind: 'disk_low', group: L('Storage'), text: L('System disk almost full') },
  { kind: 'cpu_high', group: L('Performance'), text: L('Processor above 90 % for 15 minutes') },
  { kind: 'memory_high', group: L('Performance'), text: L('Memory above 90 % for 15 minutes') },
  { kind: 'suspected_copy', group: L('Security'), text: L('Looks like a copy of another computer') },
  // Map 10.9 (D-271).
  { kind: 'disk_health', group: L('Storage'), text: L('A disk reports a problem (SMART)') },
  { kind: 'battery_worn', group: L('Hardware'), text: L('Battery below half of its design capacity') },
];

export function alertText(kind: AlertKind): string {
  const text = ALERT_KINDS.find((k) => k.kind === kind)?.text;
  return text ? t(text) : kind;
}
