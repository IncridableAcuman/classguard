import { useState, type FormEvent } from 'react';
import { api, type EmailSettings } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import { useLoad } from '../components/useLoad';
import { useToast } from '../components/Toasts';
import { dateTime } from '../format';
import { FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Checkbox } from '../components/ui/checkbox';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { NativeSelect } from '../components/ui/native-select';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

/** Sentences of the fixed failure reasons of the server (D-225). */
const FAILURES: Record<string, string> = {
  connection_failed: 'The SMTP server could not be reached.',
  timeout: 'The SMTP server did not answer in time.',
  tls_failed: 'The encrypted connection failed (certificate or TLS version).',
  starttls_missing: 'The server does not offer STARTTLS on this port.',
  authentication_refused: 'The user name or password was refused.',
  sender_refused: 'The sender address was refused.',
  recipient_refused: 'The recipient address was refused.',
  message_refused: 'The server refused the message.',
  greeting_failed: 'The server did not answer like an SMTP server.',
  host_unknown: 'The host name is unknown.',
  address_refused: 'This address is not allowed (the server itself or a local address).',
  port_refused: 'This port is not allowed.',
  email_off: 'E-mail was turned off.',
  password_unreadable: 'The stored password cannot be read; enter it again.',
};

export function failureText(code: string | null): string {
  return code ? FAILURES[code] ?? code : '';
}

const REASONS = { alert_opened: 'New alerts', alert_escalated: 'Escalation', test: 'Test' } as const;

/**
 * The organization's SMTP server for alert e-mails (map 12.7, D-225): always encrypted, the password is written
 * but never shown again; a test e-mail goes to the user's own address; the last e-mails with their state.
 */
