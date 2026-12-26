import { useState, type FormEvent } from 'react';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { CreatedRoomEnrollmentCode, RoomEnrollmentCode, RoomEnrollmentCodeState } from '../api/types';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { Dialog } from '../components/Dialog';
import { useToast } from '../components/Toasts';
import { dateTime } from '../format';
import { Alert, FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card, CardHeader } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { labelProblem } from './EnrollmentTokensPage';

const STATE_TONE: Record<RoomEnrollmentCodeState, 'success' | 'neutral' | 'info' | 'danger'> = {
  open: 'success',
  expired: 'neutral',
  used_up: 'info',
  cancelled: 'danger',
};

const STATE_LABELS: Record<RoomEnrollmentCodeState, string> = {
  open: 'Open',
  expired: 'Expired',
  used_up: 'All uses taken',
  cancelled: 'Cancelled',
};

/** Same rules as the server (D-176): a whole number from 1 to 500. */
export function usesProblem(value: string): string | null {
  const trimmed = value.trim();
  if (!/^\d{1,3}$/.test(trimmed)) return 'Enter a whole number from 1 to 500.';
  const uses = Number(trimmed);
  return uses >= 1 && uses <= 500 ? null : 'Enter a whole number from 1 to 500.';
}

/**
 * Installation codes of one room (classroom track C-7, D-176). A code lets up to N computers enroll within 7 days;
 * each one lands in this room. The value is shown once, right after creation, and is kept only in this component's
 * memory.
 */
