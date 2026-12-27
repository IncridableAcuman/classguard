import { useState, type FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { Device, Group, ListedPolicy, MemberChange } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { ConnectionBadge, StateBadge } from '../components/Badges';
import { Dialog } from '../components/Dialog';
import { Pager } from '../components/Pager';
import { useToast } from '../components/Toasts';
import { osLabel } from '../format';
import { groupNameProblem } from '../groupName';
import { Alert, FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card, CardHeader } from '../components/ui/card';
import { Checkbox } from '../components/ui/checkbox';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { Breadcrumb, PageActions, PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { t } from '../i18n';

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

/** "1 device" or "3 devices". */
function deviceCount(count: number): string {
  return count === 1 ? t('{count} device', { count }) : t('{count} devices', { count });
}

/** A translated sentence with `value` shown in bold where `mark` stands. */
function split(text: string, mark: string, value: string) {
  const [before, after = ''] = text.split(mark);
  return <>{before}<strong>{value}</strong>{after}</>;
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

  if (group.loading && !group.data) return <Loading label={t('Loading group')} />;
  if (group.error) return <ErrorState page message={describeError(group.error)} onRetry={group.reload} />;
  const g = group.data;
  if (!g) {
    return <ErrorState page title={t('Group not found')} message={t('This group does not exist or was deleted.')} />;
  }

  const items = members.data?.items ?? [];

  return (
    <section aria-labelledby="group-title">
      <Breadcrumb>
        <Link to="/groups">{t('Groups')}</Link> / {g.name}
      </Breadcrumb>
      <PageHeader>
        <div>
          <h1 id="group-title">{g.name}</h1>
          <p className="text-muted-foreground">
            {deviceCount(g.deviceCount)} ·{' '}
            {g.policies.length === 0
              ? t('no policy assigned')
              : g.policies.length === 1
                ? t('{count} policy assigned', { count: 1 })
                : t('{count} policies assigned', { count: g.policies.length })}
          </p>
        </div>
        {manage && (
          <PageActions>
            <Button variant="outline" onClick={() => setOpen('rename')}>{t('Rename…')}</Button>
            <Button variant="destructive" onClick={() => setOpen('delete')}>{t('Delete…')}</Button>
          </PageActions>
        )}
      </PageHeader>

      <AssignedPolicies group={g} />

      <Card as="section" className="mt-5" aria-labelledby="members-title">
        <CardHeader>
          <h2 id="members-title">{t('Members')}</h2>
          {manage && (
            <PageActions>
              {selected.size > 0 && (
                <Button variant="outline"
                 
                 
                  onClick={() => setOpen({ remove: items.filter((d) => selected.has(d.id)) })}>
                  {t('Remove {count} selected…', { count: selected.size })}
                </Button>
              )}
              <Button onClick={() => setOpen('add')}>
                {t('Add devices…')}
              </Button>
            </PageActions>
          )}
        </CardHeader>
        {members.loading && !members.data ? (
          <Loading label={t('Loading members')} />
        ) : members.error ? (
          <ErrorState message={describeError(members.error)} onRetry={members.reload} />
        ) : items.length === 0 ? (
          <EmptyState title={t('No devices in this group')}>
            {manage ? t('Use “Add devices” to add enrolled devices.') : null}
          </EmptyState>
        ) : (
          <>
            <Table>
              <TableHeader>
                <TableRow>
                  {manage && <TableHead scope="col"><span className="sr-only">{t('Select')}</span></TableHead>}
                  <TableHead scope="col">{t('Name')}</TableHead>
                  <TableHead scope="col">{t('State')}</TableHead>
                  <TableHead scope="col">{t('Connection')}</TableHead>
                  <TableHead scope="col">{t('Operating system')}</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {items.map((d) => (
                  <TableRow key={d.id}>
                    {manage && (
                      <TableCell>
                        <Checkbox
                          type="checkbox"
                          aria-label={t('Select {name}', { name: d.name })}
                          checked={selected.has(d.id)}
                          onChange={(e) => {
                            const next = new Set(selected);
                            if (e.target.checked) next.add(d.id);
                            else next.delete(d.id);
                            setSelected(next);
                          }}
                        />
                      </TableCell>
                    )}
                    <TableCell><Link to={`/devices/${d.id}`}>{d.name}</Link></TableCell>
                    <TableCell><StateBadge state={d.state} /></TableCell>
                    <TableCell><ConnectionBadge connection={d.connection} stale={d.stale} /></TableCell>
                    <TableCell>{osLabel(d.os)}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
          </Table>
            <Pager
              page={cursors.length}
              hasPrevious={cursors.length > 1}
              hasNext={!!members.data?.nextCursor}
              onPrevious={() => setCursors((c) => c.slice(0, -1))}
              onNext={() => setCursors((c) => [...c, members.data?.nextCursor ?? undefined])}
            />
          </>
        )}
      </Card>

      {open === 'rename' && <RenameDialog group={g} onClose={() => setOpen(null)} onDone={refresh} />}
      {open === 'delete' && <DeleteDialog group={g} onClose={() => setOpen(null)} onStale={group.reload} />}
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
      toast('success', t('Group renamed to {name}.', { name }));
      onDone();
      onClose();
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'old_revision') onDone();
      setProblem(
        failure instanceof ApiError && failure.code === 'already_exists'
          ? t('Another group already has this name.')
          : describeError(failure),
      );
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog title={t('Rename group')} onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        <Field>
          <span>{t('Name')}</span>
          <Input value={name} maxLength={100} onChange={(e) => setName(e.target.value)} aria-invalid={!!problem} />
        </Field>
        {problem && <FormError>{problem}</FormError>}
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <Button variant="outline" onClick={onClose} disabled={busy}>{t('Cancel')}</Button>
          <Button type="submit" disabled={busy}>{busy ? t('Saving…') : t('Save')}</Button>
        </div>
      </form>
    </Dialog>
  );
}

/**
 * The policies assigned to the group, as the server names them (`policies` of GET /api/v1/groups, FR-DEV-007).
 * With policy.read the names link to the policy pages: only policies that are not archived can be assigned, and
 * their names are unique, so the policy list resolves each name.
 */
function AssignedPolicies({ group }: { group: Group }) {
  const { can } = useAuth();
  const readPolicies = can('policy.read');
  const list = useLoad(
    (signal) => (readPolicies && group.policies.length > 0 ? allPolicies(signal) : Promise.resolve([])),
    [group.id, group.policies.join('\u0000')],
  );
  const byName = new Map((list.data ?? []).map((p) => [p.name, p]));
  return (
    <Card as="section" className="mt-5" aria-labelledby="group-policies-title">
      <h2 id="group-policies-title">{t('Assigned policies')}</h2>
      {group.policies.length === 0 ? (
        <p className="text-muted-foreground">
          {t('No policy is assigned to this group.')}
          {can('policy.manage') && (
            <> {t('Assign one from its page under')} <Link to="/policies">{t('Policies')}</Link>.</>
          )}
        </p>
      ) : (
        <>
          <ul className="m-0 list-none p-0 [&>li]:flex [&>li]:items-center [&>li]:gap-2 [&>li]:py-0.5">
            {group.policies.map((name) => {
              const policy = byName.get(name);
              return (
                <li key={name}>
                  {policy ? <Link to={`/policies/${policy.id}`}>{name}</Link> : <span>{name}</span>}
                  {policy?.currentVersion != null && (
                    <Badge variant="success">{t('Version {number}', { number: policy.currentVersion })}</Badge>
                  )}
                </li>
              );
            })}
          </ul>
          <p className="text-muted-foreground text-xs">
            {t('Assigned means the devices of this group are meant to receive these policies. No device has received or applied them yet: delivery needs the ClassGuard agent.')}
          </p>
        </>
      )}
    </Card>
  );
}

async function allPolicies(signal: AbortSignal): Promise<ListedPolicy[]> {
  const items: ListedPolicy[] = [];
  let cursor: string | undefined;
  do {
    const page = await api.policies(cursor, signal);
    items.push(...page.items);
    cursor = page.nextCursor ?? undefined;
  } while (cursor);
  return items;
}

function DeleteDialog({ group, onClose, onStale }: { group: Group; onClose: () => void; onStale: () => void }) {
  const toast = useToast();
  const navigate = useNavigate();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [confirmed, setConfirmed] = useState(false);
  const policies = group.policies;

  async function onDelete() {
    setBusy(true);
    setError(null);
    try {
      await api.deleteGroup(group.id, policies.length > 0 && confirmed);
      toast('success', policies.length > 0 && confirmed
        ? t('Group {name} deleted; its policy assignments ended.', { name: group.name })
        : t('Group {name} deleted.', { name: group.name }));
      navigate('/groups', { replace: true });
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'state_conflict' && failure.field === 'confirm') {
        // A policy was assigned after this page loaded: the server refused (409 confirmation missing).
        setError(t('A policy was assigned to this group in the meantime. Check the list below and confirm again.'));
        setConfirmed(false);
        onStale();
      } else {
        setError(describeError(failure));
      }
      setBusy(false);
    }
  }

  return (
    <Dialog title={t('Delete group')} onClose={onClose} busy={busy}>
      <p>
        {split(group.deviceCount === 1
          ? t('Delete {name}? Its {count} membership are removed. The devices themselves are not changed.', { count: 1 })
          : t('Delete {name}? Its {count} memberships are removed. The devices themselves are not changed.', {
            count: group.deviceCount,
          }), '{name}', group.name)}
      </p>
      {policies.length > 0 && (
        <Alert variant="warning" role="alert">
          <p>
            {split(policies.length === 1
              ? t('This policy is assigned to the group: {names}. Deleting the group ends this assignment.')
              : t('These policies are assigned to the group: {names}. Deleting the group ends these assignments.'),
            '{names}', policies.join(', '))}
          </p>
          <label className="flex cursor-pointer items-center gap-2.5 rounded-md px-2 py-1.5 text-sm hover:bg-accent">
            <Checkbox type="checkbox" checked={confirmed} onChange={(e) => setConfirmed(e.target.checked)} />
            {policies.length === 1 ? t('End the policy assignment with the group') : t('End the policy assignments with the group')}
          </label>
        </Alert>
      )}
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy} data-autofocus>{t('Cancel')}</Button>
        <Button variant="destructive" onClick={onDelete}
          disabled={busy || (policies.length > 0 && !confirmed)}>
          {busy ? t('Deleting…') : t('Delete group')}
        </Button>
      </div>
    </Dialog>
  );
}

/** AC-09.2: the effect of a membership change before it is saved. Also used by the device page's dialog. */
export function PreviewText({ preview }: { preview: MemberChange }) {
  return (
    <Alert as="p" role="status">
      {preview.affectedDevices === 0
        ? t('Nothing would change.')
        : preview.affectedDevices === 1
          ? t('{count} device would change.', { count: 1 })
          : t('{count} devices would change.', { count: preview.affectedDevices })}{' '}
      {t('Affected policies: {names}.', {
        names: preview.affectedPolicies.length === 0 ? t('none') : preview.affectedPolicies.join(', '),
      })}
    </Alert>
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
      setError(t('Choose at least one device.'));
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
      toast('success', answer.changed
        ? t('{count} added to {name}.', { count: answer.affectedDevices, name: group.name })
        : t('Nothing changed.'));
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
    <Dialog title={t('Add devices to {name}', { name: group.name })} onClose={onClose} busy={busy}>
      <form
        className="flex gap-1.5"
        onSubmit={(e) => {
          e.preventDefault();
          setQuery(search.trim());
        }}
      >
        <label className="sr-only" htmlFor="member-search">{t('Search devices')}</label>
        <Input id="member-search" type="search" placeholder={t('Search by name')} maxLength={100} value={search}
          onChange={(e) => setSearch(e.target.value)} />
        <Button variant="outline" type="submit">{t('Search')}</Button>
      </form>
      <div className="my-3 max-h-64 overflow-auto rounded-lg border p-1.5">
        {candidates.loading ? (
          <Loading label={t('Loading devices')} />
        ) : candidates.error ? (
          <FormError>{describeError(candidates.error)}</FormError>
        ) : offered.length === 0 ? (
          <p className="text-muted-foreground">{t('No pending or active device found. Devices appear after the agent enrolls them.')}</p>
        ) : (
          offered.map((d) => (
            <label key={d.id} className="flex cursor-pointer items-center gap-2.5 rounded-md px-2 py-1.5 text-sm hover:bg-accent">
              <Checkbox type="checkbox" checked={chosen.has(d.id)} onChange={(e) => toggle(d, e.target.checked)} />
              {d.name} <span className="text-muted-foreground text-xs">{osLabel(d.os)}</span>
            </label>
          ))
        )}
      </div>
      {preview && <PreviewText preview={preview} />}
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy}>{t('Cancel')}</Button>
        {preview ? (
          <Button onClick={onConfirm} disabled={busy || preview.affectedDevices === 0}>
            {busy ? t('Adding…') : t('Confirm')}
          </Button>
        ) : (
          <Button onClick={onPreview} disabled={busy}>
            {busy ? t('Checking…') : t('Preview ({count})', { count: chosen.size })}
          </Button>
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
  const ids = devices.map((d) => d.id);
  // AC-09.2: before saving, show the affected policies and the number of devices (preview, nothing changes).
  const preview = useLoad(() => api.changeMembers(group.id, { remove: ids, previewOnly: true }), [group.id, ids.join(",")]);

  async function onRemove() {
    setBusy(true);
    setError(null);
    try {
      const answer = await api.changeMembers(group.id, { remove: ids });
      toast('success', t('{count} removed from {name}.', { count: answer.affectedDevices, name: group.name }));
      onDone();
      onClose();
    } catch (failure) {
      setError(describeError(failure));
      setBusy(false);
    }
  }

  const policies = preview.data?.affectedPolicies ?? [];
  return (
    <Dialog title={t('Remove from group')} onClose={onClose} busy={busy}>
      <p>{split(t('Remove these devices from {name}? The devices themselves are not changed.'), '{name}', group.name)}</p>
      <ul>{devices.map((d) => <li key={d.id}>{d.name}</li>)}</ul>
      {preview.loading && <Loading label={t('Checking the effect')} />}
      {preview.error !== null && <FormError>{describeError(preview.error)}</FormError>}
      {preview.data && <PreviewText preview={preview.data} />}
      {preview.data && policies.length > 0 && preview.data.affectedDevices > 0 && (
        <Alert as="p" variant="warning">
          {t('After removal, these devices are no longer meant to receive {names} through this group (they may still get a policy through another group).', { names: policies.join(', ') })}
        </Alert>
      )}
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy} data-autofocus>{t('Cancel')}</Button>
        <Button variant="destructive" onClick={onRemove} disabled={busy || !preview.data}>
          {busy ? t('Removing…') : t('Remove')}
        </Button>
      </div>
    </Dialog>
  );
}
