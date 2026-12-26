import { api } from '../api/endpoints';
import { describeError } from '../api/client';
import { useLoad } from './useLoad';
import { dateTime } from '../format';
import { EmptyState, ErrorState, Loading } from './States';
import { Card } from './ui/card';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from './ui/table';

/**
 * Who changed something: the audit records with it as target (FR-AUD-003, GET /api/v1/audit-events), shown only with
 * audit.read. Device history and policy versions carry their own SRS fields; the actor of every change is here.
 */
export function AuditTrail({ targetId, version, subject }: { targetId: string; version: number; subject: string }) {
  const audit = useLoad((signal) => api.auditForTarget(targetId, signal), [targetId, version]);
  return (
    <Card as="section" className="mt-5" aria-labelledby="audit-title">
      <h2 id="audit-title">Audit trail</h2>
      {audit.loading && !audit.data ? (
        <Loading label="Loading audit records" />
      ) : audit.error ? (
        <ErrorState message={describeError(audit.error)} onRetry={audit.reload} />
      ) : !audit.data || audit.data.items.length === 0 ? (
        <EmptyState title={`No audit records for this ${subject}`} />
      ) : (
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead scope="col">Time</TableHead>
              <TableHead scope="col">Action</TableHead>
              <TableHead scope="col">Actor</TableHead>
              <TableHead scope="col">Result</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {audit.data.items.map((e) => (
              <TableRow key={e.id}>
                <TableCell>{dateTime(e.time)}</TableCell>
                <TableCell className="font-mono text-xs break-all">{e.action}</TableCell>
                <TableCell>{e.actor.name ?? e.actor.kind ?? '—'}</TableCell>
                <TableCell>{e.result}</TableCell>
              </TableRow>
            ))}
          </TableBody>
      </Table>
      )}
    </Card>
  );
}
