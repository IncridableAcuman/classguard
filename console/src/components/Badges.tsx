import type { Connection, DeviceState } from '../api/types';
import { connectionLabel, stateLabel } from '../format';

export function StateBadge({ state }: { state: DeviceState }) {
  return <span className={`badge badge-state-${state}`}>{stateLabel(state)}</span>;
}

/** The connection exactly as the server computed it from its own time of the last heartbeat. */
export function ConnectionBadge({ connection, stale }: { connection: Connection; stale: boolean }) {
  return (
    <span className="badge-group">
      <span className={`badge badge-conn-${connection}`}>
        <span className="dot" aria-hidden="true" />
        {connectionLabel(connection)}
      </span>
      {stale && (
        <span className="badge badge-stale" title="No contact for more than 30 days">
          Stale
        </span>
      )}
    </span>
  );
}
