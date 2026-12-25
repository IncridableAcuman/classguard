import { useState, type FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { Device, Group, MemberChange } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { ConnectionBadge, StateBadge } from '../components/Badges';
import { Dialog } from '../components/Dialog';
import { Pager } from '../components/Pager';
import { useToast } from '../components/Toasts';
import { osLabel } from '../format';
import { groupNameProblem } from '../groupName';

/** The server has no route for one group: it is found in the group list (GET /api/v1/groups), page by page. */
async function findGroup(id: string, signal: AbortSignal): Promise<Group | null> {
  let cursor: string | undefined;
  for (let i = 0; i < 50; i++) {
    const page = await api.groups(cursor, signal);
    const found = page.items.find((g) => g.id === id);
    if (found) return found;
    if (!page.nextCursor) return null;
    cursor = page.nextCursor;
  }
  return null;
}

type Open = null | 'rename' | 'delete' | 'add' | { remove: Device[] };

/** One static group: members (GET /api/v1/devices?groupId=), rename, delete and member changes. */
export function GroupDetailsPage() {
  const { id = '' } = useParams();
  const { can } = useAuth();
  const manage = can('group.manage');
  const [open, setOpen] = useState<Open>(null);
  const [cursors, setCursors] = useState<(string | undefined)[]>([undefined]);
  const cursor = cursors[cursors.length - 1];
  const [selected, setSelected] = useState<Set<string>>(new Set());
  const group = useLoad((signal) => findGroup(id, signal), [id]);
  const members = useLoad((signal) => api.devices({ groupId: id, cursor, limit: 50 }, signal), [id, cursor]);

  function refresh() {
    group.reload();
    members.reload();
    setSelected(new Set());
  }

  if (group.loading && !group.data) return <Loading label="Loading group" />;
  if (group.error) return <ErrorState message={describeError(group.error)} onRetry={group.reload} />;
  const g = group.data;
  if (!g) {
    return <ErrorState title="Group not found" message="This group does not exist or was deleted." />;
  }

  const items = members.data?.items ?? [];

  return (
    <section aria-labelledby="group-title">
      <p className="breadcrumb">
        <Link to="/groups">Groups</Link> / {g.name}
      </p>
      <div className="page-head">
        <div>
          <h1 id="group-title">{g.name}</h1>
          <p className="muted">
            {g.deviceCount} {g.deviceCount === 1 ? 'device' : 'devices'} · Policies: none assigned (the policy module
            is not built yet)
          </p>
        </div>
        {manage && (
          <div className="actions">
            <button type="button" className="button" onClick={() => setOpen('rename')}>Rename…</button>
            <button type="button" className="button button-danger" onClick={() => setOpen('delete')}>Delete…</button>
          </div>
        )}
      </div>

      <section className="card section" aria-labelledby="members-title">
        <div className="card-head">
          <h2 id="members-title">Members</h2>
          {manage && (
            <div className="actions">
              {selected.size > 0 && (
                <button
                  type="button"
                  className="button"
                  onClick={() => setOpen({ remove: items.filter((d) => selected.has(d.id)) })}
                >
                  Remove {selected.size} selected…
                </button>
              )}
              <button type="button" className="button button-primary" onClick={() => setOpen('add')}>
                Add devices…
              </button>
            </div>
          )}
        </div>
        {members.loading && !members.data ? (
          <Loading label="Loading members" />
        ) : members.error ? (
          <ErrorState message={describeError(members.error)} onRetry={members.reload} />
        ) : items.length === 0 ? (
          <EmptyState title="No devices in this group">
            {manage ? 'Use “Add devices” to add enrolled devices.' : null}
          </EmptyState>
        ) : (
          <>
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    {manage && <th scope="col"><span className="sr-only">Select</span></th>}
                    <th scope="col">Name</th>
                    <th scope="col">State</th>
                    <th scope="col">Connection</th>
                    <th scope="col">Operating system</th>
                  </tr>
                </thead>
                <tbody>
                  {items.map((d) => (
                    <tr key={d.id}>
                      {manage && (
                        <td>
                          <input
                            type="checkbox"
                            aria-label={`Select ${d.name}`}
                            checked={selected.has(d.id)}
                            onChange={(e) => {
                              const next = new Set(selected);
                              if (e.target.checked) next.add(d.id);
                              else next.delete(d.id);
                              setSelected(next);
                            }}
                          />
                        </td>
                      )}
                      <td><Link to={`/devices/${d.id}`}>{d.name}</Link></td>
                      <td><StateBadge state={d.state} /></td>
                      <td><ConnectionBadge connection={d.connection} stale={d.stale} /></td>
                      <td>{osLabel(d.os)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pager
              page={cursors.length}
              hasPrevious={cursors.length > 1}
              hasNext={!!members.data?.nextCursor}
              onPrevious={() => setCursors((c) => c.slice(0, -1))}
              onNext={() => setCursors((c) => [...c, members.data?.nextCursor ?? undefined])}
            />
          </>
        )}
      </section>

      {open === 'rename' && <RenameDialog group={g} onClose={() => setOpen(null)} onDone={refresh} />}
      {open === 'delete' && <DeleteDialog group={g} onClose={() => setOpen(null)} />}
      {open === 'add' && <AddDevicesDialog group={g} onClose={() => setOpen(null)} onDone={refresh} />}
      {open && typeof open === 'object' && (
        <RemoveDialog group={g} devices={open.remove} onClose={() => setOpen(null)} onDone={refresh} />
      )}
    </section>
  );
}

function RenameDialog({ group, onClose, onDone }: { group: Group; onClose: () => void; onDone: () => void }) {
  const toast = useToast();
  const [name, setName] = useState(group.name);
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const issue = groupNameProblem(name);
    setProblem(issue);
    if (issue) return;
    setBusy(true);
    try {
      await api.renameGroup(group.id, name, group.revision);
      toast('success', `Group renamed to ${name}.`);
      onDone();
      onClose();
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'old_revision') onDone();
      setProblem(
        failure instanceof ApiError && failure.code === 'already_exists'
          ? 'Another group already has this name.'
          : describeError(failure),
      );
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog title="Rename group" onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        <label className="field">
          <span>Name</span>
          <input value={name} maxLength={100} onChange={(e) => setName(e.target.value)} aria-invalid={!!problem} />
        </label>
        {problem && <p className="form-error" role="alert">{problem}</p>}
        <div className="dialog-actions">
          <button type="button" className="button" onClick={onClose} disabled={busy}>Cancel</button>
          <button type="submit" className="button button-primary" disabled={busy}>{busy ? 'Saving…' : 'Save'}</button>
        </div>
      </form>
    </Dialog>
  );
}

/** Policies assigned to a group, read through the policy list (the group answer does not carry them, D-151). */
async function policiesOf(groupId: string, signal: AbortSignal): Promise<string[]> {
  const names: string[] = [];
  let cursor: string | undefined;
  do {
    const page = await api.policies(cursor, signal);
    for (const p of page.items) if (p.groups.some((g) => g.id === groupId)) names.push(p.name);
    cursor = page.nextCursor ?? undefined;
  } while (cursor);
  return names;
}

function DeleteDialog({ group, onClose }: { group: Group; onClose: () => void }) {
  const toast = useToast();
  const navigate = useNavigate();
  const { can } = useAuth();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [confirmed, setConfirmed] = useState(false);
  const readPolicies = can('policy.read');
  const assigned = useLoad((signal) => (readPolicies ? policiesOf(group.id, signal) : Promise.resolve([])), [group.id]);
  const policies = assigned.data ?? [];

  async function onDelete() {
    setBusy(true);
    setError(null);
    try {
      await api.deleteGroup(group.id);
      toast('success', `Group ${group.name} deleted.`);
      navigate('/groups', { replace: true });
    } catch (failure) {
      setError(describeError(failure));
      setBusy(false);
    }
  }

  const needsConfirmation = policies.length > 0 && !confirmed;
  return (
    <Dialog title="Delete group" onClose={onClose} busy={busy}>
      <p>
        Delete <strong>{group.name}</strong>? Its {group.deviceCount} {group.deviceCount === 1 ? 'membership' : 'memberships'}{' '}
        are removed. The devices themselves are not changed.
      </p>
      {assigned.loading && readPolicies && <Loading label="Checking assigned policies" />}
      {assigned.error !== null && (
        <p className="notice notice-warning" role="alert">
          Could not check which policies are assigned to this group: {describeError(assigned.error)}
        </p>
      )}
      {policies.length > 0 && (
        <div className="notice notice-warning" role="alert">
          <p>
            {policies.length === 1 ? 'This policy is' : 'These policies are'} assigned to the group:{' '}
            <strong>{policies.join(', ')}</strong>. Deleting the group removes {policies.length === 1 ? 'this assignment' : 'these assignments'}.
          </p>
          <label className="pick">
            <input type="checkbox" checked={confirmed} onChange={(e) => setConfirmed(e.target.checked)} />
            Remove the policy {policies.length === 1 ? 'assignment' : 'assignments'} with the group
          </label>
        </div>
      )}
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="dialog-actions">
        <button type="button" className="button" onClick={onClose} disabled={busy} data-autofocus>Cancel</button>
        <button type="button" className="button button-danger" onClick={onDelete}
          disabled={busy || (readPolicies && assigned.loading) || needsConfirmation}>
          {busy ? 'Deleting…' : 'Delete group'}
        </button>
      </div>
    </Dialog>
  );
}

function PreviewText({ preview }: { preview: MemberChange }) {
  return (
    <p className="notice" role="status">
      {preview.affectedDevices === 0
        ? 'Nothing would change.'
        : `${preview.affectedDevices} ${preview.affectedDevices === 1 ? 'device' : 'devices'} would change.`}{' '}
      Affected policies: {preview.affectedPolicies.length === 0 ? 'none' : preview.affectedPolicies.join(', ')}.
    </p>
  );
}

function AddDevicesDialog({ group, onClose, onDone }: { group: Group; onClose: () => void; onDone: () => void }) {
  const toast = useToast();
  const [search, setSearch] = useState('');
  const [query, setQuery] = useState('');
  const [chosen, setChosen] = useState<Map<string, string>>(new Map());
  const [preview, setPreview] = useState<MemberChange | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  // Revoked and retired devices cannot join a group (409); only pending and active are offered.
  const candidates = useLoad(
    (signal) => api.devices({ search: query || undefined, limit: 50 }, signal),
    [query],
  );
  const offered = (candidates.data?.items ?? []).filter((d) => d.state === 'pending' || d.state === 'active');

  function toggle(device: Device, on: boolean) {
    const next = new Map(chosen);
    if (on) next.set(device.id, device.name);
    else next.delete(device.id);
    setChosen(next);
    setPreview(null);
  }

  async function onPreview() {
    setError(null);
    if (chosen.size === 0) {
      setError('Choose at least one device.');
      return;
    }
    setBusy(true);
    try {
      setPreview(await api.changeMembers(group.id, { add: [...chosen.keys()], previewOnly: true }));
    } catch (failure) {
      setError(describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  async function onConfirm() {
    setBusy(true);
    setError(null);
    try {
      const answer = await api.changeMembers(group.id, { add: [...chosen.keys()] });
      toast('success', answer.changed ? `${answer.affectedDevices} added to ${group.name}.` : 'Nothing changed.');
      onDone();
      onClose();
    } catch (failure) {
      setError(describeError(failure));
      setPreview(null);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog title={`Add devices to ${group.name}`} onClose={onClose} busy={busy}>
      <form
        className="search"
        onSubmit={(e) => {
          e.preventDefault();
          setQuery(search.trim());
        }}
      >
        <label className="sr-only" htmlFor="member-search">Search devices</label>
        <input id="member-search" type="search" placeholder="Search by name" maxLength={100} value={search}
          onChange={(e) => setSearch(e.target.value)} />
        <button type="submit" className="button">Search</button>
      </form>
      <div className="pick-list">
        {candidates.loading ? (
          <Loading label="Loading devices" />
        ) : candidates.error ? (
          <p className="form-error" role="alert">{describeError(candidates.error)}</p>
        ) : offered.length === 0 ? (
          <p className="muted">No pending or active device found. Devices appear after enrollment (D-110).</p>
        ) : (
          offered.map((d) => (
            <label key={d.id} className="pick">
              <input type="checkbox" checked={chosen.has(d.id)} onChange={(e) => toggle(d, e.target.checked)} />
              {d.name} <span className="muted small">{osLabel(d.os)}</span>
            </label>
          ))
        )}
      </div>
      {preview && <PreviewText preview={preview} />}
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="dialog-actions">
        <button type="button" className="button" onClick={onClose} disabled={busy}>Cancel</button>
        {preview ? (
          <button type="button" className="button button-primary" onClick={onConfirm} disabled={busy || preview.affectedDevices === 0}>
            {busy ? 'Adding…' : 'Confirm'}
          </button>
        ) : (
          <button type="button" className="button button-primary" onClick={onPreview} disabled={busy}>
            {busy ? 'Checking…' : `Preview (${chosen.size})`}
          </button>
        )}
      </div>
    </Dialog>
  );
}

function RemoveDialog({
  group,
  devices,
  onClose,
  onDone,
}: {
  group: Group;
  devices: Device[];
  onClose: () => void;
  onDone: () => void;
}) {
  const toast = useToast();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function onRemove() {
    setBusy(true);
    setError(null);
    try {
      const answer = await api.changeMembers(group.id, { remove: devices.map((d) => d.id) });
      toast('success', `${answer.affectedDevices} removed from ${group.name}.`);
      onDone();
      onClose();
    } catch (failure) {
      setError(describeError(failure));
      setBusy(false);
    }
  }

  return (
    <Dialog title="Remove from group" onClose={onClose} busy={busy}>
      <p>Remove these devices from <strong>{group.name}</strong>? The devices themselves are not changed.</p>
      <ul>{devices.map((d) => <li key={d.id}>{d.name}</li>)}</ul>
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="dialog-actions">
        <button type="button" className="button" onClick={onClose} disabled={busy} data-autofocus>Cancel</button>
        <button type="button" className="button button-danger" onClick={onRemove} disabled={busy}>
          {busy ? 'Removing…' : 'Remove'}
        </button>
      </div>
    </Dialog>
  );
}