export function RoomEnrollmentCodesSection({ roomId, roomName, onUsed }: {
  roomId: string;
  roomName: string;
  onUsed?: () => void;
}) {
  const list = useLoad((signal) => api.roomEnrollmentCodes(roomId, signal), [roomId]);
  const [created, setCreated] = useState<CreatedRoomEnrollmentCode | null>(null);
  const [cancelling, setCancelling] = useState<RoomEnrollmentCode | null>(null);
  const [creating, setCreating] = useState(false);
  const items = list.data?.items ?? [];

  return (
    <Card as="section" className="mt-5" aria-labelledby="room-codes-title">
      <CardHeader>
        <div>
          <h2 id="room-codes-title">Installation codes</h2>
          <p className="text-muted-foreground text-sm">
            Install the agent on the computers of {roomName} with one code: each computer that enrolls with it lands
            in this room. A code works for up to the chosen number of computers within 7 days.
          </p>
        </div>
        {created === null && !creating && (
          <Button onClick={() => setCreating(true)}>New code…</Button>
        )}
      </CardHeader>

      {creating && created === null && (
        <CreateForm roomId={roomId} onCancel={() => setCreating(false)}
          onCreated={(code) => { setCreated(code); setCreating(false); list.reload(); }} />
      )}
      {created !== null && <Reveal code={created} onDone={() => { setCreated(null); list.reload(); onUsed?.(); }} />}

      {list.loading && !list.data ? (
        <Loading label="Loading installation codes" />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : items.length === 0 ? (
        <EmptyState title="No installation codes yet">
          Codes you create appear here with their uses; their values never do.
        </EmptyState>
      ) : (
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead scope="col">Label</TableHead>
              <TableHead scope="col">State</TableHead>
              <TableHead scope="col">Computers enrolled</TableHead>
              <TableHead scope="col">Created</TableHead>
              <TableHead scope="col">Ends</TableHead>
              <TableHead scope="col"><span className="sr-only">Actions</span></TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {items.map((c) => (
              <TableRow key={c.id}>
                <TableCell>{c.label ?? <span className="text-muted-foreground">No label</span>}</TableCell>
                <TableCell>
                  <Badge variant={STATE_TONE[c.state]}>{STATE_LABELS[c.state]}</Badge>
                  {c.state === 'cancelled' && c.cancelledAt && (
                    <div className="text-muted-foreground text-xs">
                      {dateTime(c.cancelledAt)}{c.cancelledByName ? ` by ${c.cancelledByName}` : ''}
                    </div>
                  )}
                </TableCell>
                <TableCell>
                  {c.useCount} of {c.maxUses}
                  {c.lastUsedAt && <div className="text-muted-foreground text-xs">last {dateTime(c.lastUsedAt)}</div>}
                </TableCell>
                <TableCell>
                  {dateTime(c.createdAt)}
                  <div className="text-muted-foreground text-xs">by {c.createdByName}</div>
                </TableCell>
                <TableCell>{dateTime(c.expiresAt)}</TableCell>
                <TableCell>
                  {c.state !== 'cancelled' && (
                    <Button variant="outline" size="sm" onClick={() => setCancelling(c)}
                      aria-label={`Cancel code ${c.label ?? 'without label'} created ${dateTime(c.createdAt)}`}>
                      Cancel
                    </Button>
                  )}
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}

      {cancelling && (
        <CancelDialog code={cancelling} onClose={() => setCancelling(null)} onDone={list.reload} />
      )}
    </Card>
  );
}

function CreateForm({ roomId, onCreated, onCancel }: {
  roomId: string;
  onCreated: (code: CreatedRoomEnrollmentCode) => void;
  onCancel: () => void;
}) {
  const [uses, setUses] = useState('50');
  const [label, setLabel] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const issue = usesProblem(uses) ?? labelProblem(label);
    setProblem(issue);
    if (issue) return;
    setBusy(true);
    try {
      onCreated(await api.createRoomEnrollmentCode(roomId, Number(uses.trim()), label.trim() || null));
    } catch (failure) {
      setProblem(
        failure instanceof ApiError && failure.code === 'state_conflict' && failure.field === 'count'
          ? `${failure.message} Cancel codes that are no longer needed.`
          : describeError(failure),
      );
      setBusy(false);
    }
  }

  return (
    <form className="mb-4 flex flex-wrap items-end gap-3 rounded-lg border bg-muted/30 p-3 [&>label]:mb-0"
      onSubmit={onSubmit} noValidate aria-label="Create an installation code">
      <Field>
        <span>Number of computers</span>
        <Input name="maxUses" inputMode="numeric" value={uses} onChange={(e) => setUses(e.target.value)}
          aria-invalid={!!problem} aria-describedby={problem ? 'code-problem' : undefined} />
      </Field>
      <Field className="min-w-56 flex-1">
        <span>Label (optional)</span>
        <Input name="label" maxLength={100} value={label} onChange={(e) => setLabel(e.target.value)}
          placeholder="For example: September installation" />
      </Field>
      <Button variant="outline" type="button" onClick={onCancel} disabled={busy}>Back</Button>
      <Button type="submit" disabled={busy}>{busy ? 'Creating…' : 'Create code'}</Button>
      {problem && <FormError className="basis-full" id="code-problem">{problem}</FormError>}
    </form>
  );
}

/** Shows the new value once, with the command that enrolls a computer with it. */
function Reveal({ code, onDone }: { code: CreatedRoomEnrollmentCode; onDone: () => void }) {
  const toast = useToast();
  const [copied, setCopied] = useState<string | null>(null);
  const command = `classguard-agent.exe enroll -server <agent server name> -ca <certificate authority file> -room-code ${code.code}`;

  async function copy(what: string, text: string) {
    try {
      await navigator.clipboard.writeText(text);
      setCopied(what);
      toast('success', 'Copied to the clipboard.');
    } catch {
      toast('error', 'Copying failed. Select the text and copy it by hand.');
    }
  }

  return (
    <section className="mb-4 rounded-lg border border-warning/40 p-3 ring-4 ring-warning/10" aria-labelledby="code-reveal-title">
      <h3 id="code-reveal-title">New installation code</h3>
      <Alert as="p" variant="warning" role="alert">
        Copy this code now. It is shown only this once; ClassGuard stores only a fingerprint. Whoever has it can enroll
        up to {code.maxUses} {code.maxUses === 1 ? 'computer' : 'computers'} into this room until{' '}
        {dateTime(code.expiresAt)} or until you cancel it.
      </Alert>
      <div className="my-3 flex flex-wrap items-center gap-2.5">
        <code className="rounded-md border bg-card px-3 py-1.5 font-mono text-base tracking-wide select-all"
          aria-label="Installation code">{code.code}</code>
        <Button variant="outline" size="sm" onClick={() => copy('code', code.code)}>
          {copied === 'code' ? 'Copied' : 'Copy code'}
        </Button>
      </div>
      <p className="text-muted-foreground text-sm">On each computer, as an administrator:</p>
      <div className="my-2 flex flex-wrap items-center gap-2.5">
        <code className="rounded-md border bg-muted/40 px-3 py-1.5 font-mono text-xs break-all select-all"
          aria-label="Enrollment command">{command}</code>
        <Button variant="outline" size="sm" onClick={() => copy('command', command)}>
          {copied === 'command' ? 'Copied' : 'Copy command'}
        </Button>
      </div>
      <div className="mt-4 flex justify-end">
        <Button onClick={onDone}>I have copied it; hide</Button>
      </div>
    </section>
  );
}

function CancelDialog({ code, onClose, onDone }: { code: RoomEnrollmentCode; onClose: () => void; onDone: () => void }) {
  const toast = useToast();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function onCancel() {
    setBusy(true);
    setError(null);
    try {
      await api.cancelRoomEnrollmentCode(code.id);
      toast('success', 'Code cancelled. No more computers can enroll with it.');
      onDone();
      onClose();
    } catch (failure) {
      setError(describeError(failure));
      setBusy(false);
      onDone();
    }
  }

  return (
    <Dialog title="Cancel installation code" onClose={onClose} busy={busy}>
      <p>
        Cancel the code <strong>{code.label ?? 'without label'}</strong> created {dateTime(code.createdAt)}? No more
        computers can enroll with it; the {code.useCount} already enrolled stay. This cannot be undone.
      </p>
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy} data-autofocus>Keep code</Button>
        <Button variant="destructive" onClick={onCancel} disabled={busy}>
          {busy ? 'Cancelling…' : 'Cancel code'}
        </Button>
      </div>
    </Dialog>
  );
}
