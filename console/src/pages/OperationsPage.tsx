import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { describeError } from '../api/client';
import { operationsApi, type JobState, type OperationsJob, type RequestLimitStatus } from '../api/operations';
import { useAuth } from '../auth/AuthContext';
import { ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { useLoad } from '../components/useLoad';
import { dateTime } from '../format';
import { Alert, FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { PageActions, PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { Textarea } from '../components/ui/textarea';

/** What each background job does, for the operator. */
export const JOBS: Record<string, string> = {
  alert_check: 'Alerts: opens and closes device alerts and sends alert e-mails (every minute)',
  audit_anchor: 'Audit chain values saved outside the database (hourly)',
  audit_check: 'Audit chains checked again (daily)',
  report_schedule: 'Scheduled reports (every 15 minutes)',
  dashboard_snapshot: 'Dashboard history of each organization (hourly)',
};

const STATE: Record<JobState, { label: string; variant: 'success' | 'info' | 'warning' | 'danger' | 'neutral' }> = {
  ok: { label: 'OK', variant: 'success' },
  running: { label: 'Running', variant: 'info' },
  late: { label: 'Late', variant: 'warning' },
  failed: { label: 'Last run failed', variant: 'danger' },
  paused: { label: 'Paused', variant: 'neutral' },
};

const LOG_ARCHIVE: Record<string, { label: string; variant: 'success' | 'warning' | 'danger' | 'neutral' }> = {
  ok: { label: 'Up to date', variant: 'success' },
  behind: { label: 'More than 5 minutes behind', variant: 'danger' },
  failed: { label: 'Failed', variant: 'danger' },
  off: { label: 'Not configured', variant: 'warning' },
};

/**
 * The operations view of the Platform Operator (FR-ADM-004, map 18.3 to 18.7, 18.10): whether the service works,
 * every background job with run, pause and resume, the backup and the log archive, the request limits with their
 * refusals, maintenance mode, and totals per organization (numbers only). A part that cannot be read is shown as failed.
 */
export function OperationsPage() {
  const load = useLoad((signal) => operationsApi.view(signal), []);
  const { can } = useAuth();
  const manage = can('org.manage');
  const v = load.data;

  return (
    <section aria-labelledby="operations-title">
      <PageHeader>
        <div>
          <h1 id="operations-title">Operations</h1>
          <p className="text-muted-foreground">Whether ClassGuard works: database, background jobs, backup and use.</p>
        </div>
        <PageActions>
          <Button variant="outline" onClick={load.reload} disabled={load.loading}>Refresh</Button>
        </PageActions>
      </PageHeader>
      {load.loading && !v ? (
        <Loading label="Loading the operations view" />
      ) : load.error ? (
        <ErrorState message={describeError(load.error)} onRetry={load.reload} />
      ) : v ? (
        <>
          {v.warnings.length > 0 && (
            <Alert variant="warning" className="mb-5" data-testid="operations-warnings">
              {v.warnings.length === 1 ? '1 thing needs attention' : `${v.warnings.length} things need attention`}:{' '}
              {v.warnings.map(warningText).join('; ')}.
            </Alert>
          )}
          <div className="mb-5 grid gap-3 sm:grid-cols-2 lg:grid-cols-4" data-testid="operations-parts">
            <Part title="Service" ok text="Running" />
            <Part title="Database" ok={v.database === 'ok'} text={v.database === 'ok'
              ? `OK, structure version ${v.structureVersion}` : 'Failed'} />
            <Part title="Backup" ok={!!v.backup.configured && (v.backup.warnings ?? []).length === 0}
              text={!v.backup.configured ? 'Not configured' : (v.backup.warnings ?? []).length === 0 ? 'OK'
                : `${(v.backup.warnings ?? []).length} warning(s)`} link="/backup" />
            <Part title="Log archive" ok={v.logArchive === 'ok'} text={LOG_ARCHIVE[v.logArchive]?.label ?? v.logArchive} />
          </div>
          <Card className="mb-5">
            <h2>Background jobs</h2>
            <Table data-testid="jobs">
              <TableHeader>
                <TableRow>
                  <TableHead scope="col">Job</TableHead>
                  <TableHead scope="col">State</TableHead>
                  <TableHead scope="col">Last run</TableHead>
                  <TableHead scope="col">Next run</TableHead>
                  {manage && <TableHead scope="col"><span className="sr-only">Actions</span></TableHead>}
                </TableRow>
              </TableHeader>
              <TableBody>
                {v.jobs.map((j) => <JobRow key={j.name} job={j} manage={manage} onChanged={load.reload} />)}
              </TableBody>
            </Table>
            <p className="text-xs text-muted-foreground">
              “Run now” starts the job at its next check, within a few minutes. A paused job does not run on any server
              until it is resumed.
            </p>
          </Card>
          <RequestLimitsCard limits={v.requestLimits ?? []} />
          <MaintenanceCard maintenance={v.maintenance} manage={manage} onChanged={load.reload} />
          <Card>
            <h2>Organizations</h2>
            <Table data-testid="organization-totals">
              <TableHeader>
                <TableRow>
                  <TableHead scope="col">Organization</TableHead>
                  <TableHead scope="col">State</TableHead>
                  <TableHead scope="col" className="text-right">Computers</TableHead>
                  <TableHead scope="col" className="text-right">Active users</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {v.organizations.map((o) => (
                  <TableRow key={o.id}>
                    <TableCell>{o.name}</TableCell>
                    <TableCell><Badge variant={o.state === 'active' ? 'success' : 'warning'}>{o.state}</Badge></TableCell>
                    <TableCell className="text-right">{o.devices}</TableCell>
                    <TableCell className="text-right">{o.users}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
            {!v.organizationsComplete && <p className="text-sm text-muted-foreground">Only the first 1000 are counted.</p>}
            <p className="text-xs text-muted-foreground">Read at {dateTime(v.serverTime)}.</p>
          </Card>
        </>
      ) : null}
    </section>
  );
}

function Part({ title, ok, text, link }: { title: string; ok: boolean; text: string; link?: string }) {
  return (
    <Card className={ok ? undefined : 'border-destructive'}>
      <div className="text-sm text-muted-foreground">{title}</div>
      <div className="flex items-center gap-2 font-semibold" aria-label={`${title}: ${text}`}>
        <Badge variant={ok ? 'success' : 'danger'}>{ok ? 'OK' : 'Check'}</Badge> {text}
      </div>
      {link && <Link to={link} className="text-sm">Details</Link>}
    </Card>
  );
}

function JobRow({ job, manage, onChanged }: { job: OperationsJob; manage: boolean; onChanged: () => void }) {
  const toast = useToast();
  const [busy, setBusy] = useState(false);
  const state = STATE[job.state];

  async function act(action: 'run' | 'pause' | 'resume') {
    setBusy(true);
    try {
      await operationsApi.job(job.name, action);
      toast('success', { run: `${job.name} starts at its next check.`, pause: `${job.name} paused.`,
        resume: `${job.name} resumed.` }[action]);
    } catch (failure) {
      toast('error', describeError(failure));
    } finally {
      setBusy(false);
      onChanged();
    }
  }

  return (
    <TableRow>
      <TableCell>
        <div className="font-mono text-sm">{job.name}</div>
        {JOBS[job.name] && <div className="text-xs text-muted-foreground">{JOBS[job.name]}</div>}
      </TableCell>
      <TableCell>
        <Badge variant={state.variant}>{state.label}</Badge>
        {job.pausedByName && (
          <div className="text-xs text-muted-foreground">by {job.pausedByName}, {dateTime(job.pausedAt)}</div>
        )}
      </TableCell>
      <TableCell className="whitespace-nowrap">{job.lastStartedAt ? dateTime(job.lastStartedAt) : 'Never'}</TableCell>
      <TableCell className="whitespace-nowrap">{job.nextStartAt ? dateTime(job.nextStartAt) : '—'}</TableCell>
      {manage && (
        <TableCell className="flex flex-wrap gap-2">
          {job.state === 'paused' ? (
            <Button size="sm" variant="outline" disabled={busy} onClick={() => act('resume')}
              aria-label={`Resume ${job.name}`}>Resume</Button>
          ) : (
            <>
              <Button size="sm" variant="outline" disabled={busy} onClick={() => act('run')}
                aria-label={`Run ${job.name} now`}>Run now</Button>
              <Button size="sm" variant="outline" disabled={busy} onClick={() => act('pause')}
                aria-label={`Pause ${job.name}`}>Pause</Button>
            </>
          )}
        </TableCell>
      )}
    </TableRow>
  );
}

/** What each request limit protects, for the operator. */
export const LIMITS: Record<RequestLimitStatus['name'], string> = {
  console: 'Console and API token requests',
  agent: 'Requests of the agent on each computer',
  enrollment: 'Failed attempts to add a computer',
  inquiry: 'Contact form of the website',
};

function allowance(l: RequestLimitStatus): string {
  const window = l.windowSeconds % 3600 === 0 ? (l.windowSeconds === 3600 ? 'hour' : `${l.windowSeconds / 3600} hours`)
    : l.windowSeconds === 60 ? 'minute' : `${l.windowSeconds / 60} minutes`;
  return `${l.max} per ${l.per} per ${window}`;
}

/** Map 18.7 (D-233): every limit, what it allows and how often it refused a request. */
function RequestLimitsCard({ limits }: { limits: RequestLimitStatus[] }) {
  if (limits.length === 0) return null;
  return (
    <Card className="mb-5">
      <h2>Request limits</h2>
      <p className="text-muted-foreground">
        A caller above its limit gets “too many requests” and a waiting time; nobody else is affected. Counted since this
        server started.
      </p>
      <Table data-testid="request-limits">
        <TableHeader>
          <TableRow>
            <TableHead scope="col">Limit</TableHead>
            <TableHead scope="col">Allows</TableHead>
            <TableHead scope="col" className="text-right">Refused this hour</TableHead>
            <TableHead scope="col" className="text-right">Refused in 24 hours</TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {limits.map((l) => (
            <TableRow key={l.name}>
              <TableCell>{LIMITS[l.name] ?? l.name}</TableCell>
              <TableCell>{allowance(l)}</TableCell>
              <TableCell className="text-right">
                {l.refusedThisHour > 0 ? <Badge variant="warning">{l.refusedThisHour}</Badge> : 0}
              </TableCell>
              <TableCell className="text-right">{l.refusedLastDay}</TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </Card>
  );
}

function MaintenanceCard({ maintenance, manage, onChanged }: {
  maintenance: { message: string; since: string } | null; manage: boolean; onChanged: () => void;
}) {
  const toast = useToast();
  const [message, setMessage] = useState(maintenance?.message ?? '');
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function set(active: boolean, event?: FormEvent) {
    event?.preventDefault();
    if (active && !message.trim()) {
      setProblem('Write the message the organization users will see.');
      return;
    }
    setBusy(true);
    setProblem(null);
    try {
      await operationsApi.maintenance(active, active ? message.trim() : null);
      toast('success', active ? 'Maintenance mode is on.' : 'Maintenance mode is off.');
      onChanged();
    } catch (failure) {
      setProblem(describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card className="mb-5">
      <h2>Maintenance mode</h2>
      <p className="text-muted-foreground">
        While it is on, organization users can sign in and look at everything, but every change is refused and they see
        your message. Computers keep working, and so do you.
      </p>
      {maintenance ? (
        <Alert variant="warning" className="mb-3" role="status">
          On since {dateTime(maintenance.since)}: {maintenance.message}
        </Alert>
      ) : (
        <p className="mb-3"><Badge variant="success">Off</Badge></p>
      )}
      {manage && (
        <form onSubmit={(e) => set(true, e)} aria-label="Maintenance mode" noValidate>
          <Field>
            <span>Message for organization users</span>
            <Textarea value={message} maxLength={500} rows={2} onChange={(e) => setMessage(e.target.value)} />
          </Field>
          {problem && <FormError>{problem}</FormError>}
          <div className="flex flex-wrap gap-2">
            <Button type="submit" disabled={busy}>{maintenance ? 'Change message' : 'Turn on'}</Button>
            {maintenance && (
              <Button type="button" variant="outline" disabled={busy} onClick={() => set(false)}>Turn off</Button>
            )}
          </div>
        </form>
      )}
    </Card>
  );
}

export function warningText(w: string): string {
  const [kind, name] = w.split(':');
  switch (kind) {
    case 'database_failed': return 'the database does not answer';
    case 'job_failed': return `job ${name} failed`;
    case 'job_late': return `job ${name} is late`;
    case 'job_paused': return `job ${name} is paused`;
    case 'jobs_unreadable': return 'the jobs cannot be read';
    case 'log_archive_behind': return 'the log archive is more than 5 minutes behind';
    case 'log_archive_failed': return 'the log archive failed';
    case 'log_archive_off': return 'the backup is not configured';
    case 'backup_warnings': return 'the backup has warnings';
    case 'organizations_unreadable': return 'the organizations cannot be counted';
    case 'maintenance_on': return 'maintenance mode is on';
    default: return w;
  }
}
