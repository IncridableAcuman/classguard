import { useState } from 'react';
import { Link } from 'react-router';
import { api } from '../api/endpoints';
import { describeError } from '../api/client';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { dateTime } from '../format';
import { L, t } from '../i18n';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

/** Security actions in the order of GET /api/v1/security-events, with what they mean for an administrator. */
export const SECURITY_LABELS: Record<string, { label: string; hint: string }> = {
  'signin.failed': { label: L('Failed sign-ins'), hint: L('Wrong password for an existing account') },
  'signin.factor_failed': { label: L('Failed second factor'), hint: L('Correct password, wrong code') },
  'signin.wait_started': { label: L('Sign-in waits'), hint: L('Too many failures: an account or address must wait') },
  'signin.verification_failed': { label: L('Failed verifications'), hint: L('Wrong code before a sensitive action') },
  'access.unusual_sign_in': { label: L('Unusual sign-ins'), hint: L('New browser and new network') },
  'access.known_browser_ended': { label: L('Known browsers ended'), hint: L('Ended early, for example after a password change') },
  'access.refused': { label: L('Refused access'), hint: L('A user asked for something the role or scope does not allow') },
  'enrollment.refused': { label: L('Refused enrollments'), hint: L('Wrong, used or expired token or room code') },
  'device.suspected_copy': { label: L('Suspected copies'), hint: L('A computer credential used by a copied system') },
  'device.revoked': { label: L('Revoked computers'), hint: L('Trust in a computer ended') },
  'user.factor_reset': { label: L('Second factor resets'), hint: L('An owner reset a user’s second factor') },
  'user.password_reset': { label: L('One-time passwords reissued'), hint: L('An administrator gave a user a new one-time password') },
  'user.password_reset_started': { label: L('Password resets started'), hint: L('An owner started a reset') },
  'user.password_reset_completed': { label: L('Password resets completed'), hint: L('A user set a new password by a reset') },
  'user.sessions_ended': { label: L('Sessions ended'), hint: L('Sessions ended by an owner or by the user') },
  'user.disabled': { label: L('Users disabled'), hint: L('An account can no longer sign in') },
};

const PERIODS = [1, 7, 30, 90];

/** The translated name of a security action, or the action code when it has none. */
export function securityLabel(action: string): string {
  const meta = SECURITY_LABELS[action];
  return meta ? t(meta.label) : action;
}

/**
 * Security events of the organization (device map 13.7): how often each security-relevant event happened in the
 * chosen period, and the newest such records. The data is the audit log itself; reading it is recorded like reading
 * the audit log. Needs audit.read.
 */
export function SecurityPage() {
  const [days, setDays] = useState(7);
  const load = useLoad((signal) => api.securityEvents(days, signal), [days]);
  const data = load.data;

  return (
    <section aria-labelledby="security-page-title">
      <PageHeader>
        <div>
          <h1 id="security-page-title">{t('Security events')}</h1>
          <p className="text-muted-foreground">
            {t('Sign-in failures, refused access, suspicious computers and account resets, from the audit log.')}
          </p>
        </div>
        <div className="flex flex-wrap gap-2" role="group" aria-label={t('Period')}>
          {PERIODS.map((p) => (
            <Button key={p} variant={p === days ? 'default' : 'outline'} aria-pressed={p === days}
              onClick={() => setDays(p)}>
              {p === 1 ? t('24 hours') : t('{count} days', { count: p })}
            </Button>
          ))}
        </div>
      </PageHeader>
      {load.loading && !data ? (
        <Loading label={t('Loading security events')} />
      ) : load.error ? (
        <ErrorState message={describeError(load.error)} onRetry={load.reload} />
      ) : data ? (
        <>
          <div className="mb-5 grid gap-3 sm:grid-cols-3 lg:grid-cols-5" data-testid="security-counts">
            {Object.entries(data.counts).map(([action, count]) => {
              const meta = SECURITY_LABELS[action];
              return (
                <Card key={action} className={count > 0 ? 'border-warning' : undefined}>
                  <div className="text-2xl font-semibold" aria-label={`${securityLabel(action)}: ${count}`}>{count}</div>
                  <div className="font-medium">{securityLabel(action)}</div>
                  {meta && <div className="text-xs text-muted-foreground">{t(meta.hint)}</div>}
                </Card>
              );
            })}
          </div>
          {data.recent.length === 0 ? (
            <EmptyState title={t('No security events')}>{t('Nothing in this period.')}</EmptyState>
          ) : (
            <Card>
              <h2>{t('Newest')}</h2>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead scope="col">{t('Time')}</TableHead>
                    <TableHead scope="col">{t('Event')}</TableHead>
                    <TableHead scope="col">{t('Who')}</TableHead>
                    <TableHead scope="col">{t('What')}</TableHead>
                    <TableHead scope="col">{t('Result')}</TableHead>
                    <TableHead scope="col">{t('Address')}</TableHead>
                    <TableHead scope="col"><span className="sr-only">{t('Incident')}</span></TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {data.recent.map((e) => (
                    <TableRow key={e.id}>
                      <TableCell className="whitespace-nowrap">{dateTime(e.time)}</TableCell>
                      <TableCell>{securityLabel(e.action)}</TableCell>
                      <TableCell>{e.actor.name ?? e.actor.kind ?? '—'}</TableCell>
                      <TableCell>
                        {e.target.kind === 'device' && e.target.id
                          ? <Link to={`/devices/${e.target.id}`}>{e.target.name ?? e.target.id}</Link>
                          : e.target.name ?? '—'}
                      </TableCell>
                      <TableCell>
                        <Badge variant={e.result === 'success' ? 'success' : 'danger'}>{e.result}</Badge>
                      </TableCell>
                      <TableCell className="font-mono text-xs">{e.address ?? '—'}</TableCell>
                      <TableCell>
                        <Link
                          to={`/incidents?${new URLSearchParams({ event: e.id,
                            title: `${securityLabel(e.action)}: ${e.target.name ?? e.actor.name ?? ''}`.replace(/: $/, '') })}`}
                          aria-label={t('Open an incident from {event} at {time}', { event: securityLabel(e.action), time: dateTime(e.time) })}
                          className="whitespace-nowrap text-sm">
                          {t('Open incident')}
                        </Link>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </Card>
          )}
          <p className="text-muted-foreground">
            {t('Since {time}.', { time: dateTime(data.since) })} <Link to="/audit">{t('Open the full audit log')}</Link>.
          </p>
        </>
      ) : null}
    </section>
  );
}
