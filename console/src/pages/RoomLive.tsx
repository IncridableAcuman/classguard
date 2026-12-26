import type { LiveDevice, RulesState } from '../api/types';
import { Badge, type BadgeProps } from '../components/ui/badge';

type Variant = NonNullable<BadgeProps['variant']>;

const RULES: Record<RulesState, { label: string; tone: Variant; hint: string }> = {
  current: { label: 'Applied', tone: 'success', hint: 'The computer applies the current website rules.' },
  outdated: { label: 'Older rules', tone: 'warning', hint: 'The computer still applies an older version; it gets the new one at its next heartbeat.' },
  waiting: { label: 'Not yet', tone: 'outline', hint: 'The computer has not reported applied website rules yet.' },
  unsigned: { label: 'Not delivered', tone: 'neutral', hint: 'This server has no rules signing key, so computers get no website rules.' },
};

/** The account signed in now (C-5a, D-174) as the room's live view reports it (C-6). */
export function SignedIn({ device }: { device: LiveDevice | undefined }) {
  if (!device) return <span className="text-muted-foreground">—</span>;
  if (!device.session) return <span className="text-muted-foreground">Nobody</span>;
  return (
    <span>
      {device.session.account}
      {device.session.administrator && <Badge variant="warning" className="ml-1.5">Administrator</Badge>}
    </span>
  );
}

/** Whether the computer applies the current website rules (C-6). */
export function LiveRulesBadge({ device }: { device: LiveDevice | undefined }) {
  if (!device) return <span className="text-muted-foreground">—</span>;
  const r = RULES[device.rules];
  return <Badge variant={r.tone} title={r.hint}>{r.label}</Badge>;
}
