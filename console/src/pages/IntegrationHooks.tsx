import { useEffect, useState, type FormEvent } from 'react';
import { ApiError, describeError } from '../api/client';
import { hooks, type SiemSettings, type Webhook, type WebhookEvent, type WebhookWithSecret } from '../api/integrations';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { Dialog } from '../components/Dialog';
import { useToast } from '../components/Toasts';
import { dateTime } from '../format';
import { L, t } from '../i18n';
import { Alert, FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Checkbox } from '../components/ui/checkbox';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { Textarea } from '../components/ui/textarea';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

export const EVENT_LABELS: Record<WebhookEvent, string> = {
  'alert.opened': L('Alert opened'),
  'alert.escalated': L('Alert escalated'),
  'alert.closed': L('Alert closed'),
  'room_alert.opened': L('Room alert opened'),
  'room_alert.closed': L('Room alert closed'),
  'audit.recorded': L('Every audit record'),
};

const FAILURES: Record<string, string> = {
  address_refused: L('The address is local or private and is refused.'),
  host_unknown: L('The host name is unknown.'),
  tls_failed: L('The TLS connection failed (certificate or protocol).'),
  timeout: L('No answer within 10 seconds.'),
  connection_failed: L('The connection failed.'),
  answer_invalid: L('The answer was not HTTP.'),
  url_refused: L('The address is not allowed.'),
  certificate_invalid: L('The certificate is not valid PEM.'),
};

/** A stored failure code as a sentence; status_NNN gives the HTTP status. */
export function failureText(code: string | null): string {
  if (!code) return '';
  const status = /^status_(\d{3})$/.exec(code);
  if (status) return t('The address answered HTTP {status}.', { status: status[1] ?? '' });
  return FAILURES[code] ? t(FAILURES[code]) : code;
}

/** Same rules as the server (D-228): https, at most 500 characters, no spaces. */
export function urlProblem(value: string): string | null {
  const v = value.trim();
  if (!/^https:\/\/[^\s]+$/.test(v) || v.length > 500) return t('Enter an address that starts with https://.');
  try {
    const url = new URL(v);
    if (url.username || url.password || url.hash) return t('The address cannot hold a user name, password or #part.');
  } catch {
    return t('Enter an address that starts with https://.');
  }
  return null;
}

