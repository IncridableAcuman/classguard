import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { Device, Room } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { ConnectionBadge, StateBadge } from '../components/Badges';
import { Dialog } from '../components/Dialog';
import { Pager } from '../components/Pager';
import { useToast } from '../components/Toasts';
import { osLabel } from '../format';
import { RenameDialog } from './RoomsPage';

type Open = null | 'rename' | 'delete' | 'add';

/** One room (classroom track C-1): its computers (GET /api/v1/devices?roomId=), rename, delete, add and remove. */
export function RoomDetailsPage() {
  const { id = '' } = useParams();
  const { can } = useAuth();
  const manage = can('group.manage');
  const toast = useToast();
  const [open, setOpen] = useState<Open>(null);
  const [cursors, setCursors] = useState<(string | undefined)[]>([undefined]);
  const cursor = cursors[cursors.length - 1];
  const room = useLoad((signal) => api.room(id, signal).catch((e: unknown) => {
    if (e instanceof ApiError && e.status === 404) return null;
    throw e;
  }), [id]);
  const branches = useLoad((signal) => api.branches(signal), []);
  const devices = useLoad((signal) => api.devices({ roomId: id, cursor, limit: 50 }, signal), [id, cursor]);
  const readRules = can('policy.read');
  const siteRules = useLoad((signal) => (readRules ? api.siteRules(signal) : Promise.resolve(null)), [readRules]);

  function refresh() {
    room.reload();
    devices.reload();
  }

  async function remove(device: Device, r: Room) {
    try {
      await api.changeRoomDevices(r.id, { remove: [device.id] });
      toast('success', `${device.name} removed from ${r.name}.`);
      refresh();
    } catch (failure) {
      toast('error', describeError(failure));
    }
  }

  if (room.loading && !room.data) return <Loading label="Loading room" />;
  if (room.error) return <ErrorState message={describeError(room.error)} onRetry={room.reload} />;
  const r = room.data;
  if (!r) return <ErrorState title="Room not found" message="This room does not exist or was deleted." />;
  const branchName = branches.data?.items.find((b) => b.id === r.branchId)?.name;
  const items = devices.data?.items ?? [];
  const ruleSet = siteRules.data?.items.find((x) => x.rooms.some((room) => room.id === r.id));

  return (
    <section aria-labelledby="room-title">
      <p className="breadcrumb">
        <Link to="/rooms">Rooms</Link> / {branchName ? `${branchName} / ` : ''}{r.name}
      </p>
      <div className="page-head">
        <div>
          <h1 id="room-title">{r.name}</h1>
          <p className="muted">
            {branchName ? `${branchName} · ` : ''}{r.deviceCount} {r.deviceCount === 1 ? 'computer' : 'computers'}
          </p>
        </div>
        {manage && (
          <div className="actions">
            <button type="button" className="button" onClick={() => setOpen('rename')}>Rename…</button>
            <button type="button" className="button button-danger" onClick={() => setOpen('delete')}>Delete…</button>
          </div>
        )}
      </div>

      {readRules && siteRules.data && (
        <p className="muted" data-testid="room-site-rules">
          Website rules:{' '}
          {ruleSet ? <Link to={`/site-rules/${ruleSet.id}`}>{ruleSet.name}</Link> : 'none'}
        </p>
      )}

      <section className="card section" aria-labelledby="room-devices-title">
        <div className="card-head">
          <h2 id="room-devices-title">Computers</h2>
          {manage && (
            <button type="button" className="button button-primary" onClick={() => setOpen('add')}>Add computers…</button>
          )}
        </div>
        {devices.loading && !devices.data ? (
          <Loading label="Loading computers" />
        ) : devices.error ? (
          <ErrorState message={describeError(devices.error)} onRetry={devices.reload} />
        ) : items.length === 0 ? (
          <EmptyState title="No computers in this room">
            {manage ? 'Use “Add computers” to put enrolled computers into this room.' : null}
          </EmptyState>
        ) : (
          <>
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th scope="col">Name</th>
                    <th scope="col">State</th>
                    <th scope="col">Connection</th>
                    <th scope="col">Operating system</th>
                    {manage && <th scope="col"><span className="sr-only">Actions</span></th>}
                  </tr>
                </thead>
                <tbody>
                  {items.map((d) => (
                    <tr key={d.id}>
                      <td><Link to={`/devices/${d.id}`}>{d.name}</Link></td>
                      <td><StateBadge state={d.state} /></td>
                      <td><ConnectionBadge connection={d.connection} stale={d.stale} /></td>
                      <td>{osLabel(d.os)}</td>
                      {manage && (
                        <td>
                          <button type="button" className="button" aria-label={`Remove ${d.name} from the room`}
                            onClick={() => remove(d, r)}>Remove</button>
                        </td>
                      )}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pager
              page={cursors.length}
              hasPrevious={cursors.length > 1}
              hasNext={!!devices.data?.nextCursor}
              onPrevious={() => setCursors((c) => c.slice(0, -1))}
              onNext={() => setCursors((c) => [...c, devices.data?.nextCursor ?? undefined])}
            />
          </>
        )}
      </section>

      {open === 'rename' && (
        <RenameDialog title="Rename room" name={r.name} onClose={() => setOpen(null)} onDone={refresh}
          save={(name) => api.renameRoom(r.id, name, r.revision).then(() => `Room renamed to ${name}.`)}
          taken="This branch already has a room with this name." />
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
      toast('success', `Room ${room.name} deleted.`);
      navigate('/rooms', { replace: true });
    } catch (failure) {
      setError(describeError(failure));
      setBusy(false);
    }
  }

  return (
    <Dialog title="Delete room" onClose={onClose} busy={busy}>
      <p>
        Delete <strong>{room.name}</strong>? Its {room.deviceCount} {room.deviceCount === 1 ? 'computer is' : 'computers are'} then
        in no room. The computers themselves are not changed.
      </p>
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="dialog-actions">
        <button type="button" className="button" onClick={onClose} disabled={busy} data-autofocus>Cancel</button>
        <button type="button" className="button button-danger" onClick={onDelete} disabled={busy}>
          {busy ? 'Deleting…' : 'Delete room'}
        </button>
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
      setError('Choose at least one computer.');
      return;
    }
    setBusy(true);
    try {
      const answer = await api.changeRoomDevices(room.id, { add: [...chosen.keys()] });
      toast('success', answer.changed ? `${answer.affectedDevices} added to ${room.name}.` : 'Nothing changed.');
      onDone();
      onClose();
    } catch (failure) {
      setError(describeError(failure));
      setBusy(false);
    }
  }

  return (
    <Dialog title={`Add computers to ${room.name}`} onClose={onClose} busy={busy}>
      <label className="field">
        <span>Search by name</span>
        <input value={query} onChange={(e) => setQuery(e.target.value.trim())} />
      </label>
      <p className="muted small">A computer that is already in another room moves to this one.</p>
      {candidates.loading && !candidates.data ? (
        <Loading label="Loading computers" />
      ) : offered.length === 0 ? (
        <p className="muted">No pending or active computers found.</p>
      ) : (
        <ul className="plain pick-list">
          {offered.map((d) => (
            <li key={d.id}>
              <label className="pick">
                <input type="checkbox" checked={chosen.has(d.id)} onChange={(e) => toggle(d, e.target.checked)} />
                {d.name}
              </label>
            </li>
          ))}
        </ul>
      )}
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="dialog-actions">
        <button type="button" className="button" onClick={onClose} disabled={busy}>Cancel</button>
        <button type="button" className="button button-primary" onClick={onAdd} disabled={busy}>
          {busy ? 'Adding…' : `Add ${chosen.size || ''} ${chosen.size === 1 ? 'computer' : 'computers'}`.replace('  ', ' ')}
        </button>
      </div>
    </Dialog>
  );
}
