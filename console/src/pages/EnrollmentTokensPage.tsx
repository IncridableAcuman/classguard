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

const STATE_TONE: Record<EnrollmentTokenState, 'success' | 'neutral' | 'info' | 'danger'> = {
  open: 'success',
  expired: 'neutral',
  used: 'info',
  cancelled: 'danger',
};

const STATE_LABELS: Record<EnrollmentTokenState, string> = {
  open: 'Open',
  expired: 'Expired',
  used: 'Used',
  cancelled: 'Cancelled',
};

/** Same rules as the server (FR-DEV-001): a whole number from 1 to 50. */
export function countProblem(value: string): string | null {
  if (!/^\d{1,2}$/.test(value.trim())) return 'Enter a whole number from 1 to 50.';
  const count = Number(value.trim());
  return count >= 1 && count <= 50 ? null : 'Enter a whole number from 1 to 50.';
}

/** Same rules as the server: optional, at most 100 characters, no control characters. */
export function labelProblem(value: string): string | null {
  const trimmed = value.trim();
  if (trimmed.length > 100) return 'The label can have at most 100 characters.';
  // eslint-disable-next-line no-control-regex
  if (/[\u0000-\u001f\u007f-\u009f]/.test(trimmed)) return 'The label cannot contain control characters.';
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
          <h1 id="tokens-title">Enrollment tokens</h1>
          <p className="text-muted-foreground">
            A token permits one organization-owned device to enroll, once, within 24 hours. An agent redeems it on the
            server's agent address; the device then appears as pending. Creating a token does not enroll any device by
            itself.
          </p>
        </div>
      </PageHeader>

      {manage && created === null && <CreateForm onCreated={(tokens) => { setCreated(tokens); list.reload(); }} />}
      {created !== null && <Reveal tokens={created} onDone={() => setCreated(null)} />}

      <div className="mb-4 flex flex-wrap items-center gap-2 rounded-xl border bg-card/60 p-2 shadow-xs [&>label]:mb-0">
        <Field>
          <span>State</span>
          <NativeSelect value={state} onChange={(e) => onFilter(e.target.value)}>
            <option value="">All</option>
            <option value="open">Open</option>
            <option value="expired">Expired</option>
            <option value="used">Used</option>
            <option value="cancelled">Cancelled</option>
          </NativeSelect>
        </Field>
      </div>

      {list.loading && !list.data ? (
        <Loading label="Loading enrollment tokens" />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : list.data && list.data.items.length === 0 ? (
        <EmptyState title={state ? `No ${STATE_LABELS[state].toLowerCase()} tokens` : 'No enrollment tokens yet'}>
          {state ? 'Choose another state.' : 'Tokens you create appear here with their state; their values never do.'}
        </EmptyState>
      ) : list.data ? (
        <>
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead scope="col">Label</TableHead>
                <TableHead scope="col">State</TableHead>
                <TableHead scope="col">Created</TableHead>
                <TableHead scope="col">Ends</TableHead>
                {manage && <TableHead scope="col"><span className="sr-only">Actions</span></TableHead>}
              </TableRow>
            </TableHeader>
            <TableBody>
              {list.data.items.map((t) => (
                <TableRow key={t.id}>
                  <TableCell>{t.label ?? <span className="text-muted-foreground">No label</span>}</TableCell>
                  <TableCell>
                    <Badge variant={STATE_TONE[t.state]}>{STATE_LABELS[t.state]}</Badge>
                    {t.state === 'cancelled' && t.cancelledAt && (
                      <div className="text-muted-foreground text-xs">
                        {dateTime(t.cancelledAt)}{t.cancelledByName ? ` by ${t.cancelledByName}` : ''}
                      </div>
                    )}
                    {t.state === 'used' && t.usedAt && <div className="text-muted-foreground text-xs">{dateTime(t.usedAt)}</div>}
                    {t.state === 'used' && t.deviceId && (
                      <div className="text-xs">
                        {readDevices ? (
                          <Link to={`/devices/${t.deviceId}`}
                            aria-label={`Device enrolled with token ${t.label ?? 'without label'}`}>
                            View device
                          </Link>
                        ) : (
                          <span className="text-muted-foreground">Enrolled a device</span>
                        )}
                      </div>
                    )}
                  </TableCell>
                  <TableCell>
                    {dateTime(t.createdAt)}
                    <div className="text-muted-foreground text-xs">by {t.createdByName}</div>
                  </TableCell>
                  <TableCell>{dateTime(t.expiresAt)}</TableCell>
                  {manage && (
                    <TableCell>
                      {(t.state === 'open' || t.state === 'expired') && (
                        <Button variant="outline" size="sm" onClick={() => setCancelling(t)}
                          aria-label={`Cancel token ${t.label ?? 'without label'} created ${dateTime(t.createdAt)}`}>
                          Cancel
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
          ? `${failure.message} Cancel unused tokens or create fewer.`
          : describeError(failure),
      );
      setBusy(false);
    }
  }

  return (
    <Card as="form" className="mb-5 flex flex-wrap items-end gap-3 [&>label]:mb-0" onSubmit={onSubmit} noValidate aria-label="Create enrollment tokens">
      <Field>
        <span>Number of tokens</span>
        <Input name="count" inputMode="numeric" value={count} onChange={(e) => setCount(e.target.value)}
          aria-invalid={!!problem} aria-describedby={problem ? 'token-problem' : undefined} />
      </Field>
      <Field className="min-w-56 flex-1">
        <span>Label (optional)</span>
        <Input name="label" maxLength={100} value={label} onChange={(e) => setLabel(e.target.value)}
          placeholder="For example: Room 101" />
      </Field>
      <Button type="submit" disabled={busy}>
        {busy ? 'Creating…' : 'Create tokens'}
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
      toast('success', 'Copied to the clipboard.');
    } catch {
      toast('error', 'Copying failed. Select the token and copy it by hand.');
    }
  }

  return (
    <Card as="section" className="border-warning/40 ring-4 ring-warning/10" aria-labelledby="reveal-title">
      <h2 id="reveal-title">{tokens.length === 1 ? 'New enrollment token' : `${tokens.length} new enrollment tokens`}</h2>
      <Alert as="p" variant="warning" role="alert">
        Copy {tokens.length === 1 ? 'this token' : 'these tokens'} now. {tokens.length === 1 ? 'It is' : 'They are'} shown
        only this once and cannot be viewed again; ClassGuard stores only a fingerprint. Treat each token like a
        password: whoever has it can enroll one device into this organization until it ends or is cancelled.
      </Alert>
      <ul className="my-4 grid list-none gap-2 p-0">
        {tokens.map((t, index) => (
          <li key={t.id} className="flex flex-wrap items-center gap-2.5 rounded-lg border bg-muted/40 p-2">
            <code className="rounded-md border bg-card px-3 py-1.5 font-mono text-sm break-all select-all" aria-label={`Token ${index + 1}`}>{t.token}</code>
            <span className="text-muted-foreground text-xs">ends {dateTime(t.expiresAt)}</span>
            <Button variant="outline" size="sm" onClick={() => copy(t.id, t.token)}>
              {copied.has(t.id) ? 'Copied' : `Copy token ${index + 1}`}
            </Button>
          </li>
        ))}
      </ul>
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        {tokens.length > 1 && (
          <Button variant="outline" onClick={() => copy('all', tokens.map((t) => t.token).join('\n'))}>
            {copied.has('all') ? 'All copied' : 'Copy all'}
          </Button>
        )}
        <Button onClick={onDone}>
          I have copied {tokens.length === 1 ? 'it' : 'them'}; hide
        </Button>
      </div>
    </Card>
  );
}

function CancelDialog({ token, onClose, onDone }: { token: EnrollmentToken; onClose: () => void; onDone: () => void }) {
  const toast = useToast();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function onCancel() {
    setBusy(true);
    setError(null);
    try {
      await api.cancelEnrollmentToken(token.id);
      toast('success', 'Token cancelled. It can no longer be used.');
      onDone();
      onClose();
    } catch (failure) {
      setError(
        failure instanceof ApiError && failure.code === 'state_conflict' && failure.field === 'used'
          ? 'This token was already used and cannot be cancelled.'
          : describeError(failure),
      );
      setBusy(false);
      onDone();
    }
  }

  return (
    <Dialog title="Cancel enrollment token" onClose={onClose} busy={busy}>
      <p>
        Cancel the token <strong>{token.label ?? 'without label'}</strong> created {dateTime(token.createdAt)}? It can
        never be used afterwards. This cannot be undone.
      </p>
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy} data-autofocus>Keep token</Button>
        <Button variant="destructive" onClick={onCancel} disabled={busy}>
          {busy ? 'Cancelling…' : 'Cancel token'}
        </Button>
      </div>
    </Dialog>
  );
}