/** Webhooks (map 19.4): HTTPS addresses that receive chosen events as signed POST requests. */
export function WebhooksSection() {
  const { can } = useAuth();
  const list = useLoad((signal) => hooks.webhooks(signal), []);
  const [secret, setSecret] = useState<WebhookWithSecret | null>(null);
  const [deleting, setDeleting] = useState<Webhook | null>(null);
  const [open, setOpen] = useState<string | null>(null);
  const toast = useToast();
  const offered = (list.data?.events ?? []).filter((e) => e !== 'audit.recorded' || can('audit.read'));

  async function run(action: () => Promise<unknown>, done?: string) {
    try {
      await action();
      if (done) toast('success', done);
    } catch (failure) {
      toast('error', describeError(failure));
    }
    list.reload();
  }

  async function test(hook: Webhook) {
    try {
      const result = await hooks.testWebhook(hook.id);
      if (result.delivered) toast('success', t('Test delivered (HTTP {status}).', { status: String(result.responseStatus) }));
      else toast('error', t('Test failed: {reason}', { reason: failureText(result.failure) }));
    } catch (failure) {
      toast('error', describeError(failure));
    }
    list.reload();
  }

  return (
    <section aria-labelledby="webhooks-title" className="mb-8">
      <h2 id="webhooks-title">{t('Webhooks')}</h2>
      <p className="text-muted-foreground mb-3 text-sm">
        {t('ClassGuard sends the chosen events as JSON in a POST request to each address, signed with its secret in the X-ClassGuard-Signature header (t=time,v1=HMAC-SHA-256 of "time.body"). A failed delivery is tried six times within about nine hours.')}
      </p>
      {secret ? (
        <SecretReveal hook={secret} onDone={() => setSecret(null)} />
      ) : list.data ? (
        <WebhookForm offered={offered} onCreated={(h) => { setSecret(h); list.reload(); }} />
      ) : null}
      {list.loading && !list.data ? (
        <Loading label={t('Loading webhooks')} />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : list.data && list.data.items.length === 0 ? (
        <EmptyState title={t('No webhooks yet')}>{t('Addresses you add appear here.')}</EmptyState>
      ) : list.data ? (
        <Table aria-label={t('Webhooks')}>
          <TableHeader>
            <TableRow>
              <TableHead scope="col">{t('Name')}</TableHead>
              <TableHead scope="col">{t('Events')}</TableHead>
              <TableHead scope="col">{t('State')}</TableHead>
              <TableHead scope="col"><span className="sr-only">{t('Actions')}</span></TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {list.data.items.map((hook) => (
              <WebhookRow key={hook.id} hook={hook} open={open === hook.id}
                onToggle={() => setOpen(open === hook.id ? null : hook.id)}
                onTest={() => test(hook)}
                onSwitch={() => run(() => hooks.changeWebhook(hook.id, { enabled: !hook.enabled, revision: hook.revision }),
                  hook.enabled ? t('Webhook turned off.') : t('Webhook turned on.'))}
                onRenew={() => run(async () => setSecret(await hooks.renewWebhookSecret(hook.id)))}
                onDelete={() => setDeleting(hook)} />
            ))}
          </TableBody>
        </Table>
      ) : null}
      {deleting && (
        <Dialog title={t('Remove webhook')} onClose={() => setDeleting(null)}>
          <p>{t('Remove the webhook {name} and its deliveries? This cannot be undone.', { name: deleting.name })}</p>
          <div className="mt-6 flex flex-wrap justify-end gap-2">
            <Button variant="outline" onClick={() => setDeleting(null)} data-autofocus>{t('Keep webhook')}</Button>
            <Button variant="destructive" onClick={() => {
              const hook = deleting;
              setDeleting(null);
              run(() => hooks.deleteWebhook(hook.id), t('Webhook removed.'));
            }}>{t('Remove webhook')}</Button>
          </div>
        </Dialog>
      )}
    </section>
  );
}

function WebhookRow({ hook, open, onToggle, onTest, onSwitch, onRenew, onDelete }: {
  hook: Webhook; open: boolean; onToggle: () => void; onTest: () => void; onSwitch: () => void; onRenew: () => void;
  onDelete: () => void;
}) {
  return (
    <>
      <TableRow>
        <TableCell>
          {hook.name}
          <div className="text-muted-foreground font-mono text-xs break-all">{hook.url}</div>
        </TableCell>
        <TableCell className="text-sm">{hook.events.map((e) => t(EVENT_LABELS[e] ?? e)).join(', ')}</TableCell>
        <TableCell>
          <Badge variant={!hook.enabled ? 'neutral' : hook.failuresInRow > 0 ? 'warning' : 'success'}>
            {!hook.enabled ? t('Off') : hook.failuresInRow > 0 ? t('Failing') : t('On')}
          </Badge>
          {hook.lastFailure && hook.failuresInRow > 0 && (
            <div className="text-muted-foreground text-xs">{failureText(hook.lastFailure)} {dateTime(hook.lastFailureAt)}</div>
          )}
          {hook.lastSuccessAt && (
            <div className="text-muted-foreground text-xs">{t('Last delivered {time}', { time: dateTime(hook.lastSuccessAt) })}</div>
          )}
        </TableCell>
        <TableCell>
          <div className="flex flex-wrap gap-1.5">
            <Button variant="outline" size="sm" onClick={onTest} aria-label={t('Send a test to {name}', { name: hook.name })}>{t('Test')}</Button>
            <Button variant="outline" size="sm" onClick={onToggle} aria-expanded={open}>{t('Deliveries')}</Button>
            <Button variant="outline" size="sm" onClick={onSwitch}>{hook.enabled ? t('Turn off') : t('Turn on')}</Button>
            <Button variant="outline" size="sm" onClick={onRenew}>{t('New secret')}</Button>
            <Button variant="outline" size="sm" onClick={onDelete} aria-label={t('Remove webhook {name}', { name: hook.name })}>{t('Remove')}</Button>
          </div>
        </TableCell>
      </TableRow>
      {open && (
        <TableRow>
          <TableCell colSpan={4}><Deliveries id={hook.id} /></TableCell>
        </TableRow>
      )}
    </>
  );
}

const DELIVERY_TONE = { queued: 'info', sent: 'success', failed: 'danger' } as const;
const DELIVERY_LABEL = { queued: L('Waiting'), sent: L('Delivered'), failed: L('Failed') };

function Deliveries({ id }: { id: string }) {
  const list = useLoad((signal) => hooks.webhookDeliveries(id, signal), [id]);
  if (list.loading && !list.data) return <Loading label={t('Loading deliveries')} />;
  if (list.error) return <ErrorState message={describeError(list.error)} onRetry={list.reload} />;
  if (!list.data || list.data.items.length === 0) return <p className="text-muted-foreground text-sm">{t('No deliveries yet.')}</p>;
  return (
    <Table aria-label={t('Deliveries')}>
      <TableHeader>
        <TableRow>
          <TableHead scope="col">{t('Event')}</TableHead>
          <TableHead scope="col">{t('Created')}</TableHead>
          <TableHead scope="col">{t('State')}</TableHead>
          <TableHead scope="col">{t('Attempts')}</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {list.data.items.map((d) => (
          <TableRow key={d.id}>
            <TableCell className="text-sm">{d.eventType === 'test' ? t('Test') : t(EVENT_LABELS[d.eventType as WebhookEvent] ?? d.eventType)}</TableCell>
            <TableCell className="text-sm">{dateTime(d.createdAt)}</TableCell>
            <TableCell>
              <Badge variant={DELIVERY_TONE[d.state]}>{t(DELIVERY_LABEL[d.state])}</Badge>
              {d.failure && <div className="text-muted-foreground text-xs">{failureText(d.failure)}</div>}
              {d.nextAttemptAt && <div className="text-muted-foreground text-xs">{t('Next attempt {time}', { time: dateTime(d.nextAttemptAt) })}</div>}
            </TableCell>
            <TableCell className="text-sm">{d.attempts}</TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}

function WebhookForm({ offered, onCreated }: { offered: WebhookEvent[]; onCreated: (h: WebhookWithSecret) => void }) {
  const [name, setName] = useState('');
  const [url, setUrl] = useState('');
  const [chosen, setChosen] = useState<Set<WebhookEvent>>(new Set(['alert.opened']));
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const issue = (name.trim() ? null : t('Enter a name.')) ?? urlProblem(url)
      ?? (chosen.size === 0 ? t('Choose at least one event.') : null);
    setProblem(issue);
    if (issue) return;
    setBusy(true);
    try {
      const created = await hooks.createWebhook({ name: name.trim(), url: url.trim(), events: offered.filter((e) => chosen.has(e)) });
      setName('');
      setUrl('');
      setBusy(false);
      onCreated(created);
    } catch (failure) {
      setProblem(failure instanceof ApiError && failure.code === 'too_many'
        ? t('This organization already has 10 webhooks. Remove one first.')
        : failure instanceof ApiError && failure.field === 'url'
          ? t('This address is not allowed: it must be https and reach a public address.')
          : describeError(failure));
      setBusy(false);
    }
  }

  return (
    <Card as="form" className="mb-5 grid gap-3" onSubmit={onSubmit} noValidate aria-label={t('Add webhook')}>
      <div className="flex flex-wrap items-end gap-3 [&>label]:mb-0">
        <Field className="min-w-48">
          <span>{t('Name')}</span>
          <Input name="webhook-name" maxLength={100} value={name} onChange={(e) => setName(e.target.value)} placeholder={t('For example: Help desk')} />
        </Field>
        <Field className="min-w-72 flex-1">
          <span>{t('Address (https)')}</span>
          <Input name="webhook-url" maxLength={500} value={url} onChange={(e) => setUrl(e.target.value)} placeholder="https://example.org/classguard" />
        </Field>
      </div>
      <fieldset className="grid gap-1.5">
        <legend className="mb-1 text-sm font-medium">{t('Events')}</legend>
        {offered.map((e) => (
          <label key={e} className="flex items-center gap-2 text-sm">
            <Checkbox checked={chosen.has(e)} onChange={() => setChosen((c) => {
              const next = new Set(c);
              if (next.has(e)) next.delete(e); else next.add(e);
              return next;
            })} />
            {t(EVENT_LABELS[e] ?? e)}
          </label>
        ))}
      </fieldset>
      {problem && <FormError>{problem}</FormError>}
      <div><Button type="submit" disabled={busy}>{busy ? t('Adding…') : t('Add webhook')}</Button></div>
    </Card>
  );
}

function SecretReveal({ hook, onDone }: { hook: WebhookWithSecret; onDone: () => void }) {
  const toast = useToast();
  async function copy() {
    try {
      await navigator.clipboard.writeText(hook.secret);
      toast('success', t('Copied to the clipboard.'));
    } catch {
      toast('error', t('Copying failed. Select the secret and copy it by hand.'));
    }
  }
  return (
    <Card as="section" className="mb-5 border-warning/40 ring-4 ring-warning/10" aria-labelledby="secret-title">
      <h3 id="secret-title">{t('Signing secret of “{name}”', { name: hook.name })}</h3>
      <Alert as="p" variant="warning" role="alert">
        {t('Copy this secret now and keep it in the receiving program: it checks the signature of each request with it. It is shown only this once.')}
      </Alert>
      <div className="my-4 flex flex-wrap items-center gap-2.5 rounded-lg border bg-muted/40 p-2">
        <code className="rounded-md border bg-card px-3 py-1.5 font-mono text-sm break-all select-all" aria-label={t('Secret value')}>{hook.secret}</code>
        <Button variant="outline" size="sm" onClick={copy}>{t('Copy secret')}</Button>
      </div>
      <div className="flex justify-end"><Button onClick={onDone}>{t('I have copied it; hide')}</Button></div>
    </Card>
  );
}

/** SIEM export (map 19.7): the audit log and alerts as syslog over TLS. Needs audit.read as well. */
export function SiemSection() {
  const { can } = useAuth();
  const settings = useLoad((signal) => (can('audit.read') ? hooks.siemSettings(signal) : Promise.resolve(null)), []);
  if (!can('audit.read')) return null;
  return (
    <section aria-labelledby="siem-title" className="mb-8">
      <h2 id="siem-title">{t('SIEM export')}</h2>
      <p className="text-muted-foreground mb-3 text-sm">
        {t('Every new audit record and alert change goes to your syslog server as an RFC 5424 message over TLS (port 6514 by default). Turned on, the export starts with new events; older ones are not sent.')}
      </p>
      {settings.loading && !settings.data ? (
        <Loading label={t('Loading SIEM settings')} />
      ) : settings.error ? (
        <ErrorState message={describeError(settings.error)} onRetry={settings.reload} />
      ) : settings.data ? (
        <SiemForm settings={settings.data} onSaved={settings.reload} />
      ) : null}
    </section>
  );
}

function SiemForm({ settings, onSaved }: { settings: SiemSettings; onSaved: () => void }) {
  const toast = useToast();
  const [enabled, setEnabled] = useState(settings.configured ? settings.enabled : true);
  const [host, setHost] = useState(settings.host ?? '');
  const [port, setPort] = useState(String(settings.port));
  const [ca, setCa] = useState(settings.caCertificate ?? '');
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    setEnabled(settings.configured ? settings.enabled : true);
    setHost(settings.host ?? '');
    setPort(String(settings.port));
    setCa(settings.caCertificate ?? '');
  }, [settings]);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const portNumber = Number(port.trim());
    const issue = !/^[A-Za-z0-9.:-]{1,253}$/.test(host.trim()) ? t('Enter the host name of the syslog server.')
      : !/^\d{1,5}$/.test(port.trim()) || portNumber < 1 || portNumber > 65535 ? t('Enter a port from 1 to 65535.') : null;
    setProblem(issue);
    if (issue) return;
    setBusy(true);
    try {
      await hooks.saveSiemSettings({ enabled, host: host.trim(), port: portNumber, caCertificate: ca.trim() || null, revision: settings.revision });
      toast('success', t('SIEM settings saved.'));
      onSaved();
    } catch (failure) {
      setProblem(failure instanceof ApiError && failure.field === 'caCertificate'
        ? t('The certificate is not valid PEM.')
        : failure instanceof ApiError && failure.field === 'host'
          ? t('This host is not allowed: it must reach a public address.')
          : describeError(failure));
    }
    setBusy(false);
  }

  async function test() {
    try {
      const result = await hooks.testSiem();
      if (result.delivered) toast('success', t('Test message sent.'));
      else toast('error', t('Test failed: {reason}', { reason: failureText(result.failure) }));
    } catch (failure) {
      toast('error', describeError(failure));
    }
  }

  return (
    <Card as="form" className="grid gap-3" onSubmit={onSubmit} noValidate aria-label={t('SIEM settings')}>
      <div className="flex flex-wrap items-end gap-3 [&>label]:mb-0">
        <Field className="min-w-64 flex-1">
          <span>{t('Syslog server')}</span>
          <Input name="siem-host" value={host} onChange={(e) => setHost(e.target.value)} placeholder="siem.example.org" />
        </Field>
        <Field>
          <span>{t('Port')}</span>
          <Input name="siem-port" inputMode="numeric" className="w-28" value={port} onChange={(e) => setPort(e.target.value)} />
        </Field>
      </div>
      <Field>
        <span>{t('Certificate of your own authority (PEM, optional)')}</span>
        <Textarea name="siem-ca" rows={3} className="font-mono text-xs" value={ca} onChange={(e) => setCa(e.target.value)}
          placeholder="-----BEGIN CERTIFICATE-----" />
      </Field>
      <label className="flex items-center gap-2 text-sm">
        <Checkbox checked={enabled} onChange={() => setEnabled((v) => !v)} />
        {t('Send events')}
      </label>
      {settings.configured && (
        <p className="text-muted-foreground text-sm">
          {t('{count} messages sent', { count: settings.sentTotal })}
          {settings.lastSentAt ? ` · ${t('last {time}', { time: dateTime(settings.lastSentAt) })}` : ''}
          {settings.lastFailure ? ` · ${t('last failure: {reason}', { reason: failureText(settings.lastFailure) })} ${dateTime(settings.lastFailureAt)}` : ''}
        </p>
      )}
      {problem && <FormError>{problem}</FormError>}
      <div className="flex flex-wrap gap-2">
        <Button type="submit" disabled={busy}>{busy ? t('Saving…') : t('Save')}</Button>
        {settings.configured && <Button type="button" variant="outline" onClick={test}>{t('Send a test message')}</Button>}
      </div>
    </Card>
  );
}