export function EmailSettingsCard() {
  const toast = useToast();
  const settings = useLoad((signal) => api.emailSettings(signal), []);
  const messages = useLoad((signal) => api.emailMessages(signal), []);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [password, setPassword] = useState('');
  const [removePassword, setRemovePassword] = useState(false);
  const [draft, setDraft] = useState<EmailSettings | null>(null);

  if (settings.error) {
    return (
      <Card as="section" aria-labelledby="email-title" className="mt-5">
        <h2 id="email-title">E-mail server</h2>
        <FormError>{describeError(settings.error)}</FormError>
      </Card>
    );
  }
  const s = settings.data;
  if (!s) return null;
  const v = draft ?? { ...s, host: s.host ?? '', fromAddress: s.fromAddress ?? '' };
  const set = (change: Partial<EmailSettings>) => setDraft({ ...v, ...change });

  async function save(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const saved = await api.changeEmailSettings({
        enabled: v.enabled, host: v.host ?? '', port: v.port, security: v.security,
        username: v.username ? v.username : null,
        password: removePassword ? '' : password ? password : null,
        fromAddress: v.fromAddress ?? '', revision: s!.revision,
      });
      settings.replace(saved);
      setDraft(null);
      setPassword('');
      setRemovePassword(false);
      toast('success', 'E-mail server saved.');
    } catch (failure) {
      setError(failure instanceof ApiError && failure.code === 'old_revision'
        ? 'Someone else changed the e-mail server. Reload the page.'
        : failure instanceof ApiError && failure.code === 'invalid_value' && failure.field
          ? `Check the field: ${failure.field}.` : describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  async function test() {
    setBusy(true);
    try {
      const answer = await api.testEmail();
      if (answer.result === 'sent') toast('success', `Test e-mail sent to ${answer.recipient}.`);
      else toast('error', `Test e-mail failed: ${failureText(answer.failure)}`);
    } catch (failure) {
      toast('error', failure instanceof ApiError && failure.code === 'email_not_configured'
        ? 'Save the e-mail server first.' : describeError(failure));
    } finally {
      setBusy(false);
      messages.reload();
    }
  }

  return (
    <Card as="section" aria-labelledby="email-title" className="mt-5">
      <h2 id="email-title">E-mail server</h2>
      <p className="text-muted-foreground text-sm">
        Alert e-mails go through your organization&apos;s SMTP server, always encrypted. Each user turns e-mail on for
        their own account under &quot;My notifications&quot;; escalations go to the owners.
      </p>
      <form onSubmit={save} className="mt-3 grid gap-x-4 sm:grid-cols-2" aria-label="E-mail server">
        <label className="mb-4 flex items-center gap-2 text-sm sm:col-span-2">
          <Checkbox checked={v.enabled} disabled={busy} onChange={(e) => set({ enabled: e.target.checked })} />
          Send alert e-mails
        </label>
        <Field>
          <span>SMTP host</span>
          <Input value={v.host ?? ''} required maxLength={253} disabled={busy} placeholder="smtp.example.org"
            onChange={(e) => set({ host: e.target.value })} />
        </Field>
        <Field>
          <span>Port and encryption</span>
          <NativeSelect value={`${v.port}/${v.security}`} disabled={busy} onChange={(e) => {
            const [port, security] = e.target.value.split('/');
            set({ port: Number(port), security: security as EmailSettings['security'] });
          }}>
            <option value="587/starttls">587, STARTTLS</option>
            <option value="465/tls">465, TLS</option>
            <option value="25/starttls">25, STARTTLS</option>
            <option value="2525/starttls">2525, STARTTLS</option>
            <option value="2525/tls">2525, TLS</option>
          </NativeSelect>
        </Field>
        <Field>
          <span>User name (optional)</span>
          <Input value={v.username ?? ''} maxLength={200} disabled={busy} autoComplete="off"
            onChange={(e) => set({ username: e.target.value })} />
        </Field>
        <Field>
          <span>Password {s.passwordSet ? '(saved; leave empty to keep)' : '(optional)'}</span>
          <Input type="password" value={password} maxLength={200} disabled={busy || removePassword}
            autoComplete="new-password" onChange={(e) => setPassword(e.target.value)} />
          {s.passwordSet && (
            <span className="flex items-center gap-2 text-xs">
              <Checkbox checked={removePassword} disabled={busy}
                onChange={(e) => setRemovePassword(e.target.checked)} aria-label="Remove the saved password" />
              Remove the saved password
            </span>
          )}
        </Field>
        <Field className="sm:col-span-2">
          <span>Sender address</span>
          <Input type="email" value={v.fromAddress ?? ''} required maxLength={254} disabled={busy}
            placeholder="classguard@school.example" onChange={(e) => set({ fromAddress: e.target.value })} />
        </Field>
        <div className="flex flex-wrap gap-2 sm:col-span-2">
          <Button type="submit" disabled={busy}>Save e-mail server</Button>
          <Button type="button" variant="outline" disabled={busy || !s.configured} onClick={test}>
            Send a test e-mail to me
          </Button>
        </div>
        {error && <FormError className="mt-2 sm:col-span-2">{error}</FormError>}
      </form>
      <h3 className="mt-5 text-sm font-semibold">Recent e-mails</h3>
      {(messages.data?.items.length ?? 0) === 0 ? (
        <p className="text-muted-foreground text-sm">No e-mails in the last 30 days.</p>
      ) : (
        <Table wrapClassName="mt-2">
          <TableHeader>
            <TableRow>
              <TableHead scope="col">Time</TableHead>
              <TableHead scope="col">Kind</TableHead>
              <TableHead scope="col">To</TableHead>
              <TableHead scope="col">Subject</TableHead>
              <TableHead scope="col">State</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {messages.data!.items.map((m) => (
              <TableRow key={m.id}>
                <TableCell>{dateTime(m.createdAt)}</TableCell>
                <TableCell>{REASONS[m.reason]}</TableCell>
                <TableCell>{m.recipient}</TableCell>
                <TableCell>{m.subject}</TableCell>
                <TableCell>
                  <Badge variant={m.state === 'sent' ? 'success' : m.state === 'failed' ? 'danger' : 'neutral'}
                    title={failureText(m.failure) || undefined}>
                    {m.state === 'sent' ? 'Sent' : m.state === 'failed' ? 'Failed' : `Waiting (${m.attempts} tries)`}
                  </Badge>
                  {m.failure && <span className="text-muted-foreground ml-2 text-xs">{failureText(m.failure)}</span>}
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}
    </Card>
  );
}
