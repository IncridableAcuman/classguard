import { useState } from 'react';
import { t } from '../i18n';
import { Link, useNavigate, useParams } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { Device, Room } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { useEvery } from '../components/useEvery';
import { LiveRulesBadge, SignedIn } from './RoomLive';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { ConnectionBadge, StateBadge } from '../components/Badges';
import { Dialog } from '../components/Dialog';
import { Pager } from '../components/Pager';
import { useToast } from '../components/Toasts';
import { osLabel } from '../format';
import { RenameDialog } from './RoomsPage';
import { TimetableSection } from './TimetableSection';
import { RoomPlaceSection } from './RoomPlaceSection';
import { RoomEnrollmentCodesSection } from './RoomEnrollmentCodesSection';
import { FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Card, CardHeader } from '../components/ui/card';
import { Checkbox } from '../components/ui/checkbox';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { Breadcrumb, PageActions, PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { RoomActionsSection } from './RemoteActionsSection';
import { useFeature } from '../components/ServiceState';

type Open = null | 'rename' | 'delete' | 'add';

/** One room (classroom track C-1): its computers (GET /api/v1/devices?roomId=), rename, delete, add and remove. */
export function RoomDetailsPage() {
  const { id = '' } = useParams();
  const { can } = useAuth();
  const manage = can('group.manage');
  const liveView = useFeature('room_live');
  const remoteActions = useFeature('remote_actions');
  const toast = useToast();
  const [open, setOpen] = useState<Open>(null);
  const [cursors, setCursors] = useState<(string | undefined)[]>([undefined]);
  const cursor = cursors[cursors.length - 1];
  const room = useLoad((signal) => api.room(id, signal).catch((e: unknown) => {
    if (e instanceof ApiError && e.status === 404) return null;
    throw e;
  }), [id]);
  const branches = useLoad((signal) => api.branches(signal), []);
  const departments = useLoad((signal) => api.departments(signal), []);
  const devices = useLoad((signal) => api.devices({ roomId: id, cursor, limit: 50 }, signal), [id, cursor]);
  const readRules = can('policy.read');
  // C-6: account signed in and rules applied, refreshed with the list every 15 s while the page is visible.
  const live = useLoad((signal) => (liveView ? api.roomLive(id, signal).catch(() => null) : Promise.resolve(null)),
    [id, liveView]);
  useEvery(15_000, () => {
    devices.reload();
    live.reload();
  });
  const liveById = new Map((live.data?.items ?? []).map((d) => [d.id, d]));

  function refresh() {
    room.reload();
    devices.reload();
  }

  async function remove(device: Device, r: Room) {
    try {
      await api.changeRoomDevices(r.id, { remove: [device.id] });
      toast('success', t('{device} removed from {room}.', { device: device.name, room: r.name }));
      refresh();
    } catch (failure) {
      toast('error', describeError(failure));
    }
  }

  if (room.loading && !room.data) return <Loading label={t('Loading room')} />;
  if (room.error) return <ErrorState page message={describeError(room.error)} onRetry={room.reload} />;
  const r = room.data;
  if (!r) return <ErrorState page title={t('Room not found')} message={t('This room does not exist or was deleted.')} />;
  const branch = branches.data?.items.find((b) => b.id === r.branchId);
  const branchName = branch?.name;
  const items = devices.data?.items ?? [];

  return (
    <section aria-labelledby="room-title">
      <Breadcrumb>
        <Link to="/rooms">{t('Rooms')}</Link> / {branchName ? `${branchName} / ` : ''}{r.name}
      </Breadcrumb>
      <PageHeader>
        <div>
          <h1 id="room-title">{r.name}</h1>
          <p className="text-muted-foreground">
            {branchName ? `${branchName} · ` : ''}{r.deviceCount === 1
              ? t('{count} computer', { count: r.deviceCount })
              : t('{count} computers', { count: r.deviceCount })}
          </p>
        </div>
        {manage && (
          <PageActions>
            <Button variant="outline" onClick={() => setOpen('rename')}>{t('Rename…')}</Button>
            <Button variant="destructive" onClick={() => setOpen('delete')}>{t('Delete…')}</Button>
          </PageActions>
        )}
      </PageHeader>

      <RoomPlaceSection key={`${r.id}-${r.revision}-${r.departmentId ?? ''}`} room={r} branch={branch}
        departments={departments.data?.items ?? []} manage={manage}
        onChange={() => { room.reload(); branches.reload(); departments.reload(); }} />

      {readRules && <TimetableSection roomId={r.id} manage={can('policy.manage')} />}

      {can('device.manage') && remoteActions && <RoomActionsSection roomId={r.id} roomName={r.name} />}

      {can('device.enroll') && <RoomEnrollmentCodesSection roomId={r.id} roomName={r.name} onUsed={refresh} />}

      <Card as="section" className="mt-5" aria-labelledby="room-devices-title">
        <CardHeader>
          <h2 id="room-devices-title">{t('Computers')}</h2>
          {manage && (
            <Button onClick={() => setOpen('add')}>{t('Add computers…')}</Button>
          )}
        </CardHeader>
        {devices.loading && !devices.data ? (
          <Loading label={t('Loading computers')} />
        ) : devices.error ? (
          <ErrorState message={describeError(devices.error)} onRetry={devices.reload} />
        ) : items.length === 0 ? (
          <EmptyState title={t('No computers in this room')}>
            {manage ? t('Use “Add computers” to put enrolled computers into this room.') : null}
          </EmptyState>
        ) : (
          <>
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead scope="col">{t('Name')}</TableHead>
                  <TableHead scope="col">{t('State')}</TableHead>
                  <TableHead scope="col">{t('Connection')}</TableHead>
                  <TableHead scope="col">{t('Signed in')}</TableHead>
                  <TableHead scope="col">{t('Website rules')}</TableHead>
                  <TableHead scope="col">{t('Operating system')}</TableHead>
                  {manage && <TableHead scope="col"><span className="sr-only">{t('Actions')}</span></TableHead>}
                </TableRow>
              </TableHeader>
              <TableBody>
                {items.map((d) => (
                  <TableRow key={d.id}>
                    <TableCell><Link to={`/devices/${d.id}`}>{d.name}</Link></TableCell>
                    <TableCell><StateBadge state={d.state} /></TableCell>
                    <TableCell><ConnectionBadge connection={d.connection} stale={d.stale} /></TableCell>
                    <TableCell><SignedIn device={liveById.get(d.id)} /></TableCell>
                    <TableCell><LiveRulesBadge device={liveById.get(d.id)} /></TableCell>
                    <TableCell>{osLabel(d.os)}</TableCell>
                    {manage && (
                      <TableCell>
                        <Button variant="outline" aria-label={t('Remove {name} from the room', { name: d.name })}
                          onClick={() => remove(d, r)}>{t('Remove')}</Button>
                      </TableCell>
                    )}
                  </TableRow>
                ))}
              </TableBody>
          </Table>
            <Pager
              page={cursors.length}
              hasPrevious={cursors.length > 1}
              hasNext={!!devices.data?.nextCursor}
              onPrevious={() => setCursors((c) => c.slice(0, -1))}
              onNext={() => setCursors((c) => [...c, devices.data?.nextCursor ?? undefined])}
            />
          </>
        )}
      </Card>

      {open === 'rename' && (
        <RenameDialog title={t('Rename room')} name={r.name} onClose={() => setOpen(null)} onDone={refresh}
          save={(name) => api.renameRoom(r.id, name, r.revision).then(() => t('Room renamed to {name}.', { name }))}
          taken={t('This branch already has a room with this name.')} />
      )}
      {open === 'delete' && <DeleteRoomDialog room={r} onClose={() => setOpen(null)} />}
      {open === 'add' && <AddComputersDialog room={r} onClose={() => setOpen(null)} onDone={refresh} />}
    </section>
  );
}

function DeleteRoomDialog({ room, onClose }: { room: Room; onClose: () => void }) {
  const toast = useToast();
  const navigate = useNavigate();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function onDelete() {
    setBusy(true);
    setError(null);
    try {
      await api.deleteRoom(room.id);
      toast('success', t('Room {name} deleted.', { name: room.name }));
      navigate('/rooms', { replace: true });
    } catch (failure) {
      setError(describeError(failure));
      setBusy(false);
    }
  }

  return (
    <Dialog title={t('Delete room')} onClose={onClose} busy={busy}>
      <p>
        {t('Delete')} <strong>{room.name}</strong>?{' '}
        {room.deviceCount === 1
          ? t('Its {count} computer is then in no room.', { count: room.deviceCount })
          : t('Its {count} computers are then in no room.', { count: room.deviceCount })}{' '}
        {t('The computers themselves are not changed.')}
      </p>
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy} data-autofocus>{t('Cancel')}</Button>
        <Button variant="destructive" onClick={onDelete} disabled={busy}>
          {busy ? t('Deleting…') : t('Delete room')}
        </Button>
      </div>
    </Dialog>
  );
}

