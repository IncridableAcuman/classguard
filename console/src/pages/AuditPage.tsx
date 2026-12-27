import { useState, type FormEvent } from 'react';
import { api } from '../api/endpoints';
import { describeError, download } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { AuditChainCard } from '../components/AuditChain';
import { Link, useSearchParams } from 'react-router';
import type { AuditEvent, AuditParty } from '../api/types';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { Pager } from '../components/Pager';
import { dateTime } from '../format';
import { L, t } from '../i18n';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

/** Actions people look for most; any other action can still be typed. */
const ACTIONS: [string, string][] = [
  ['signin.succeeded', L('Signed in')],
  ['signin.failed', L('Sign-in failed')],
  ['signout.completed', L('Signed out')],
  ['user.invited', L('User invited')],
  ['user.changed', L('User changed')],
  ['user.disabled', L('User disabled')],
  ['device.enrolled', L('Computer enrolled')],
  ['device.activated', L('Computer activated')],
  ['device.revoked', L('Computer revoked')],
  ['room.changed', L('Room changed')],
  ['branch.created', L('Branch created')],
  ['building.created', L('Building created')],
  ['department.changed', L('Department changed')],
  ['siterules.version_published', L('Website rules published')],
  ['policy.version_published', L('Policy published')],
  ['organization.suspended', L('Organization suspended')],
  ['organization.reactivated', L('Organization reactivated')],
  ['access.refused', L('Access refused')],
  ['access.unusual_sign_in', L('Unusual sign-in')],
  ['user.email_verified', L('E-mail address confirmed')],
  ['device.suspected_copy', L('Suspected copy')],
  ['audit.exported', L('Audit log exported')],
  ['audit.records_removed', L('Records older than one year removed')],
];

interface Filter { from?: string; to?: string; action?: string }

/** The record parties the list is narrowed to (FR-AUD-003): ids for the server, names only for showing. */
interface Party { id: string; name: string }

/**
 * The audit log of the organization (map item 3.13, FR-AUD-003): who did what and when, newest first, with filters by
 * time and action, and by who acted or what was acted on ("Only this" on a row; kept in the address as ?actor= and
 * ?target=, so a filtered view can be shared or bookmarked). Needs audit.read. Records cannot be changed or deleted here or anywhere in the console.
 */
