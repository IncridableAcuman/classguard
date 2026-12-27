import { useState } from 'react';
import {
  COMMAND_LABEL,
  KIND_CONSEQUENCE,
  KIND_LABEL,
  OTHER_KIND_LABEL,
  tasksApi,
  type DeviceTask,
  type LockInput,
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
import { L, t } from '../i18n';
import { Alert, FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card, CardHeader } from '../components/ui/card';
import { Input } from '../components/ui/input';
import { Textarea } from '../components/ui/textarea';
import { NativeSelect } from '../components/ui/native-select';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

const STATE_BADGE: Record<TaskState, { label: string; variant: 'neutral' | 'info' | 'success' | 'warning' | 'danger' }> = {
  waiting: { label: L('Waiting for the agent'), variant: 'neutral' },
  delivered: { label: L('Running'), variant: 'info' },
  succeeded: { label: L('Done'), variant: 'success' },
  failed: { label: L('Failed'), variant: 'danger' },
  cancelled: { label: L('Cancelled'), variant: 'neutral' },
  expired: { label: L('Expired'), variant: 'warning' },
};

export const POWER: RoomTaskKind[] = ['lock', 'sign_out', 'restart', 'shutdown'];
/** D-280: turn on with Wake-on-LAN, cover the screen with a notice, and take the notice away. */
export const ATTENTION: RoomTaskKind[] = ['wake', 'screen_lock', 'screen_unlock'];
const ROOM_LABEL: Partial<Record<RoomTaskKind, string>> = {
  wake: L('Turn on all computers…'),
  screen_lock: L('Lock all screens…'),
  screen_unlock: L('Unlock all screens…'),
};
const DESTRUCTIVE = new Set<TaskKind>(['sign_out', 'restart', 'shutdown']);

/** The name of a task in the list of one computer; a wake task names who sends and who is woken (D-280). */
function taskName(task: DeviceTask, deviceId: string) {
  if (task.kind === 'wake') {
    return task.wakeDeviceId === deviceId ? t('Turn on (signal sent by another computer)') : t('Turn on another computer');
  }
  if (task.kind === 'screen_lock' && task.lockMinutes) {
    return t('Lock the screen for {count} minutes', { count: task.lockMinutes });
  }
  return actionName(task.kind, task.command);
}

function actionName(kind: TaskKind, command: string | null) {
  // The labels live in api/deviceTasks.ts; their translations are in i18n/dict/devices.ts.
  return kind === 'command' && command
    ? COMMAND_LABEL[command] ? t(COMMAND_LABEL[command]) : command
    : KIND_LABEL[kind] ? t(KIND_LABEL[kind])
      : OTHER_KIND_LABEL[kind] ? t(OTHER_KIND_LABEL[kind]) : kind;
}

/**
 * Remote actions of one device (map 11.1 to 11.4, 11.6, 11.11; D-200, D-201): lock, sign out, restart and shut down
 * with a warning to the user, read-only diagnostics, and the fixed command catalog. Sending needs device.manage and a
 * fresh second-factor verification, which the console asks for when the server requires it. The agent fetches a task
 * within about 20 seconds; one that no agent fetched within 15 minutes expires. Every task is signed by the server and
 * checked by the agent (D-256); without a signing key the section says that computers refuse the actions.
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
        <h2 id="remote-title">{t('Remote actions')}</h2>
        <Button variant="outline" size="sm" onClick={load.reload} disabled={load.loading}>
          {t('Refresh')}
        </Button>
      </CardHeader>
      {load.data && (
        load.data.signingKeyId ? (
          <p className="text-muted-foreground mb-3 text-sm" data-testid="remote-signed">
            {t('Every action is signed by the server (key {key}); the computer runs it only when the signature, the computer and the action match.', { key: load.data.signingKeyId })}
          </p>
        ) : (
          <Alert variant="warning" className="mb-3" data-testid="remote-unsigned">
            {t('This server has no signing key: computers refuse remote actions until the server administrator sets the rules signing key.')}
          </Alert>
        )
      )}
      {manage && (
        active ? (
          <div className="flex flex-col gap-3" data-testid="remote-buttons">
            <div className="flex flex-wrap gap-2">
              {POWER.map((k) => (
                <Button key={k} variant={DESTRUCTIVE.has(k) ? 'outline' : 'secondary'} onClick={() => setConfirm({ kind: k })}>
                  {t(KIND_LABEL[k])}…
                </Button>
              ))}
              <Button variant="secondary" onClick={() => setConfirm({ kind: 'diagnose' })}>
                {t('Diagnose…')}
              </Button>
            </div>
            <div className="flex flex-wrap gap-2" data-testid="remote-attention">
              {ATTENTION.map((k) => (
                <Button key={k} variant="secondary" onClick={() => setConfirm({ kind: k })}>
                  {t(KIND_LABEL[k])}…
                </Button>
              ))}
            </div>
            <div className="flex flex-wrap items-end gap-2">
              <label className="flex flex-col gap-1.5 text-sm font-medium">
                {t('Read-only command')}
                <NativeSelect value={command} onChange={(e) => setCommand(e.target.value)} wrapClassName="w-64">
                  <option value="">{t('Choose a command')}</option>
                  {catalog.map((c) => (
                    <option key={c} value={c}>
                      {COMMAND_LABEL[c] ? t(COMMAND_LABEL[c]) : c}
                    </option>
                  ))}
                </NativeSelect>
              </label>
              <Button variant="secondary" disabled={!command} onClick={() => setConfirm({ kind: 'command', command })}>
                {t('Run…')}
              </Button>
            </div>
          </div>
        ) : (
          <p className="text-muted-foreground text-sm" data-testid="remote-inactive">
            {t('Remote actions are available for active devices that are not marked as copies.')}
          </p>
        )
      )}
      {cancelError && <FormError>{cancelError}</FormError>}
      {load.loading && !load.data ? (
        <Loading label={t('Loading remote actions')} />
      ) : load.error ? (
        <ErrorState message={describeError(load.error)} onRetry={load.reload} />
      ) : items.length === 0 ? (
        <p className="text-muted-foreground mt-3 text-sm" data-testid="remote-empty">
          {t('No remote actions yet.')}
        </p>
      ) : (
        <Table className="mt-3" data-testid="remote-history">
          <TableHeader>
            <TableRow>
              <TableHead>{t('Action')}</TableHead>
              <TableHead>{t('State')}</TableHead>
              <TableHead>{t('Sent')}</TableHead>
              <TableHead>{t('By')}</TableHead>
              <TableHead>{t('Result')}</TableHead>
              <TableHead />
            </TableRow>
          </TableHeader>
          <TableBody>
            {items.map((task) => (
              <TaskRow key={task.id} task={task} deviceId={deviceId} manage={manage} open={open === task.id}
                onToggle={() => setOpen(open === task.id ? null : task.id)} onCancel={() => cancel(task)} />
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
          send={async (lock) => {
            await tasksApi.create(deviceId, confirm.kind, confirm.command, lock);
            load.reload();
            return t('{action} sent to {device}.', { action: actionName(confirm.kind, confirm.command ?? null), device: deviceName });
          }}
        />
      )}
    </Card>
  );
}

function TaskRow({ task, deviceId, manage, open, onToggle, onCancel }: {
  task: DeviceTask;
  deviceId: string;
  manage: boolean;
  open: boolean;
  onToggle: () => void;
  onCancel: () => void;
}) {
  const badge = STATE_BADGE[task.state];
  return (
    <>
      <TableRow data-testid={`task-${task.id}`}>
        <TableCell>{taskName(task, deviceId)}</TableCell>
        <TableCell>
          <Badge variant={badge.variant}>{t(badge.label)}</Badge>
        </TableCell>
        <TableCell>{dateTime(task.createdAt)}</TableCell>
        <TableCell>{task.createdBy}</TableCell>
        <TableCell className="max-w-72 truncate" title={task.message ?? undefined}>
          {task.message ?? (task.finishedAt ? dateTime(task.finishedAt) : '—')}
        </TableCell>
        <TableCell className="text-right">
          {task.output && (
            <Button variant="link" size="sm" onClick={onToggle} aria-expanded={open}>
              {open ? t('Hide output') : t('Show output')}
            </Button>
          )}
          {manage && task.state === 'waiting' && (
            <Button variant="ghost" size="sm" onClick={onCancel}>
              {t('Cancel')}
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

/** An error whose text is already for the person (several computers at once); shown as it is. */
export class ShownError extends Error {}

/** Confirms one action; the server may ask for a second-factor verification first (handled by the console). */
export function ConfirmTaskDialog({ kind, command, target, send, onClose }: {
  kind: TaskKind;
  command: string | null;
  target: string;
  send: (lock?: LockInput) => Promise<string>;
  onClose: () => void;
}) {
  const toast = useToast();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [minutes, setMinutes] = useState('45');
  const [message, setMessage] = useState('');
  const name = actionName(kind, command);
  const locking = kind === 'screen_lock';
  const minutesValue = Number(minutes);
  const minutesValid = Number.isInteger(minutesValue) && minutesValue >= 1 && minutesValue <= 240;

  async function submit() {
    if (locking && !minutesValid) {
      setError(t('Choose 1 to 240 minutes.'));
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const text = await send(locking ? { minutes: minutesValue, message } : undefined);
      toast('success', text);
      onClose();
    } catch (e) {
      setError(e instanceof ShownError ? e.message : describeError(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog title={`${name}: ${target}`} onClose={onClose} busy={busy}>
      <p className="text-sm">{t(KIND_CONSEQUENCE[kind])}</p>
      {locking && (
        <div className="mt-4 flex flex-col gap-3" data-testid="lock-options">
          <label className="flex flex-col gap-1.5 text-sm font-medium">
            {t('For how many minutes (1 to 240)')}
            <Input type="number" min={1} max={240} value={minutes} onChange={(e) => setMinutes(e.target.value)}
              className="w-32" aria-invalid={!minutesValid} />
          </label>
          <label className="flex flex-col gap-1.5 text-sm font-medium">
            {t('Notice on the screen (optional)')}
            <Textarea value={message} maxLength={200} rows={2} onChange={(e) => setMessage(e.target.value)}
              placeholder={t('Without a notice the standard one is shown: "The computer was locked by the teacher. Please look at the teacher."')} />
          </label>
        </div>
      )}
      {DESTRUCTIVE.has(kind) && (
        <Alert variant="warning" className="mt-3">
          {t('Make sure no lesson or exam is running on {target}.', { target })}
        </Alert>
      )}
      <p className="text-muted-foreground mt-3 text-xs">
        {t('The agent picks the action up within about 20 seconds. If no agent fetches it within 15 minutes, it expires. The action is recorded in the audit log.')}
      </p>
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy}>
          {t('Cancel')}
        </Button>
        <Button variant={DESTRUCTIVE.has(kind) ? 'destructive' : 'default'} onClick={submit} disabled={busy} data-autofocus>
          {busy ? t('Sending…') : name}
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
        <h2 id="room-remote-title">{t('Remote actions for the whole room')}</h2>
      </CardHeader>
      <p className="text-muted-foreground mb-3 text-sm">
        {t('Sent to every active computer of the room. Inactive computers and computers marked as copies are skipped.')}
      </p>
      <div className="flex flex-wrap gap-2" data-testid="room-remote-buttons">
        {(POWER as RoomTaskKind[]).map((k) => (
          <Button key={k} variant={DESTRUCTIVE.has(k) ? 'outline' : 'secondary'} onClick={() => setConfirm(k)}>
            {t('{action} all…', { action: t(KIND_LABEL[k]) })}
          </Button>
        ))}
        {ATTENTION.map((k) => (
          <Button key={k} variant="secondary" onClick={() => setConfirm(k)}>
            {t(ROOM_LABEL[k] ?? KIND_LABEL[k])}
          </Button>
        ))}
      </div>
      {confirm && (
        <ConfirmTaskDialog
          kind={confirm}
          command={null}
          target={t('all computers of {room}', { room: roomName })}
          onClose={() => setConfirm(null)}
          send={async (lock) => {
            const result = await tasksApi.createForRoom(roomId, confirm, lock);
            const action = t(KIND_LABEL[confirm]);
            return result.skipped
              ? t('{action} sent to {count} computers, {skipped} skipped.', { action, count: result.items.length, skipped: result.skipped })
              : t('{action} sent to {count} computers.', { action, count: result.items.length });
          }}
        />
      )}
    </Card>
  );
}
