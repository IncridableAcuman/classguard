import { api } from '../api/endpoints';
import { describeError } from '../api/client';
import { useLoad } from '../components/useLoad';
import { dateTime } from '../format';
import { EmptyState, ErrorState, Loading } from '../components/States';

/**
 * Who changed the device: the audit records with this device as target (FR-AUD-003, GET /api/v1/audit-events),
 * shown only with audit.read. The device history itself has no actor (SRS §6.3: time, type, summary).
 */
export function DeviceAudit({ deviceId, version }: { deviceId: string; version: number }) {
  const audit = useLoad((signal) => api.auditForTarget(deviceId, signal), [deviceId, version]);
  return (
    <section className="card section" aria-labelledby="audit-title">
      <h2 id="audit-title">Audit trail</h2>
      {audit.loading && !audit.data ? (
        <Loading label="Loading audit records" />
      ) : audit.error ? (
        <ErrorState message={describeError(audit.error)} onRetry={audit.reload} />
      ) : !audit.data || audit.data.items.length === 0 ? (
        <EmptyState title="No audit records for this device" />
      ) : (
        <div className="table-wrap">
          <table className="table">
            <thead>
              <tr>
                <th scope="col">Time</th>
                <th scope="col">Action</th>
                <th scope="col">Actor</th>
                <th scope="col">Result</th>
              </tr>
            </thead>
            <tbody>
              {audit.data.items.map((e) => (
                <tr key={e.id}>
                  <td>{dateTime(e.time)}</td>
                  <td className="mono">{e.action}</td>
                  <td>{e.actor.name ?? e.actor.kind ?? '—'}</td>
                  <td>{e.result}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
