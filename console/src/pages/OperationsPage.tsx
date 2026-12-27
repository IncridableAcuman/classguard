import { useState, type FormEvent } from 'react';
import { L, t, tc } from '../i18n';
import { Link } from 'react-router';
import { describeError } from '../api/client';
import {
  operationsApi, type JobState, type OperationsJob, type RequestLimitStatus, type TlsCertificateStatus,
} from '../api/operations';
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
import { RulesKeyCard } from '../components/RulesKeyCard';

/** What each background job does, for the operator. */
export const JOBS: Record<string, string> = {
  alert_check: L('Alerts: opens and closes device alerts and sends alert e-mails (every minute)'),
  audit_anchor: L('Audit chain values saved outside the database (hourly)'),
  audit_check: L('Audit chains checked again (daily)'),
  report_schedule: L('Scheduled reports (every 15 minutes)'),
  dashboard_snapshot: L('Dashboard history of each organization (hourly)'),
};

const STATE: Record<JobState, { label: string; variant: 'success' | 'info' | 'warning' | 'danger' | 'neutral' }> = {
  ok: { label: L('OK'), variant: 'success' },
  running: { label: L('Running'), variant: 'info' },
  late: { label: L('Late'), variant: 'warning' },
  failed: { label: L('Last run failed'), variant: 'danger' },
  paused: { label: L('Paused'), variant: 'neutral' },
};