/** Pending and active computers can be added; one in another room moves here (a computer is in one room). */
function AddComputersDialog({ room, onClose, onDone }: { room: Room; onClose: () => void; onDone: () => void }) {
  const toast = useToast();
  const [query, setQuery] = useState('');
  const [chosen, setChosen] = useState<Map<string, string>>(new Map());
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const candidates = useLoad((signal) => api.devices({ search: query || undefined, limit: 50 }, signal), [query]);
  const offered = (candidates.data?.items ?? []).filter((d) => d.state === 'pending' || d.state === 'active');

  function toggle(device: Device, on: boolean) {
    const next = new Map(chosen);
    if (on) next.set(device.id, device.name);
    else next.delete(device.id);
    setChosen(next);
  }

  async function onAdd() {
    setError(null);
    if (chosen.size === 0) {
      setError(t('Choose at least one computer.'));
      return;
    }
    setBusy(true);
    try {
      const answer = await api.changeRoomDevices(room.id, { add: [...chosen.keys()] });
      toast('success', answer.changed
        ? t('{count} added to {room}.', { count: answer.affectedDevices, room: room.name })
        : t('Nothing changed.'));
      onDone();
      onClose();
    } catch (failure) {
      setError(describeError(failure));
      setBusy(false);
    }
  }

  return (
    <Dialog title={t('Add computers to {room}', { room: room.name })} onClose={onClose} busy={busy}>
      <Field>
        <span>{t('Search by name')}</span>
        <Input value={query} onChange={(e) => setQuery(e.target.value.trim())} />
      </Field>
      <p className="text-muted-foreground text-xs">{t('A computer that is already in another room moves to this one.')}</p>
      {candidates.loading && !candidates.data ? (
        <Loading label={t('Loading computers')} />
      ) : offered.length === 0 ? (
        <p className="text-muted-foreground">{t('No pending or active computers found.')}</p>
      ) : (
        <ul className="m-0 list-none p-0 my-3 max-h-64 overflow-auto rounded-lg border p-1.5">
          {offered.map((d) => (
            <li key={d.id}>
              <label className="flex cursor-pointer items-center gap-2.5 rounded-md px-2 py-1.5 text-sm hover:bg-accent">
                <Checkbox type="checkbox" checked={chosen.has(d.id)} onChange={(e) => toggle(d, e.target.checked)} />
                {d.name}
              </label>
            </li>
          ))}
        </ul>
      )}
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy}>{t('Cancel')}</Button>
        <Button onClick={onAdd} disabled={busy}>
          {busy
            ? t('Adding…')
            : chosen.size === 0
              ? t('Add computers')
              : chosen.size === 1
                ? t('Add {count} computer', { count: chosen.size })
                : t('Add {count} computers', { count: chosen.size })}
        </Button>
      </div>
    </Dialog>
  );
}
