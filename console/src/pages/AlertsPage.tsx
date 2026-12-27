import { useState } from 'react';
import { Link } from 'react-router';
import { api, type AlertKind, type DeviceAlert } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { dateTime } from '../format';
import { FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Checkbox } from '../components/ui/checkbox';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { ALERT_KINDS, alertText } from './alertKinds';
import { EmailSettingsCard } from './EmailSettings';
import { NativeSelect } from '../components/ui/native-select';
import { t } from '../i18n';

/** D-226: 5 to 1440 minutes, 0 = never. */
const ESCALATION_CHOICES = [0, 5, 10, 15, 30, 60, 120, 240, 480, 1440];

function minutesText(m: number): string {
  if (m === 0) return t('Never');
  if (m % 60 === 0) return m === 60 ? t('1 hour') : t('{count} hours', { count: m / 60 });
  return t('{count} minutes', { count: m });
}

/**
 * Device alerts (map section 12): what is wrong now, what was wrong (90 days), which kinds the organization raises,
 * when unhandled alerts escalate to the owners (12.10), which kinds the user does not want counted or e-mailed, and
 * the organization's SMTP server (12.7). The server checks every minute.
 */
export function AlertsPage() {
  const { can } = useAuth();
  const [state, setState] = useState<'open' | 'closed'>('open');
  const list = useLoad((signal) => api.alerts(state, signal), [state]);

  return (
    <section aria-labelledby="alerts-title">
      <PageHeader>
        <div>
          <h1 id="alerts-title">{t('Alerts')}</h1>
          <p className="text-muted-foreground">
            {t('Computers that need attention: offline for long, agent problems, rules that cannot be applied, a full disk, or a suspected copy. Checked every minute.')}
          </p>
        </div>
      </PageHeader>
      <div className="mt-5 flex gap-2" role="group" aria-label={t('Which alerts')}>
        <Button variant={state === 'open' ? 'default' : 'outline'} aria-pressed={state === 'open'}
          onClick={() => setState('open')}>{t('Open')}</Button>
        <Button variant={state === 'closed' ? 'default' : 'outline'} aria-pressed={state === 'closed'}
          onClick={() => setState('closed')}>{t('History')}</Button>
      </div>
      {list.loading && !list.data ? (
        <Loading label={t('Loading alerts')} />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : (list.data?.items.length ?? 0) === 0 ? (
        <EmptyState title={state === 'open' ? t('No open alerts') : t('No closed alerts in the last 90 days')}>
          {state === 'open' ? t('Every computer you can see is fine.') : null}
        </EmptyState>
      ) : (
        <AlertTable items={list.data!.items} closed={state === 'closed'} manage={can('device.manage')}
          onChanged={list.reload} />
      )}
      <div className="mt-5 grid gap-5 lg:grid-cols-2">
        <OrganizationKinds manage={can('policy.manage')} />
        <OwnKinds />
      </div>
      {can('policy.manage') && <EmailSettingsCard />}
    </section>
  );
}

function AlertTable({ items, closed, manage, onChanged }: { items: DeviceAlert[]; closed: boolean; manage: boolean;
  onChanged: () => void }) {
  const toast = useToast();
  const [busy, setBusy] = useState<string | null>(null);

  async function acknowledge(a: DeviceAlert) {
    setBusy(a.id);
    try {
      await api.acknowledgeAlert(a.id);
      toast('success', t('Alert of {device} acknowledged.', { device: a.deviceName }));
      onChanged();
    } catch (failure) {
      toast('error', failure instanceof ApiError && failure.code === 'state_conflict'
        ? t('The alert has closed in the meantime.') : describeError(failure));
      onChanged();
    } finally {
      setBusy(null);
    }
  }

  return (
    <Table wrapClassName="mt-3">
      <TableHeader>
        <TableRow>
          <TableHead scope="col">{t('Computer')}</TableHead>
          <TableHead scope="col">{t('Problem')}</TableHead>
          <TableHead scope="col">{t('Level')}</TableHead>
          <TableHead scope="col">{t('Since')}</TableHead>
          {closed && <TableHead scope="col">{t('Ended')}</TableHead>}
          <TableHead scope="col">{t('Acknowledged')}</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {items.map((a) => (
          <TableRow key={a.id}>
            <TableCell><Link to={`/devices/${a.deviceId}`}>{a.deviceName}</Link></TableCell>
            <TableCell>{alertText(a.kind)}</TableCell>
            <TableCell>
              <span className="inline-flex flex-wrap gap-1">
                <Badge variant={a.level === 'critical' ? 'danger' : 'warning'}>
                  {a.level === 'critical' ? t('Critical') : t('Warning')}
                </Badge>
                {a.escalatedAt && !a.acknowledgedAt && !closed && (
                  <Badge variant="danger" title={t('Escalated to the owners {time}', { time: dateTime(a.escalatedAt) })}>{t('Escalated')}</Badge>
                )}
              </span>
            </TableCell>
            <TableCell>{dateTime(a.openedAt)}</TableCell>
            {closed && <TableCell>{a.closedAt ? dateTime(a.closedAt) : '—'}</TableCell>}
            <TableCell>
              {a.acknowledgedAt ? (
                `${a.acknowledgedByName ?? ''}, ${dateTime(a.acknowledgedAt)}`
              ) : manage && !closed ? (
                <Button variant="outline" size="sm" disabled={busy === a.id} onClick={() => acknowledge(a)}
                  aria-label={t('Acknowledge {problem} on {device}', { problem: alertText(a.kind), device: a.deviceName })}>
                  {t('Acknowledge')}
                </Button>
              ) : '—'}
            </TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}

/** Kinds the organization raises (policy.manage changes them). */
function OrganizationKinds({ manage }: { manage: boolean }) {
  const toast = useToast();
  const settings = useLoad((signal) => api.alertSettings(signal), []);
  const [disabled, setDisabled] = useState<AlertKind[] | null>(null);
  const [escalation, setEscalation] = useState<number | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const s = settings.data;
  if (!s) return null;
  const shown = disabled ?? s.disabledKinds;
  const minutes = escalation ?? s.escalateAfterMinutes;
  const choices = ESCALATION_CHOICES.includes(s.escalateAfterMinutes) ? ESCALATION_CHOICES
    : [...ESCALATION_CHOICES, s.escalateAfterMinutes].sort((x, y) => x - y);

  async function save() {
    setBusy(true);
    setError(null);
    try {
      settings.replace(await api.changeAlertSettings(shown, minutes, s!.revision));
      setDisabled(null);
      setEscalation(null);
      toast('success', t('Alert settings saved.'));
    } catch (failure) {
      setError(failure instanceof ApiError && failure.code === 'old_revision'
        ? t('Someone else changed the alert kinds. Reload the page.') : describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card as="section" aria-labelledby="org-kinds-title">
      <h2 id="org-kinds-title">{t('Alerts the organization raises')}</h2>
      <ul className="m-0 mt-2 flex list-none flex-col gap-1.5 p-0">
        {ALERT_KINDS.map((k) => (
          <li key={k.kind}>
            <label className="flex items-center gap-2 text-sm">
              <Checkbox checked={!shown.includes(k.kind)} disabled={!manage || busy}
                onChange={(e) => setDisabled(e.target.checked ? shown.filter((x) => x !== k.kind) : [...shown, k.kind])} />
              <span className="text-muted-foreground">{t(k.group)}:</span> {t(k.text)}
            </label>
          </li>
        ))}
      </ul>
      <label className="mt-4 flex flex-col gap-1.5 text-sm">
        <span className="font-medium">{t('Escalate to the owners when nobody acknowledges an alert within')}</span>
        <NativeSelect value={String(minutes)} disabled={!manage || busy}
          onChange={(e) => setEscalation(Number(e.target.value))}>
          {choices.map((m) => <option key={m} value={m}>{minutesText(m)}</option>)}
        </NativeSelect>
        <span className="text-muted-foreground">
          {t('The owners get a notice in the console, and an e-mail when e-mail is on.')}
        </span>
      </label>
      {manage && (
        <Button className="mt-3" variant="outline" disabled={busy || (disabled === null && escalation === null)}
          onClick={save}>
          {t('Save alert kinds')}
        </Button>
      )}
      {error && <FormError className="mt-2">{error}</FormError>}
    </Card>
  );
}

/** Kinds the user does not want counted as new (12.8); they stay listed. */
function OwnKinds() {
  const toast = useToast();
  const prefs = useLoad((signal) => api.alertPreferences(signal), []);
  const [muted, setMuted] = useState<AlertKind[] | null>(null);
  const [email, setEmail] = useState<boolean | null>(null);
  const [busy, setBusy] = useState(false);
  const p = prefs.data;
  if (!p) return null;
  const shown = muted ?? p.mutedKinds;
  const mailed = email ?? p.email;

  async function save() {
    setBusy(true);
    try {
      prefs.replace(await api.changeAlertPreferences(shown, mailed));
      setMuted(null);
      setEmail(null);
      toast('success', t('Your notification choices are saved.'));
    } catch (failure) {
      toast('error', describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card as="section" aria-labelledby="own-kinds-title">
      <h2 id="own-kinds-title">{t('My notifications')}</h2>
      <p className="text-muted-foreground text-sm">
        {t('Unticked kinds stay in the list but are not counted in the header or e-mailed to you.')}
      </p>
      <label className="mt-2 flex items-center gap-2 text-sm">
        <Checkbox checked={mailed} disabled={busy || (!p.emailAvailable && !mailed)}
          onChange={(e) => setEmail(e.target.checked)} />
        {t('E-mail me new alerts of computers I can see')}
      </label>
      {!p.emailAvailable && (
        <p className="text-muted-foreground m-0 mt-1 text-xs">{t('The organization does not send e-mail yet.')}</p>
      )}
      <ul className="m-0 mt-2 flex list-none flex-col gap-1.5 p-0">
        {ALERT_KINDS.map((k) => (
          <li key={k.kind}>
            <label className="flex items-center gap-2 text-sm">
              <Checkbox checked={!shown.includes(k.kind)} disabled={busy} aria-label={t('Notify me: {problem}', { problem: t(k.text) })}
                onChange={(e) => setMuted(e.target.checked ? shown.filter((x) => x !== k.kind) : [...shown, k.kind])} />
              {t(k.text)}
            </label>
          </li>
        ))}
      </ul>
      <Button className="mt-3" variant="outline" disabled={busy || (muted === null && email === null)} onClick={save}>
        {t('Save my choices')}
      </Button>
    </Card>
  );
}