const LOG_ARCHIVE: Record<string, { label: string; variant: 'success' | 'warning' | 'danger' | 'neutral' }> = {
  ok: { label: L('Up to date'), variant: 'success' },
  behind: { label: L('More than 5 minutes behind'), variant: 'danger' },
  failed: { label: L('Failed'), variant: 'danger' },
  off: { label: L('Not configured'), variant: 'warning' },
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
          <h1 id="operations-title">{t('Operations')}</h1>
          <p className="text-muted-foreground">{t('Whether ClassGuard works: database, background jobs, backup and use.')}</p>
        </div>
        <PageActions>
          <Button variant="outline" asChild><Link to="/operations/log">{t('Server log')}</Link></Button>
          <Button variant="outline" asChild><Link to="/operations/settings">{t('Server settings')}</Link></Button>
          <Button variant="outline" onClick={load.reload} disabled={load.loading}>{t('Refresh')}</Button>
        </PageActions>
      </PageHeader>
      {load.loading && !v ? (
        <Loading label={t('Loading the operations view')} />
      ) : load.error ? (
        <ErrorState message={describeError(load.error)} onRetry={load.reload} />
      ) : v ? (
        <>
          {v.warnings.length > 0 && (
            <Alert variant="warning" className="mb-5" data-testid="operations-warnings">
              {v.warnings.length === 1
                ? t('1 thing needs attention')
                : t('{count} things need attention', { count: v.warnings.length })}:{' '}
              {v.warnings.map(warningText).join('; ')}.
            </Alert>
          )}
          <div className="mb-5 grid gap-3 sm:grid-cols-2 lg:grid-cols-4" data-testid="operations-parts">
            <Part title={t('Service')} ok text={t('Running')} />
            <Part title={t('Database')} ok={v.database === 'ok'} text={v.database === 'ok'
              ? t('OK, structure version {version}', { version: v.structureVersion }) : t('Failed')} />
            <Part title={t('Backup')} ok={!!v.backup.configured && (v.backup.warnings ?? []).length === 0}
              text={!v.backup.configured ? t('Not configured') : (v.backup.warnings ?? []).length === 0 ? t('OK')
                : t('{count} warning(s)', { count: (v.backup.warnings ?? []).length })} link="/backup" />
            <Part title={t('Log archive')} ok={v.logArchive === 'ok'} text={t(LOG_ARCHIVE[v.logArchive]?.label ?? v.logArchive)} />
          </div>
          <Card className="mb-5">
            <h2>{t('Background jobs')}</h2>
            <Table data-testid="jobs">
              <TableHeader>
                <TableRow>
                  <TableHead scope="col">{t('Job')}</TableHead>
                  <TableHead scope="col">{t('State')}</TableHead>
                  <TableHead scope="col">{t('Last run')}</TableHead>
                  <TableHead scope="col">{t('Next run')}</TableHead>
                  {manage && <TableHead scope="col"><span className="sr-only">{t('Actions')}</span></TableHead>}
                </TableRow>
              </TableHeader>
              <TableBody>
                {v.jobs.map((j) => <JobRow key={j.name} job={j} manage={manage} onChanged={load.reload} />)}
              </TableBody>
            </Table>
            <p className="text-xs text-muted-foreground">
              {t('“Run now” starts the job at its next check, within a few minutes. A paused job does not run on any server until it is resumed.')}
            </p>
          </Card>
          <RulesKeyCard />
          <RequestLimitsCard limits={v.requestLimits ?? []} />
          <MonitoringCard prometheus={v.monitoring?.prometheus ?? false} />
          <TlsCertificatesCard certificates={v.tlsCertificates ?? []} serverTime={v.serverTime} />
          <MaintenanceCard maintenance={v.maintenance} manage={manage} onChanged={load.reload} />
          <Card>
            <h2>{t('Organizations')}</h2>
            <Table data-testid="organization-totals">
              <TableHeader>
                <TableRow>
                  <TableHead scope="col">{t('Organization')}</TableHead>
                  <TableHead scope="col">{t('State')}</TableHead>
                  <TableHead scope="col" className="text-right">{t('Computers')}</TableHead>
                  <TableHead scope="col" className="text-right">{t('Active users')}</TableHead>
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
            {!v.organizationsComplete && <p className="text-sm text-muted-foreground">{t('Only the first 1000 are counted.')}</p>}
            <p className="text-xs text-muted-foreground">{t('Read at {time}.', { time: dateTime(v.serverTime) })}</p>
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
        <Badge variant={ok ? 'success' : 'danger'}>{ok ? t('OK') : tc('problem', 'Check')}</Badge> {text}
      </div>
      {link && <Link to={link} className="text-sm">{t('Details')}</Link>}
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
      toast('success', {
        run: t('{job} starts at its next check.', { job: job.name }),
        pause: t('{job} paused.', { job: job.name }),
        resume: t('{job} resumed.', { job: job.name }),
      }[action]);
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
        {JOBS[job.name] && <div className="text-xs text-muted-foreground">{t(JOBS[job.name] ?? job.name)}</div>}
      </TableCell>
      <TableCell>
        <Badge variant={state.variant}>{t(state.label)}</Badge>
        {job.pausedByName && (
          <div className="text-xs text-muted-foreground">
            {t('by {name}, {time}', { name: job.pausedByName, time: dateTime(job.pausedAt) })}
          </div>
        )}
      </TableCell>
      <TableCell className="whitespace-nowrap">{job.lastStartedAt ? dateTime(job.lastStartedAt) : t('Never')}</TableCell>
      <TableCell className="whitespace-nowrap">{job.nextStartAt ? dateTime(job.nextStartAt) : '—'}</TableCell>
      {manage && (
        <TableCell className="flex flex-wrap gap-2">
          {job.state === 'paused' ? (
            <Button size="sm" variant="outline" disabled={busy} onClick={() => act('resume')}
              aria-label={t('Resume {job}', { job: job.name })}>{t('Resume')}</Button>
          ) : (
            <>
              <Button size="sm" variant="outline" disabled={busy} onClick={() => act('run')}
                aria-label={t('Run {job} now', { job: job.name })}>{t('Run now')}</Button>
              <Button size="sm" variant="outline" disabled={busy} onClick={() => act('pause')}
                aria-label={t('Pause {job}', { job: job.name })}>{t('Pause')}</Button>
            </>
          )}
        </TableCell>
      )}
    </TableRow>
  );
}

/** What each request limit protects, for the operator. */
export const LIMITS: Record<RequestLimitStatus['name'], string> = {
  console: L('Console and API token requests'),
  agent: L('Requests of the agent on each computer'),
  enrollment: L('Failed attempts to add a computer'),
  inquiry: L('Contact form of the website'),
};

function allowance(l: RequestLimitStatus): string {
  const window = l.windowSeconds % 3600 === 0
    ? (l.windowSeconds === 3600 ? tc('per', 'hour') : tc('per', '{count} hours', { count: l.windowSeconds / 3600 }))
    : l.windowSeconds === 60 ? tc('per', 'minute') : tc('per', '{count} minutes', { count: l.windowSeconds / 60 });
  const per = l.per === 'user' ? tc('per', 'user') : l.per === 'device' ? tc('per', 'device')
    : l.per === 'network' ? tc('per', 'network') : l.per;
  return t('{max} per {per} per {window}', { max: l.max, per, window });
}

/** Why changed TLS files were refused (D-255). */
const TLS_REFUSALS: Record<string, string> = {
  key_file_unsafe: L('the key file is readable by others or not owned by the server account'),
  unreadable: L('the files cannot be read'),
  not_pem: L('the files are not a PEM certificate and key'),
  key_mismatch: L('the key does not belong to the certificate'),
  expired: L('the certificate has expired'),
  not_yet_valid: L('the certificate is not valid yet'),
  name_mismatch: L('the certificate does not name the agent address'),
  load_failed: L('the server could not load them'),
};

/** Map 13.14 (D-255): the server's TLS certificates and whether a changed file was loaded. */
function TlsCertificatesCard({ certificates, serverTime }: { certificates: TlsCertificateStatus[]; serverTime: string }) {
  if (certificates.length === 0) return null;
  const now = Date.parse(serverTime);
  return (
    <Card className="mb-5" data-testid="tls-certificates">
      <h2>{t('TLS certificates')}</h2>
      <Table>
        <TableHeader>
          <TableRow>
            <TableHead scope="col">{t('Address')}</TableHead>
            <TableHead scope="col">{t('Valid until')}</TableHead>
            <TableHead scope="col">{t('Loaded')}</TableHead>
            <TableHead scope="col">{t('Last change')}</TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {certificates.map((c) => {
            const days = c.validUntil ? Math.floor((Date.parse(c.validUntil) - now) / 86_400_000) : null;
            return (
              <TableRow key={c.name} data-testid={`tls-${c.name}`}>
                <TableCell>{c.name === 'agent' ? t('Agent address') : t('Console address')}</TableCell>
                <TableCell>
                  {c.validUntil ? dateTime(c.validUntil) : '—'}{' '}
                  {days !== null && days < 30 && (
                    <Badge variant={days < 7 ? 'danger' : 'warning'}>{t('{count} days left', { count: Math.max(days, 0) })}</Badge>
                  )}
                </TableCell>
                <TableCell>{c.loadedAt ? dateTime(c.loadedAt) : '—'}</TableCell>
                <TableCell>
                  {c.refused
                    ? <Badge variant="danger">{t('Refused: {reason}', { reason: t(TLS_REFUSALS[c.refused] ?? c.refused) })}</Badge>
                    : <Badge variant="success">{t('In use')}</Badge>}
                </TableCell>
              </TableRow>
            );
          })}
        </TableBody>
      </Table>
      <p className="text-muted-foreground text-sm">
        {t('Replace the certificate and key files in place: the server checks them every minute and loads a valid pair without a restart. A refused pair is not used; the earlier certificate keeps serving.')}
      </p>
    </Card>
  );
}

/** Map 19.8 (D-230): how an outside monitoring system reads this server. */
function MonitoringCard({ prometheus }: { prometheus: boolean }) {
  return (
    <Card className="mb-5" data-testid="monitoring">
      <h2>{t('Monitoring')}</h2>
      <p>
        {t('Prometheus metrics')}{' '}
        <Badge variant={prometheus ? 'success' : 'neutral'}>{prometheus ? t('On') : t('Off')}</Badge>
      </p>
      <p className="text-muted-foreground text-sm">
        {prometheus
          ? t('A monitoring system reads GET /metrics with the monitoring token as “Authorization: Bearer”. It shows platform totals only, never names of organizations or users.')
          : t('To turn it on, give the server classguard.monitoring.token-file: a file with a token of at least 32 characters, readable only by the server account. Then restart the server.')}
      </p>
      <p className="text-muted-foreground text-sm">{t('Health without a token: GET /health.')}</p>
    </Card>
  );
}

/** Map 18.7 (D-233): every limit, what it allows and how often it refused a request. */
function RequestLimitsCard({ limits }: { limits: RequestLimitStatus[] }) {
  if (limits.length === 0) return null;
  return (
    <Card className="mb-5">
      <h2>{t('Request limits')}</h2>
      <p className="text-muted-foreground">
        {t('A caller above its limit gets “too many requests” and a waiting time; nobody else is affected. Counted since this server started.')}
      </p>
      <Table data-testid="request-limits">
        <TableHeader>
          <TableRow>
            <TableHead scope="col">{t('Limit')}</TableHead>
            <TableHead scope="col">{t('Allows')}</TableHead>
            <TableHead scope="col" className="text-right">{t('Refused this hour')}</TableHead>
            <TableHead scope="col" className="text-right">{t('Refused in 24 hours')}</TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {limits.map((l) => (
            <TableRow key={l.name}>
              <TableCell>{t(LIMITS[l.name] ?? l.name)}</TableCell>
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
      setProblem(t('Write the message the organization users will see.'));
      return;
    }
    setBusy(true);
    setProblem(null);
    try {
      await operationsApi.maintenance(active, active ? message.trim() : null);
      toast('success', active ? t('Maintenance mode is on.') : t('Maintenance mode is off.'));
      onChanged();
    } catch (failure) {
      setProblem(describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card className="mb-5">
      <h2>{t('Maintenance mode')}</h2>
      <p className="text-muted-foreground">
        {t('While it is on, organization users can sign in and look at everything, but every change is refused and they see your message. Computers keep working, and so do you.')}
      </p>
      {maintenance ? (
        <Alert variant="warning" className="mb-3" role="status">
          {t('On since {time}:', { time: dateTime(maintenance.since) })} {maintenance.message}
        </Alert>
      ) : (
        <p className="mb-3"><Badge variant="success">{t('Off')}</Badge></p>
      )}
      {manage && (
        <form onSubmit={(e) => set(true, e)} aria-label={t('Maintenance mode')} noValidate>
          <Field>
            <span>{t('Message for organization users')}</span>
            <Textarea value={message} maxLength={500} rows={2} onChange={(e) => setMessage(e.target.value)} />
          </Field>
          {problem && <FormError>{problem}</FormError>}
          <div className="flex flex-wrap gap-2">
            <Button type="submit" disabled={busy}>{maintenance ? t('Change message') : t('Turn on')}</Button>
            {maintenance && (
              <Button type="button" variant="outline" disabled={busy} onClick={() => set(false)}>{t('Turn off')}</Button>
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
    case 'database_failed': return t('the database does not answer');
    case 'job_failed': return t('job {name} failed', { name: name ?? '' });
    case 'job_late': return t('job {name} is late', { name: name ?? '' });
    case 'job_paused': return t('job {name} is paused', { name: name ?? '' });
    case 'jobs_unreadable': return t('the jobs cannot be read');
    case 'log_archive_behind': return t('the log archive is more than 5 minutes behind');
    case 'log_archive_failed': return t('the log archive failed');
    case 'log_archive_off': return t('the backup is not configured');
    case 'backup_warnings': return t('the backup has warnings');
    case 'organizations_unreadable': return t('the organizations cannot be counted');
    case 'maintenance_on': return t('maintenance mode is on');
    default: return w;
  }
}
