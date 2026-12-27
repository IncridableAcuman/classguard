import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { CreatedEnrollmentToken, EnrollmentToken, EnrollmentTokenState } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { Pager } from '../components/Pager';
import { Dialog } from '../components/Dialog';
import { useToast } from '../components/Toasts';
import { dateTime } from '../format';
import { Alert, FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { NativeSelect } from '../components/ui/native-select';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { Badge } from '../components/ui/badge';
import { L, t } from '../i18n';

const STATE_TONE: Record<EnrollmentTokenState, 'success' | 'neutral' | 'info' | 'danger'> = {
  open: 'success',
  expired: 'neutral',
  used: 'info',
  cancelled: 'danger',
};

const STATE_LABELS: Record<EnrollmentTokenState, string> = {
  open: L('Open'),
  expired: L('Expired'),
  used: L('Used'),
  cancelled: L('Cancelled'),
};

const NONE_IN_STATE: Record<EnrollmentTokenState, string> = {
  open: L('No open tokens'),
  expired: L('No expired tokens'),
  used: L('No used tokens'),
  cancelled: L('No cancelled tokens'),
};

/** Same rules as the server (FR-DEV-001): a whole number from 1 to 50. */
export function countProblem(value: string): string | null {
  if (!/^\d{1,2}$/.test(value.trim())) return t('Enter a whole number from 1 to 50.');
  const count = Number(value.trim());
  return count >= 1 && count <= 50 ? null : t('Enter a whole number from 1 to 50.');
}

/** Same rules as the server: optional, at most 100 characters, no control characters. */
export function labelProblem(value: string): string | null {
  const trimmed = value.trim();
  if (trimmed.length > 100) return t('The label can have at most 100 characters.');
  // eslint-disable-next-line no-control-regex
  if (/[\u0000-\u001f\u007f-\u009f]/.test(trimmed)) return t('The label cannot contain control characters.');
  return null;
}

/**
 * Enrollment tokens (FR-DEV-001, M4-0, M4-1). A token permits one device to enroll once within 24 hours; an agent
 * redeems it on the server's agent address (FR-DEV-002). A used token links to the device it created. New token
 * values are kept only in this component's memory and are gone when it is left.
 */
export function EnrollmentTokensPage() {
  const { can } = useAuth();
  const [state, setState] = useState<EnrollmentTokenState | ''>('');
  const [cursors, setCursors] = useState<(string | undefined)[]>([undefined]);
  const cursor = cursors[cursors.length - 1];
  const list = useLoad((signal) => api.enrollmentTokens(state || undefined, cursor, signal), [state, cursor]);
  const [created, setCreated] = useState<CreatedEnrollmentToken[] | null>(null);
  const [cancelling, setCancelling] = useState<EnrollmentToken | null>(null);
  const manage = can('device.enroll');
  const readDevices = can('device.read');

  function onFilter(value: string) {
    setState(value as EnrollmentTokenState | '');
    setCursors([undefined]);
  }

  return (
    <section aria-labelledby="tokens-title">
      <PageHeader>
        <div>
          <h1 id="tokens-title">{t('Enrollment tokens')}</h1>
          <p className="text-muted-foreground">
            {t("A token permits one organization-owned device to enroll, once, within 24 hours. An agent redeems it on the server's agent address; the device then appears as pending. Creating a token does not enroll any device by itself.")}
          </p>
        </div>
      </PageHeader>

      {manage && created === null && <CreateForm onCreated={(tokens) => { setCreated(tokens); list.reload(); }} />}
      {created !== null && <Reveal tokens={created} onDone={() => setCreated(null)} />}

      <div className="mb-4 flex flex-wrap items-center gap-2 rounded-xl border bg-card/60 p-2 shadow-xs [&>label]:mb-0">
        <Field>
          <span>{t('State')}</span>
          <NativeSelect value={state} onChange={(e) => onFilter(e.target.value)}>
            <option value="">{t('All')}</option>
            <option value="open">{t('Open')}</option>
            <option value="expired">{t('Expired')}</option>
            <option value="used">{t('Used')}</option>
            <option value="cancelled">{t('Cancelled')}</option>
          </NativeSelect>
        </Field>
      </div>

      {list.loading && !list.data ? (
        <Loading label={t('Loading enrollment tokens')} />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : list.data && list.data.items.length === 0 ? (
        <EmptyState title={state ? t(NONE_IN_STATE[state]) : t('No enrollment tokens yet')}>
          {state ? t('Choose another state.') : t('Tokens you create appear here with their state; their values never do.')}
        </EmptyState>
      ) : list.data ? (
        <>
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead scope="col">{t('Label')}</TableHead>
                <TableHead scope="col">{t('State')}</TableHead>
                <TableHead scope="col">{t('Created')}</TableHead>
                <TableHead scope="col">{t('Ends')}</TableHead>
                {manage && <TableHead scope="col"><span className="sr-only">{t('Actions')}</span></TableHead>}
              </TableRow>
            </TableHeader>
            <TableBody>
              {list.data.items.map((tok) => (
                <TableRow key={tok.id}>
                  <TableCell>{tok.label ?? <span className="text-muted-foreground">{t('No label')}</span>}</TableCell>
                  <TableCell>
                    <Badge variant={STATE_TONE[tok.state]}>{t(STATE_LABELS[tok.state])}</Badge>
                    {tok.state === 'cancelled' && tok.cancelledAt && (
                      <div className="text-muted-foreground text-xs">
                        {dateTime(tok.cancelledAt)}{tok.cancelledByName ? ` ${t('by {name}', { name: tok.cancelledByName })}` : ''}
                      </div>
                    )}
                    {tok.state === 'used' && tok.usedAt && <div className="text-muted-foreground text-xs">{dateTime(tok.usedAt)}</div>}
                    {tok.state === 'used' && tok.deviceId && (
                      <div className="text-xs">
                        {readDevices ? (
                          <Link to={`/devices/${tok.deviceId}`}
                            aria-label={t('Device enrolled with token {label}', { label: tok.label ?? t('without label') })}>
                            {t('View device')}
                          </Link>
                        ) : (
                          <span className="text-muted-foreground">{t('Enrolled a device')}</span>
                        )}
                      </div>
                    )}
                  </TableCell>
                  <TableCell>
                    {dateTime(tok.createdAt)}
                    <div className="text-muted-foreground text-xs">{t('by {name}', { name: tok.createdByName })}</div>
                  </TableCell>
                  <TableCell>{dateTime(tok.expiresAt)}</TableCell>
                  {manage && (
                    <TableCell>
                      {(tok.state === 'open' || tok.state === 'expired') && (
                        <Button variant="outline" size="sm" onClick={() => setCancelling(tok)}
                          aria-label={t('Cancel token {label} created {time}', {
                            label: tok.label ?? t('without label'), time: dateTime(tok.createdAt),
                          })}>
                          {t('Cancel')}
                        </Button>
                      )}
                    </TableCell>
                  )}
                </TableRow>
              ))}
            </TableBody>
        </Table>
          <Pager page={cursors.length} hasPrevious={cursors.length > 1} hasNext={!!list.data.nextCursor}
            onPrevious={() => setCursors((c) => c.slice(0, -1))}
            onNext={() => setCursors((c) => [...c, list.data?.nextCursor ?? undefined])} />
        </>
      ) : null}

      {cancelling && (
        <CancelDialog token={cancelling} onClose={() => setCancelling(null)} onDone={list.reload} />
      )}
    </section>
  );
}

function CreateForm({ onCreated }: { onCreated: (tokens: CreatedEnrollmentToken[]) => void }) {
  const [count, setCount] = useState('1');
  const [label, setLabel] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const issue = countProblem(count) ?? labelProblem(label);
    setProblem(issue);
    if (issue) return;
    setBusy(true);
    try {
      const answer = await api.createEnrollmentTokens(Number(count.trim()), label.trim() || null);
      onCreated(answer.tokens);
    } catch (failure) {
      setProblem(
        failure instanceof ApiError && failure.code === 'state_conflict' && failure.field === 'count'
          ? `${failure.message} ${t('Cancel unused tokens or create fewer.')}`
          : describeError(failure),
      );
      setBusy(false);
    }
  }

  return (
    <Card as="form" className="mb-5 flex flex-wrap items-end gap-3 [&>label]:mb-0" onSubmit={onSubmit} noValidate aria-label={t('Create enrollment tokens')}>
      <Field>
        <span>{t('Number of tokens')}</span>
        <Input name="count" inputMode="numeric" value={count} onChange={(e) => setCount(e.target.value)}
          aria-invalid={!!problem} aria-describedby={problem ? 'token-problem' : undefined} />
      </Field>
      <Field className="min-w-56 flex-1">
        <span>{t('Label (optional)')}</span>
        <Input name="label" maxLength={100} value={label} onChange={(e) => setLabel(e.target.value)}
          placeholder={t('For example: Room 101')} />
      </Field>
      <Button type="submit" disabled={busy}>
        {busy ? t('Creating…') : t('Create tokens')}
      </Button>
      {problem && <FormError className="basis-full" id="token-problem">{problem}</FormError>}
    </Card>
  );
}

/** Shows the new values once. Leaving this view (or the page) discards them; the server cannot show them again. */
function Reveal({ tokens, onDone }: { tokens: CreatedEnrollmentToken[]; onDone: () => void }) {
  const toast = useToast();
  const [copied, setCopied] = useState<Set<string>>(new Set());

  async function copy(id: string, text: string) {
    try {
      await navigator.clipboard.writeText(text);
      setCopied((c) => new Set(c).add(id));
      toast('success', t('Copied to the clipboard.'));
    } catch {
      toast('error', t('Copying failed. Select the token and copy it by hand.'));
    }
  }

  return (
    <Card as="section" className="border-warning/40 ring-4 ring-warning/10" aria-labelledby="reveal-title">
      <h2 id="reveal-title">{tokens.length === 1 ? t('New enrollment token') : t('{count} new enrollment tokens', { count: tokens.length })}</h2>
      <Alert as="p" variant="warning" role="alert">
        {tokens.length === 1
          ? t('Copy this token now. It is shown only this once and cannot be viewed again; ClassGuard stores only a fingerprint. Treat each token like a password: whoever has it can enroll one device into this organization until it ends or is cancelled.')
          : t('Copy these tokens now. They are shown only this once and cannot be viewed again; ClassGuard stores only a fingerprint. Treat each token like a password: whoever has it can enroll one device into this organization until it ends or is cancelled.')}
      </Alert>
      <ul className="my-4 grid list-none gap-2 p-0">
        {tokens.map((tok, index) => (
          <li key={tok.id} className="flex flex-wrap items-center gap-2.5 rounded-lg border bg-muted/40 p-2">
            <code className="rounded-md border bg-card px-3 py-1.5 font-mono text-sm break-all select-all" aria-label={t('Token {n}', { n: index + 1 })}>{tok.token}</code>
            <span className="text-muted-foreground text-xs">{t('ends {time}', { time: dateTime(tok.expiresAt) })}</span>
            <Button variant="outline" size="sm" onClick={() => copy(tok.id, tok.token)}>
              {copied.has(tok.id) ? t('Copied') : t('Copy token {n}', { n: index + 1 })}
            </Button>
          </li>
        ))}
      </ul>
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        {tokens.length > 1 && (
          <Button variant="outline" onClick={() => copy('all', tokens.map((tok) => tok.token).join('\n'))}>
            {copied.has('all') ? t('All copied') : t('Copy all')}
          </Button>
        )}
        <Button onClick={onDone}>
          {tokens.length === 1 ? t('I have copied it; hide') : t('I have copied them; hide')}
        </Button>
      </div>
    </Card>
  );
}

function CancelDialog({ token, onClose, onDone }: { token: EnrollmentToken; onClose: () => void; onDone: () => void }) {
  const toast = useToast();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // One sentence for the translation; the label is shown in bold where {label} stands.
  const [before, after = ''] = t(
    'Cancel the token {label} created {time}? It can never be used afterwards. This cannot be undone.',
    { time: dateTime(token.createdAt) },
  ).split('{label}');

  async function onCancel() {
    setBusy(true);
    setError(null);
    try {
      await api.cancelEnrollmentToken(token.id);
      toast('success', t('Token cancelled. It can no longer be used.'));
      onDone();
      onClose();
    } catch (failure) {
      setError(
        failure instanceof ApiError && failure.code === 'state_conflict' && failure.field === 'used'
          ? t('This token was already used and cannot be cancelled.')
          : describeError(failure),
      );
      setBusy(false);
      onDone();
    }
  }

  return (
    <Dialog title={t('Cancel enrollment token')} onClose={onClose} busy={busy}>
      <p>
        {before}<strong>{token.label ?? t('without label')}</strong>{after}
      </p>
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy} data-autofocus>{t('Keep token')}</Button>
        <Button variant="destructive" onClick={onCancel} disabled={busy}>
          {busy ? t('Cancelling…') : t('Cancel token')}
        </Button>
      </div>
    </Dialog>
  );
}