export function AuditPage() {
  const [filter, setFilter] = useState<Filter>({});
  const [params, setParams] = useSearchParams();
  const actor = partyOf(params, 'actor');
  const target = partyOf(params, 'target');
  const [cursors, setCursors] = useState<(string | undefined)[]>([undefined]);
  const cursor = cursors[cursors.length - 1];
  const events = useLoad(
    (signal) => api.auditEvents({ ...filter, actor: actor?.id, target: target?.id, cursor }, signal),
    [filter, actor?.id, target?.id, cursor],
  );
  const narrow = (side: 'actor' | 'target', party: Party | null) => {
    setParams((p) => {
      const next = new URLSearchParams(p);
      if (party) {
        next.set(side, party.id);
        next.set(`${side}Name`, party.name);
      } else {
        next.delete(side);
        next.delete(`${side}Name`);
      }
      return next;
    }, { replace: true });
    setCursors([undefined]);
  };
  const items = events.data?.items ?? [];
  const { can } = useAuth();
  const [exporting, setExporting] = useState(false);
  const [exportProblem, setExportProblem] = useState<string | null>(null);

  async function exportCsv() {
    setExporting(true);
    setExportProblem(null);
    try {
      await download('/api/v1/audit-export', { ...filter, actor: actor?.id, target: target?.id });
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
          <h1 id="audit-page-title">{t('Audit log')}</h1>
          <p className="text-muted-foreground">
            {t('Every change and sign-in in the organization, newest first. Records cannot be changed or deleted; after one year they are removed automatically.')}
          </p>
        </div>
        <div className="flex gap-2">
          <Button variant="outline" asChild><Link to="/security">{t('Security events')}</Link></Button>
          {can('data.export') && (
            <Button variant="outline" onClick={exportCsv} disabled={exporting}>
              {exporting ? t('Exporting…') : t('Export CSV')}
            </Button>
          )}
        </div>
      </PageHeader>
      {exportProblem && <p role="alert" className="mb-4 text-sm text-destructive">{exportProblem}</p>}
      {can('organization.manage') && <AuditChainCard />}
      <FilterForm onApply={(f) => { setFilter(f); setCursors([undefined]); }} />
      {(actor || target) && (
        <ul className="mb-4 flex list-none flex-wrap gap-2 p-0" aria-label={t('Narrowed to')}>
          {actor && (
            <li>
              <Badge variant="info">
                {t('Who: {name}', { name: actor.name })}
                <button type="button" className="ml-1 cursor-pointer" onClick={() => narrow('actor', null)}
                  aria-label={t('Show records of everyone')}>×</button>
              </Badge>
            </li>
          )}
          {target && (
            <li>
              <Badge variant="info">
                {t('What: {name}', { name: target.name })}
                <button type="button" className="ml-1 cursor-pointer" onClick={() => narrow('target', null)}
                  aria-label={t('Show records of every target')}>×</button>
              </Badge>
            </li>
          )}
        </ul>
      )}
      {events.loading && !events.data ? (
        <Loading label={t('Loading audit records')} />
      ) : events.error ? (
        <ErrorState message={describeError(events.error)} onRetry={events.reload} />
      ) : items.length === 0 ? (
        <EmptyState title={t('No audit records')}>
          {filter.from || filter.to || filter.action || actor || target ? t('Nothing matches the filter.') : null}
        </EmptyState>
      ) : (
        <Card>
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead scope="col">{t('Time')}</TableHead>
                <TableHead scope="col">{t('Action')}</TableHead>
                <TableHead scope="col">{t('Who')}</TableHead>
                <TableHead scope="col">{t('What')}</TableHead>
                <TableHead scope="col">{t('Result')}</TableHead>
                <TableHead scope="col">{t('Address')}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {items.map((e) => (
                <Row key={e.id} event={e}
                  onActor={actor ? undefined : (p) => narrow('actor', p)}
                  onTarget={target ? undefined : (p) => narrow('target', p)} />
              ))}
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

function partyOf(params: URLSearchParams, side: 'actor' | 'target'): Party | null {
  const id = params.get(side);
  if (!id || !/^[0-9a-f-]{36}$/i.test(id)) return null;
  return { id, name: params.get(`${side}Name`) || id.slice(0, 8) };
}

function partyName(p: AuditParty): string {
  return p.name ?? p.kind ?? '—';
}

/** "Only this" beside a party with an id, to narrow the list to it. */
function Only({ party, label, onPick }: { party: AuditParty; label: string; onPick?: (p: Party) => void }) {
  if (!onPick || !party.id) return null;
  return (
    <button type="button" className="ml-1 cursor-pointer text-xs text-primary underline-offset-2 hover:underline print:hidden"
      aria-label={label} onClick={() => onPick({ id: party.id!, name: partyName(party) })}>
      {t('Only this')}
    </button>
  );
}

function Row({ event: e, onActor, onTarget }: {
  event: AuditEvent;
  onActor?: (p: Party) => void;
  onTarget?: (p: Party) => void;
}) {
  const label = ACTIONS.find(([code]) => code === e.action)?.[1];
  return (
    <TableRow>
      <TableCell className="whitespace-nowrap">{dateTime(e.time)}</TableCell>
      <TableCell>
        {label ? t(label) : <span className="font-mono text-xs break-all">{e.action}</span>}
        {label && <div className="font-mono text-xs text-muted-foreground">{e.action}</div>}
      </TableCell>
      <TableCell>
        <span>{partyName(e.actor)}</span>
        <Only party={e.actor} onPick={onActor} label={t('Only records by {name}', { name: partyName(e.actor) })} />
      </TableCell>
      <TableCell>
        <span>{e.target.name ?? '—'}</span>
        <Only party={e.target} onPick={onTarget} label={t('Only records about {name}', { name: e.target.name ?? e.target.kind ?? '—' })} />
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
      setProblem(t('The start date is after the end date.'));
      return;
    }
    if (action && !/^[a-z0-9_.]{1,100}$/.test(action)) {
      setProblem(t('An action looks like device.revoked: small letters, digits, dots and underscores.'));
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
      aria-label={t('Filter audit records')}>
      <Field>
        <span>{t('From')}</span>
        <Input type="date" value={from} onChange={(e) => setFrom(e.target.value)} />
      </Field>
      <Field>
        <span>{t('To')}</span>
        <Input type="date" value={to} onChange={(e) => setTo(e.target.value)} />
      </Field>
      <Field>
        <span>{t('Action')}</span>
        <Input list="audit-actions" value={action} placeholder={t('All actions')} onChange={(e) => setAction(e.target.value.trim())} />
      </Field>
      <datalist id="audit-actions">
        {ACTIONS.map(([code, label]) => <option key={code} value={code}>{t(label)}</option>)}
      </datalist>
      <div className="mb-4 flex flex-wrap gap-2">
        <Button type="submit">{t('Apply')}</Button>
        <Button variant="outline" onClick={() => { setFrom(''); setTo(''); setAction(''); setProblem(null); onApply({}); }}>
          {t('Clear')}
        </Button>
      </div>
      {problem && <p role="alert" className="text-sm text-destructive sm:col-span-4">{problem}</p>}
    </Card>
  );
}
