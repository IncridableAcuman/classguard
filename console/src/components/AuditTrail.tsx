import { api } from '../api/endpoints';
import { describeError } from '../api/client';
import { useLoad } from './useLoad';
import { dateTime } from '../format';
import { EmptyState, ErrorState, Loading } from './States';

/**
 * Who changed something: the audit records with it as target (FR-AUD-003, GET /api/v1/audit-events), shown only with
 * audit.read. Device history and policy versions carry their own SRS fields; the actor of every change is here.
 */
export function AuditTrail({ targetId, version, subject }: { targetId: string; version: number; subject: string }) {
  const audit = useLoad((signal) => api.auditForTarget(targetId, signal), [targetId, version]);
  return (
    <section className="card section" aria-labelledby="audit-title">
      <h2 id="audit-title">Audit trail</h2>
      {audit.loading && !audit.data ? (
        <Loading label="Loading audit records" />
      ) : audit.error ? (
        <ErrorState message={describeError(audit.error)} onRetry={audit.reload} />
      ) : !audit.data || audit.data.items.length === 0 ? (
        <EmptyState title={`No audit records for this ${subject}`} />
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
