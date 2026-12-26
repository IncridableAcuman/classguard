import { useState, type FormEvent } from 'react';
import { api } from '../api/endpoints';
import { describeError, download } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { AuditChainCard } from '../components/AuditChain';
import { Link } from 'react-router';
import type { AuditEvent } from '../api/types';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { Pager } from '../components/Pager';
import { dateTime } from '../format';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

/** Actions people look for most; any other action can still be typed. */
const ACTIONS: [string, string][] = [
  ['signin.succeeded', 'Signed in'],
  ['signin.failed', 'Sign-in failed'],
  ['signout.completed', 'Signed out'],
  ['user.invited', 'User invited'],
  ['user.changed', 'User changed'],
  ['user.disabled', 'User disabled'],
  ['device.enrolled', 'Computer enrolled'],
  ['device.activated', 'Computer activated'],
  ['device.revoked', 'Computer revoked'],
  ['room.changed', 'Room changed'],
  ['branch.created', 'Branch created'],
  ['building.created', 'Building created'],
  ['department.changed', 'Department changed'],
  ['siterules.version_published', 'Website rules published'],
  ['policy.version_published', 'Policy published'],
  ['organization.suspended', 'Organization suspended'],
  ['organization.reactivated', 'Organization reactivated'],
  ['access.refused', 'Access refused'],
  ['access.unusual_sign_in', 'Unusual sign-in'],
  ['device.suspected_copy', 'Suspected copy'],
  ['audit.exported', 'Audit log exported'],
  ['audit.records_removed', 'Records older than one year removed'],
];

interface Filter { from?: string; to?: string; action?: string }

/**
 * The audit log of the organization (map item 3.13, FR-AUD-003): who did what and when, newest first, with filters by
 * time and action. Needs audit.read. Records cannot be changed or deleted here or anywhere in the console.
 */
export function AuditPage() {
  const [filter, setFilter] = useState<Filter>({});
  const [cursors, setCursors] = useState<(string | undefined)[]>([undefined]);
  const cursor = cursors[cursors.length - 1];
  const events = useLoad((signal) => api.auditEvents({ ...filter, cursor }, signal), [filter, cursor]);
  const items = events.data?.items ?? [];
  const { can } = useAuth();
  const [exporting, setExporting] = useState(false);
  const [exportProblem, setExportProblem] = useState<string | null>(null);

  async function exportCsv() {
    setExporting(true);
    setExportProblem(null);
    try {
      await download('/api/v1/audit-export', { ...filter });
    } catch (failure) {
      setExportProblem(describeError(failure));
    } finally {
      setExporting(false);
    }
  }

  return (
    <section aria-labelledby="audit-page-title">
      <PageHeader>
        <div>
          <h1 id="audit-page-title">Audit log</h1>
          <p className="text-muted-foreground">
            Every change and sign-in in the organization, newest first. Records cannot be changed or deleted; after one year they are removed automatically.
          </p>
        </div>
        <div className="flex gap-2">
          <Button variant="outline" asChild><Link to="/security">Security events</Link></Button>
          {can('data.export') && (
            <Button variant="outline" onClick={exportCsv} disabled={exporting}>
              {exporting ? 'Exporting…' : 'Export CSV'}
            </Button>
          )}
        </div>
      </PageHeader>
      {exportProblem && <p role="alert" className="mb-4 text-sm text-destructive">{exportProblem}</p>}
      {can('organization.manage') && <AuditChainCard />}
      <FilterForm onApply={(f) => { setFilter(f); setCursors([undefined]); }} />
      {events.loading && !events.data ? (
        <Loading label="Loading audit records" />
      ) : events.error ? (
        <ErrorState message={describeError(events.error)} onRetry={events.reload} />
      ) : items.length === 0 ? (
        <EmptyState title="No audit records">
          {filter.from || filter.to || filter.action ? 'Nothing matches the filter.' : null}
        </EmptyState>
      ) : (
        <Card>
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead scope="col">Time</TableHead>
                <TableHead scope="col">Action</TableHead>
                <TableHead scope="col">Who</TableHead>
                <TableHead scope="col">What</TableHead>
                <TableHead scope="col">Result</TableHead>
                <TableHead scope="col">Address</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {items.map((e) => <Row key={e.id} event={e} />)}
            </TableBody>
          </Table>
          <Pager
            page={cursors.length}
            hasPrevious={cursors.length > 1}
            hasNext={!!events.data?.nextCursor}
            onPrevious={() => setCursors((c) => c.slice(0, -1))}
            onNext={() => setCursors((c) => [...c, events.data?.nextCursor ?? undefined])}
          />
        </Card>
      )}
    </section>
  );
}

function Row({ event: e }: { event: AuditEvent }) {
  const label = ACTIONS.find(([code]) => code === e.action)?.[1];
  return (
    <TableRow>
      <TableCell className="whitespace-nowrap">{dateTime(e.time)}</TableCell>
      <TableCell>
        {label ?? <span className="font-mono text-xs break-all">{e.action}</span>}
        {label && <div className="font-mono text-xs text-muted-foreground">{e.action}</div>}
      </TableCell>
      <TableCell>{e.actor.name ?? e.actor.kind ?? '—'}</TableCell>
      <TableCell>
        {e.target.name ?? '—'}
        {e.target.kind && <div className="text-xs text-muted-foreground">{e.target.kind}</div>}
      </TableCell>
      <TableCell>
        <Badge variant={e.result === 'success' ? 'success' : 'danger'}>{e.result}</Badge>
      </TableCell>
      <TableCell className="font-mono text-xs">{e.address ?? '—'}</TableCell>
    </TableRow>
  );
}

function FilterForm({ onApply }: { onApply: (filter: Filter) => void }) {
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [action, setAction] = useState('');
  const [problem, setProblem] = useState<string | null>(null);

  function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (from && to && from > to) {
      setProblem('The start date is after the end date.');
      return;
    }
    if (action && !/^[a-z0-9_.]{1,100}$/.test(action)) {
      setProblem('An action looks like device.revoked: small letters, digits, dots and underscores.');
      return;
    }
    setProblem(null);
    // Dates are whole days of the browser's time zone: from the start of "from" to the end of "to".
    onApply({
      from: from ? new Date(`${from}T00:00:00`).toISOString() : undefined,
      to: to ? new Date(`${to}T23:59:59.999`).toISOString() : undefined,
      action: action || undefined,
    });
  }

  return (
    <Card as="form" className="mb-5 grid gap-x-4 sm:grid-cols-4 sm:items-end" onSubmit={onSubmit} noValidate
      aria-label="Filter audit records">
      <Field>
        <span>From</span>
        <Input type="date" value={from} onChange={(e) => setFrom(e.target.value)} />
      </Field>
      <Field>
        <span>To</span>
        <Input type="date" value={to} onChange={(e) => setTo(e.target.value)} />
      </Field>
      <Field>
        <span>Action</span>
        <Input list="audit-actions" value={action} placeholder="All actions" onChange={(e) => setAction(e.target.value.trim())} />
      </Field>
      <datalist id="audit-actions">
        {ACTIONS.map(([code, label]) => <option key={code} value={code}>{label}</option>)}
      </datalist>
      <div className="mb-4 flex gap-2">
        <Button type="submit">Apply</Button>
        <Button variant="outline" onClick={() => { setFrom(''); setTo(''); setAction(''); setProblem(null); onApply({}); }}>
          Clear
        </Button>
      </div>
      {problem && <p role="alert" className="text-sm text-destructive sm:col-span-4">{problem}</p>}
    </Card>
  );
}
