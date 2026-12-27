import type { Connection, DeviceState } from '../api/types';
import { connectionLabel, stateLabel } from '../format';
import { Badge, type BadgeProps } from './ui/badge';
import { t } from '../i18n';

type Variant = NonNullable<BadgeProps['variant']>;

const STATE_TONE: Record<DeviceState, Variant> = {
  pending: 'info',
  active: 'success',
  revoked: 'danger',
  retired: 'neutral',
};

const CONNECTION_TONE: Record<string, Variant> = {
  online: 'success',
  offline: 'neutral',
  never_connected: 'outline',
  checking: 'warning',
};

export function StateBadge({ state }: { state: DeviceState }) {
  return <Badge variant={STATE_TONE[state] ?? 'neutral'}>{stateLabel(state)}</Badge>;
}

/** The connection exactly as the server computed it from its own time of the last heartbeat. */
export function ConnectionBadge({ connection, stale }: { connection: Connection; stale: boolean }) {
  const online = connection === 'online';
  return (
    <span className="inline-flex flex-wrap gap-1.5">
      <Badge variant={CONNECTION_TONE[connection] ?? 'neutral'}>
        <span className="relative inline-flex size-1.5" aria-hidden="true">
          {online && <span className="absolute inline-flex size-full animate-ping rounded-full bg-current opacity-60" />}
          <span className="relative inline-flex size-1.5 rounded-full bg-current" />
        </span>
        {connectionLabel(connection)}
      </Badge>
      {stale && (
        <Badge variant="warning" title={t('No contact for more than 30 days')}>
          {t('Stale')}
        </Badge>
      )}
    </span>
  );
}
