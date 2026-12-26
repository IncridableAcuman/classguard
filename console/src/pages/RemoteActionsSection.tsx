import { useState } from 'react';
import {
  COMMAND_LABEL,
  KIND_CONSEQUENCE,
  KIND_LABEL,
  tasksApi,
  type DeviceTask,
  type RoomTaskKind,
  type TaskKind,
  type TaskState,
} from '../api/deviceTasks';
import { describeError } from '../api/client';
import { Dialog } from '../components/Dialog';
import { useLoad } from '../components/useLoad';
import { useToast } from '../components/Toasts';
import { ErrorState, Loading } from '../components/States';
import { dateTime } from '../format';
import { Alert, FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card, CardHeader } from '../components/ui/card';
import { NativeSelect } from '../components/ui/native-select';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

const STATE_BADGE: Record<TaskState, { label: string; variant: 'neutral' | 'info' | 'success' | 'warning' | 'danger' }> = {
  waiting: { label: 'Waiting for the agent', variant: 'neutral' },
  delivered: { label: 'Running', variant: 'info' },
  succeeded: { label: 'Done', variant: 'success' },
  failed: { label: 'Failed', variant: 'danger' },
  cancelled: { label: 'Cancelled', variant: 'neutral' },
  expired: { label: 'Expired', variant: 'warning' },
};

const POWER: TaskKind[] = ['lock', 'sign_out', 'restart', 'shutdown'];
const DESTRUCTIVE = new Set<TaskKind>(['sign_out', 'restart', 'shutdown']);

function actionName(kind: TaskKind, command: string | null) {
  return kind === 'command' && command ? COMMAND_LABEL[command] ?? command : KIND_LABEL[kind];
}

/**
 * Remote actions of one device (map 11.1 to 11.4, 11.6, 11.11; D-200, D-201): lock, sign out, restart and shut down
 * with a warning to the user, read-only diagnostics, and the fixed command catalog. Sending needs device.manage and a
 * fresh second-factor verification, which the console asks for when the server requires it. The agent fetches a task
 * within about 20 seconds; one that no agent fetched within 15 minutes expires.
 */
export function RemoteActionsSection({ deviceId, deviceName, active, manage }: {
  deviceId: string;
  deviceName: string;
  active: boolean;
  manage: boolean;
}) {
  const load = useLoad((signal) => tasksApi.list(deviceId, signal), [deviceId]);
  const [confirm, setConfirm] = useState<{ kind: TaskKind; command?: string } | null>(null);
  const [command, setCommand] = useState('');
  const [open, setOpen] = useState<string | null>(null);
  const [cancelError, setCancelError] = useState<string | null>(null);
  const catalog = load.data?.catalog ?? [];
  const items = load.data?.items ?? [];

  async function cancel(task: DeviceTask) {
    setCancelError(null);
    try {
      await tasksApi.cancel(task.id);
      load.reload();
    } catch (e) {
      setCancelError(describeError(e));
      load.reload();
    }
  }

  return (
    <Card as="section" className="mt-5" aria-labelledby="remote-title">
      <CardHeader>
        <h2 id="remote-title">Remote actions</h2>
        <Button variant="outline" size="sm" onClick={load.reload} disabled={load.loading}>
          Refresh
        </Button>
      </CardHeader>
      {manage && (
        active ? (
          <div className="flex flex-col gap-3" data-testid="remote-buttons">
            <div className="flex flex-wrap gap-2">
              {POWER.map((k) => (
                <Button key={k} variant={DESTRUCTIVE.has(k) ? 'outline' : 'secondary'} onClick={() => setConfirm({ kind: k })}>
                  {KIND_LABEL[k]}…
                </Button>
              ))}
              <Button variant="secondary" onClick={() => setConfirm({ kind: 'diagnose' })}>
                Diagnose…
              </Button>
            </div>
            <div className="flex flex-wrap items-end gap-2">
              <label className="flex flex-col gap-1.5 text-sm font-medium">
                Read-only command
                <NativeSelect value={command} onChange={(e) => setCommand(e.target.value)} wrapClassName="w-64">
                  <option value="">Choose a command</option>
                  {catalog.map((c) => (
                    <option key={c} value={c}>
                      {COMMAND_LABEL[c] ?? c}
                    </option>
                  ))}
                </NativeSelect>
              </label>
              <Button variant="secondary" disabled={!command} onClick={() => setConfirm({ kind: 'command', command })}>
                Run…
              </Button>
            </div>
          </div>
        ) : (
          <p className="text-muted-foreground text-sm" data-testid="remote-inactive">
            Remote actions are available for active devices that are not marked as copies.
          </p>
        )
      )}
      {cancelError && <FormError>{cancelError}</FormError>}
      {load.loading && !load.data ? (
        <Loading label="Loading remote actions" />
      ) : load.error ? (
        <ErrorState message={describeError(load.error)} onRetry={load.reload} />
      ) : items.length === 0 ? (
        <p className="text-muted-foreground mt-3 text-sm" data-testid="remote-empty">
          No remote actions yet.
        </p>
      ) : (
        <Table className="mt-3" data-testid="remote-history">
          <TableHeader>
            <TableRow>
              <TableHead>Action</TableHead>
              <TableHead>State</TableHead>
              <TableHead>Sent</TableHead>
              <TableHead>By</TableHead>
              <TableHead>Result</TableHead>
              <TableHead />
            </TableRow>
          </TableHeader>
          <TableBody>
            {items.map((t) => (
              <TaskRow key={t.id} task={t} manage={manage} open={open === t.id}
                onToggle={() => setOpen(open === t.id ? null : t.id)} onCancel={() => cancel(t)} />
            ))}
          </TableBody>
        </Table>
      )}
      {confirm && (
        <ConfirmTaskDialog
          kind={confirm.kind}
          command={confirm.command ?? null}
          target={deviceName}
          onClose={() => setConfirm(null)}
          send={async () => {
            await tasksApi.create(deviceId, confirm.kind, confirm.command);
            load.reload();
            return `${actionName(confirm.kind, confirm.command ?? null)} sent to ${deviceName}.`;
          }}
        />
      )}
    </Card>
  );
}

