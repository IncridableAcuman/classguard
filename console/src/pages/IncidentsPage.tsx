import { useState, type FormEvent } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { describeError } from '../api/client';
import { incidentsApi, type IncidentSeverity, type IncidentState } from '../api/incidents';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { dateTime } from '../format';
import { FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { NativeSelect } from '../components/ui/native-select';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { Textarea } from '../components/ui/textarea';
import { SECURITY_LABELS } from './SecurityPage';

export const INCIDENT_STATES: { value: IncidentState; label: string }[] = [
  { value: 'open', label: 'Open' },
  { value: 'investigating', label: 'Investigating' },
  { value: 'closed', label: 'Closed' },
];
export const SEVERITIES: { value: IncidentSeverity; label: string }[] = [
  { value: 'low', label: 'Low' },
  { value: 'medium', label: 'Medium' },
  { value: 'high', label: 'High' },
];

export function StateBadge({ state }: { state: IncidentState }) {
  return (
    <Badge variant={state === 'open' ? 'warning' : state === 'investigating' ? 'info' : 'success'}>
      {INCIDENT_STATES.find((s) => s.value === state)?.label ?? state}
    </Badge>
  );
}

export function SeverityBadge({ severity }: { severity: IncidentSeverity }) {
  return (
    <Badge variant={severity === 'high' ? 'danger' : severity === 'medium' ? 'warning' : 'neutral'}>
      {SEVERITIES.find((s) => s.value === severity)?.label ?? severity}
    </Badge>
  );
}

export function eventLabel(action: string | null): string {
  return action ? SECURITY_LABELS[action]?.label ?? action : '';
}

type Filter = IncidentState | 'unresolved' | '';

/**
 * Security incidents of the organization (device map 13.15): unresolved ones first by default, an incident is opened
 * here or from a security event (?event=&title=), and handled on its own page. Needs audit.read.
 */
export function IncidentsPage() {
  const [params] = useSearchParams();
  const fromEvent = params.get('event');
  const [filter, setFilter] = useState<Filter>('unresolved');
  const [opening, setOpening] = useState(!!fromEvent);
  const list = useLoad((signal) => incidentsApi.list(filter || undefined, signal), [filter]);
  const items = list.data?.items ?? [];

  return (
    <section aria-labelledby="incidents-title">
      <PageHeader>
        <div>
          <h1 id="incidents-title">Security incidents</h1>
          <p className="text-muted-foreground">
            Suspicious events that someone looks into, with their state and notes.
            {list.data ? ` ${list.data.unresolved} unresolved.` : ''}
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <label className="flex items-center gap-2 text-sm">
            <span>Show</span>
            <NativeSelect aria-label="Show incidents" value={filter} onChange={(e) => setFilter(e.target.value as Filter)}>
              <option value="unresolved">Unresolved</option>
              <option value="">All</option>
              {INCIDENT_STATES.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
            </NativeSelect>
          </label>
          {!opening && <Button onClick={() => setOpening(true)}>Open incident</Button>}
        </div>
      </PageHeader>
      {opening && (
        <OpenIncidentForm
          sourceEventId={fromEvent}
          initialTitle={params.get('title') ?? ''}
          onCancel={() => setOpening(false)}
        />
      )}
      {list.loading && !list.data ? (
        <Loading label="Loading incidents" />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : items.length === 0 ? (
        <EmptyState title="No incidents">
          {filter === 'unresolved' ? 'Nothing is waiting to be handled.' : 'No incident matches.'}
        </EmptyState>
      ) : (
        <Card>
          <Table data-testid="incidents">
            <TableHeader>
              <TableRow>
                <TableHead scope="col">Opened</TableHead>
                <TableHead scope="col">Incident</TableHead>
                <TableHead scope="col">Severity</TableHead>
                <TableHead scope="col">State</TableHead>
                <TableHead scope="col">Last change</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {items.map((i) => (
                <TableRow key={i.id}>
                  <TableCell className="whitespace-nowrap">{dateTime(i.openedAt)}</TableCell>
                  <TableCell>
                    <Link to={`/incidents/${i.id}`}>{i.title}</Link>
                    {i.sourceAction && (
                      <div className="text-xs text-muted-foreground">From: {eventLabel(i.sourceAction)}</div>
                    )}
                  </TableCell>
                  <TableCell><SeverityBadge severity={i.severity} /></TableCell>
                  <TableCell><StateBadge state={i.state} /></TableCell>
                  <TableCell className="text-sm text-muted-foreground">
                    {dateTime(i.changedAt)} by {i.changedByName}
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </Card>
      )}
    </section>
  );
}

function OpenIncidentForm({ sourceEventId, initialTitle, onCancel }: {
  sourceEventId: string | null;
  initialTitle: string;
  onCancel: () => void;
}) {
  const navigate = useNavigate();
  const [title, setTitle] = useState(initialTitle);
  const [severity, setSeverity] = useState<IncidentSeverity>('medium');
  const [description, setDescription] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (!title.trim()) {
      setError('Give the incident a title.');
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const opened = await incidentsApi.open({ title: title.trim(), description: description.trim() || null, severity,
        sourceEventId });
      navigate(`/incidents/${opened.id}`);
    } catch (failure) {
      setError(describeError(failure));
      setBusy(false);
    }
  }

  return (
    <Card className="mb-5">
      <form onSubmit={submit} aria-label="Open incident">
        <h2>Open incident</h2>
        {sourceEventId && <p className="text-sm text-muted-foreground">Opened from a security event.</p>}
        <Field>
          <span>Title</span>
          <Input value={title} maxLength={200} onChange={(e) => setTitle(e.target.value)} />
        </Field>
        <Field>
          <span>Severity</span>
          <NativeSelect value={severity} onChange={(e) => setSeverity(e.target.value as IncidentSeverity)}>
            {SEVERITIES.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
          </NativeSelect>
        </Field>
        <Field>
          <span>Description</span>
          <Textarea value={description} maxLength={4000} onChange={(e) => setDescription(e.target.value)} />
        </Field>
        {error && <FormError>{error}</FormError>}
        <div className="flex gap-2">
          <Button type="submit" disabled={busy}>Open</Button>
          <Button type="button" variant="outline" onClick={onCancel}>Cancel</Button>
        </div>
      </form>
    </Card>
  );
}
