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
      <div className="page-head">
        <div>
          <h1 id="tokens-title">Enrollment tokens</h1>
          <p className="muted">
            A token permits one organization-owned device to enroll, once, within 24 hours. An agent redeems it on the
            server's agent address; the device then appears as pending. Creating a token does not enroll any device by
            itself.
          </p>
        </div>
      </div>

      {manage && created === null && <CreateForm onCreated={(tokens) => { setCreated(tokens); list.reload(); }} />}
      {created !== null && <Reveal tokens={created} onDone={() => setCreated(null)} />}

      <div className="toolbar">
        <label className="field">
          <span>State</span>
          <select value={state} onChange={(e) => onFilter(e.target.value)}>
            <option value="">All</option>
            <option value="open">Open</option>
            <option value="expired">Expired</option>
            <option value="used">Used</option>
            <option value="cancelled">Cancelled</option>
          </select>
        </label>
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
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th scope="col">Label</th>
                  <th scope="col">State</th>
                  <th scope="col">Created</th>
                  <th scope="col">Ends</th>
                  {manage && <th scope="col"><span className="sr-only">Actions</span></th>}
                </tr>
              </thead>
              <tbody>
                {list.data.items.map((t) => (
                  <tr key={t.id}>
                    <td>{t.label ?? <span className="muted">No label</span>}</td>
                    <td>
                      <span className={`badge badge-token-${t.state}`}>{STATE_LABELS[t.state]}</span>
                      {t.state === 'cancelled' && t.cancelledAt && (
                        <div className="muted small">
                          {dateTime(t.cancelledAt)}{t.cancelledByName ? ` by ${t.cancelledByName}` : ''}
                        </div>
                      )}
                      {t.state === 'used' && t.usedAt && <div className="muted small">{dateTime(t.usedAt)}</div>}
                      {t.state === 'used' && t.deviceId && (
                        <div className="small">
                          {readDevices ? (
                            <Link to={`/devices/${t.deviceId}`}
                              aria-label={`Device enrolled with token ${t.label ?? 'without label'}`}>
                              View device
                            </Link>
                          ) : (
                            <span className="muted">Enrolled a device</span>
                          )}
                        </div>
                      )}
                    </td>
                    <td>
                      {dateTime(t.createdAt)}
                      <div className="muted small">by {t.createdByName}</div>
                    </td>
                    <td>{dateTime(t.expiresAt)}</td>
                    {manage && (
                      <td>
                        {(t.state === 'open' || t.state === 'expired') && (
                          <button type="button" className="button button-small" onClick={() => setCancelling(t)}
                            aria-label={`Cancel token ${t.label ?? 'without label'} created ${dateTime(t.createdAt)}`}>
                            Cancel
                          </button>
                        )}
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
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
    <form className="card create" onSubmit={onSubmit} noValidate aria-label="Create enrollment tokens">
      <label className="field">
        <span>Number of tokens</span>
        <input name="count" inputMode="numeric" value={count} onChange={(e) => setCount(e.target.value)}
          aria-invalid={!!problem} aria-describedby={problem ? 'token-problem' : undefined} />
      </label>
      <label className="field grow">
        <span>Label (optional)</span>
        <input name="label" maxLength={100} value={label} onChange={(e) => setLabel(e.target.value)}
          placeholder="For example: Room 101" />
      </label>
      <button type="submit" className="button button-primary" disabled={busy}>
        {busy ? 'Creating…' : 'Create tokens'}
      </button>
      {problem && <p id="token-problem" className="form-error full" role="alert">{problem}</p>}
    </form>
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
    <section className="card reveal" aria-labelledby="reveal-title">
      <h2 id="reveal-title">{tokens.length === 1 ? 'New enrollment token' : `${tokens.length} new enrollment tokens`}</h2>
      <p className="notice notice-warning" role="alert">
        Copy {tokens.length === 1 ? 'this token' : 'these tokens'} now. {tokens.length === 1 ? 'It is' : 'They are'} shown
        only this once and cannot be viewed again; ClassGuard stores only a fingerprint. Treat each token like a
        password: whoever has it can enroll one device into this organization until it ends or is cancelled.
      </p>
      <ul className="token-list">
        {tokens.map((t, index) => (
          <li key={t.id}>
            <code className="token-value" aria-label={`Token ${index + 1}`}>{t.token}</code>
            <span className="muted small">ends {dateTime(t.expiresAt)}</span>
            <button type="button" className="button button-small" onClick={() => copy(t.id, t.token)}>
              {copied.has(t.id) ? 'Copied' : `Copy token ${index + 1}`}
            </button>
          </li>
        ))}
      </ul>
      <div className="dialog-actions">
        {tokens.length > 1 && (
          <button type="button" className="button" onClick={() => copy('all', tokens.map((t) => t.token).join('\n'))}>
            {copied.has('all') ? 'All copied' : 'Copy all'}
          </button>
        )}
        <button type="button" className="button button-primary" onClick={onDone}>
          I have copied {tokens.length === 1 ? 'it' : 'them'}; hide
        </button>
      </div>
    </section>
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
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="dialog-actions">
        <button type="button" className="button" onClick={onClose} disabled={busy} data-autofocus>Keep token</button>
        <button type="button" className="button button-danger" onClick={onCancel} disabled={busy}>
          {busy ? 'Cancelling…' : 'Cancel token'}
        </button>
      </div>
    </Dialog>
  );
}