function TaskRow({ task, manage, open, onToggle, onCancel }: {
  task: DeviceTask;
  manage: boolean;
  open: boolean;
  onToggle: () => void;
  onCancel: () => void;
}) {
  const badge = STATE_BADGE[task.state];
  return (
    <>
      <TableRow data-testid={`task-${task.id}`}>
        <TableCell>{actionName(task.kind, task.command)}</TableCell>
        <TableCell>
          <Badge variant={badge.variant}>{badge.label}</Badge>
        </TableCell>
        <TableCell>{dateTime(task.createdAt)}</TableCell>
        <TableCell>{task.createdBy}</TableCell>
        <TableCell className="max-w-72 truncate" title={task.message ?? undefined}>
          {task.message ?? (task.finishedAt ? dateTime(task.finishedAt) : '—')}
        </TableCell>
        <TableCell className="text-right">
          {task.output && (
            <Button variant="link" size="sm" onClick={onToggle} aria-expanded={open}>
              {open ? 'Hide output' : 'Show output'}
            </Button>
          )}
          {manage && task.state === 'waiting' && (
            <Button variant="ghost" size="sm" onClick={onCancel}>
              Cancel
            </Button>
          )}
        </TableCell>
      </TableRow>
      {open && task.output && (
        <TableRow>
          <TableCell colSpan={6}>
            {/* Text from the device: rendered as plain text only. */}
            <pre className="bg-muted max-h-96 overflow-auto rounded-md p-3 text-xs whitespace-pre-wrap" data-testid="task-output">
              {task.output}
            </pre>
          </TableCell>
        </TableRow>
      )}
    </>
  );
}

/** Confirms one action; the server may ask for a second-factor verification first (handled by the console). */
export function ConfirmTaskDialog({ kind, command, target, send, onClose }: {
  kind: TaskKind;
  command: string | null;
  target: string;
  send: () => Promise<string>;
  onClose: () => void;
}) {
  const toast = useToast();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const name = actionName(kind, command);

  async function submit() {
    setBusy(true);
    setError(null);
    try {
      const text = await send();
      toast('success', text);
      onClose();
    } catch (e) {
      setError(describeError(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog title={`${name}: ${target}`} onClose={onClose} busy={busy}>
      <p className="text-sm">{KIND_CONSEQUENCE[kind]}</p>
      {DESTRUCTIVE.has(kind) && (
        <Alert variant="warning" className="mt-3">
          Make sure no lesson or exam is running on {target}.
        </Alert>
      )}
      <p className="text-muted-foreground mt-3 text-xs">
        The agent picks the action up within about 20 seconds. If no agent fetches it within 15 minutes, it expires.
        The action is recorded in the audit log.
      </p>
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy}>
          Cancel
        </Button>
        <Button variant={DESTRUCTIVE.has(kind) ? 'destructive' : 'default'} onClick={submit} disabled={busy} data-autofocus>
          {busy ? 'Sending…' : name}
        </Button>
      </div>
    </Dialog>
  );
}

/** Power and session actions for every computer of a room (D-200). */
export function RoomActionsSection({ roomId, roomName }: { roomId: string; roomName: string }) {
  const [confirm, setConfirm] = useState<RoomTaskKind | null>(null);
  return (
    <Card as="section" className="mt-5" aria-labelledby="room-remote-title">
      <CardHeader>
        <h2 id="room-remote-title">Remote actions for the whole room</h2>
      </CardHeader>
      <p className="text-muted-foreground mb-3 text-sm">
        Sent to every active computer of the room. Inactive computers and computers marked as copies are skipped.
      </p>
      <div className="flex flex-wrap gap-2" data-testid="room-remote-buttons">
        {(POWER as RoomTaskKind[]).map((k) => (
          <Button key={k} variant={DESTRUCTIVE.has(k) ? 'outline' : 'secondary'} onClick={() => setConfirm(k)}>
            {KIND_LABEL[k]} all…
          </Button>
        ))}
      </div>
      {confirm && (
        <ConfirmTaskDialog
          kind={confirm}
          command={null}
          target={`all computers of ${roomName}`}
          onClose={() => setConfirm(null)}
          send={async () => {
            const result = await tasksApi.createForRoom(roomId, confirm);
            const skipped = result.skipped ? `, ${result.skipped} skipped` : '';
            return `${KIND_LABEL[confirm]} sent to ${result.items.length} computers${skipped}.`;
          }}
        />
      )}
    </Card>
  );
}
