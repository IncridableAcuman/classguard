import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { Branch, Department } from '../api/types';
import { BuildingsPanel, placeLabel } from './BuildingsPanel';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { Dialog } from '../components/Dialog';
import { useToast } from '../components/Toasts';
import { groupNameProblem } from '../groupName';
import { Alert, FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Card, CardHeader } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { PageActions, PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { t } from '../i18n';

/**
 * Branches and their rooms (classroom track C-1, GET /api/v1/branches), with the optional buildings and floors of a
 * branch and the department of each room (map section 3, D-189, D-190). Each room collects the computers of one
 * classroom; a computer is in at most one room.
 */
export function RoomsPage() {
  const { can } = useAuth();
  const manage = can('group.manage');
  const branches = useLoad((signal) => api.branches(signal), []);
  const departments = useLoad((signal) => api.departments(signal), []);

  return (
    <section aria-labelledby="rooms-title">
      <PageHeader>
        <div>
          <h1 id="rooms-title">{t('Rooms')}</h1>
          <p className="text-muted-foreground">{t('Branches and their classrooms. Each computer belongs to at most one room.')}</p>
        </div>
      </PageHeader>

      {manage && <NameForm label={t('New branch name')} button={t('Create branch')} aria={t('Create branch')}
        create={(name) => api.createBranch(name).then((b) => t('Branch {name} created.', { name: b.name }))}
        taken={t('A branch with this name already exists (capital letters do not matter).')}
        onDone={branches.reload} />}

      {branches.loading && !branches.data ? (
        <Loading label={t('Loading rooms')} />
      ) : branches.error ? (
        <ErrorState message={describeError(branches.error)} onRetry={branches.reload} />
      ) : branches.data && branches.data.items.length === 0 ? (
        <EmptyState title={t('No branches yet')}>
          {manage ? t('Create the first branch above, then add its rooms.') : t('An administrator can create branches and rooms.')}
        </EmptyState>
      ) : (
        branches.data?.items.map((b) => <BranchCard key={b.id} branch={b} manage={manage} onChange={branches.reload}
          departments={departments.data?.items ?? []} />)
      )}
    </section>
  );
}

function BranchCard({ branch, manage, onChange, departments }: {
  branch: Branch; manage: boolean; onChange: () => void; departments: Department[];
}) {
  const [open, setOpen] = useState<null | 'rename' | 'delete'>(null);
  const titleId = `branch-${branch.id}`;
  return (
    <Card as="section" className="mt-5" aria-labelledby={titleId}>
      <CardHeader>
        <h2 id={titleId}>{branch.name}</h2>
        {manage && (
          <PageActions>
            <Button variant="outline" onClick={() => setOpen('rename')}
              aria-label={t('Rename branch {name}', { name: branch.name })}>{t('Rename…')}</Button>
            <Button variant="destructive" onClick={() => setOpen('delete')}
              aria-label={t('Delete branch {name}', { name: branch.name })}>{t('Delete…')}</Button>
          </PageActions>
        )}
      </CardHeader>
      <BuildingsPanel branch={branch} manage={manage} onChange={onChange} />
      {branch.rooms.length === 0 ? (
        <p className="text-muted-foreground">{t('No rooms in this branch yet.')}</p>
      ) : (
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead scope="col">{t('Room')}</TableHead>
              {(branch.buildings?.length ?? 0) > 0 && <TableHead scope="col">{t('Building · floor')}</TableHead>}
              <TableHead scope="col">{t('Department')}</TableHead>
              <TableHead scope="col">{t('Computers')}</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {branch.rooms.map((r) => (
              <TableRow key={r.id}>
                <TableCell><Link to={`/rooms/${r.id}`}>{r.name}</Link></TableCell>
                {(branch.buildings?.length ?? 0) > 0 && <TableCell>{placeLabel(branch, r.buildingId, r.floorId)}</TableCell>}
                <TableCell>{departments.find((d) => d.id === r.departmentId)?.name ?? '—'}</TableCell>
                <TableCell>{r.deviceCount}</TableCell>
              </TableRow>
            ))}
          </TableBody>
      </Table>
      )}
      {manage && <NameForm label={t('New room in {name}', { name: branch.name })} button={t('Add room')}
        aria={t('Add room to {name}', { name: branch.name })}
        create={(name) => api.createRoom(branch.id, name)
          .then((r) => t('Room {room} added to {branch}.', { room: r.name, branch: branch.name }))}
        taken={t('This branch already has a room with this name.')} onDone={onChange} />}
      {open === 'rename' && (
        <RenameDialog title={t('Rename branch')} name={branch.name} onClose={() => setOpen(null)} onDone={onChange}
          save={(name) => api.renameBranch(branch.id, name, branch.revision).then(() => t('Branch renamed to {name}.', { name }))}
          taken={t('Another branch already has this name.')} />
      )}
      {open === 'delete' && <DeleteBranchDialog branch={branch} onClose={() => setOpen(null)} onDone={onChange} />}
    </Card>
  );
}

/** A one-field form that creates a branch or a room; the server's 409 already_exists shows `taken`. */
function NameForm({ label, button, aria, create, taken, onDone }: {
  label: string;
  button: string;
  aria: string;
  create: (name: string) => Promise<string>;
  taken: string;
  onDone: () => void;
}) {
  const toast = useToast();
  const [name, setName] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const issue = groupNameProblem(name);
    setProblem(issue);
    if (issue) return;
    setBusy(true);
    try {
      toast('success', await create(name));
      setName('');
      onDone();
    } catch (failure) {
      setProblem(failure instanceof ApiError && failure.code === 'already_exists' ? taken : describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card as="form" className="mb-5 flex flex-wrap items-end gap-3 [&>label]:mb-0" onSubmit={onSubmit} noValidate aria-label={aria}>
      <Field className="min-w-56 flex-1">
        <span>{label}</span>
        <Input maxLength={100} value={name} onChange={(e) => setName(e.target.value)} aria-invalid={!!problem} />
      </Field>
      <Button type="submit" disabled={busy}>{busy ? t('Saving…') : button}</Button>
      {problem && <FormError className="basis-full">{problem}</FormError>}
    </Card>
  );
}

export function RenameDialog({ title, name: initial, save, taken, onClose, onDone }: {
  title: string;
  name: string;
  save: (name: string) => Promise<string>;
  taken: string;
  onClose: () => void;
  onDone: () => void;
}) {
  const toast = useToast();
  const [name, setName] = useState(initial);
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const issue = groupNameProblem(name);
    setProblem(issue);
    if (issue) return;
    setBusy(true);
    try {
      toast('success', await save(name));
      onDone();
      onClose();
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'old_revision') onDone();
      setProblem(failure instanceof ApiError && failure.code === 'already_exists' ? taken : describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog title={title} onClose={onClose} busy={busy}>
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

/** A translated sentence with {name} shown in bold. */
function withName(text: string, name: string) {
  const [before, after = ''] = text.split('{name}');
  return <>{before}<strong>{name}</strong>{after}</>;
}

function DeleteBranchDialog({ branch, onClose, onDone }: { branch: Branch; onClose: () => void; onDone: () => void }) {
  const toast = useToast();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const hasRooms = branch.rooms.length > 0;

  async function onDelete() {
    setBusy(true);
    setError(null);
    try {
      await api.deleteBranch(branch.id);
      toast('success', t('Branch {name} deleted.', { name: branch.name }));
      onDone();
      onClose();
    } catch (failure) {
      setError(failure instanceof ApiError && failure.field === 'rooms'
        ? t('Rooms were added to this branch in the meantime. Delete them first.')
        : describeError(failure));
      setBusy(false);
      onDone();
    }
  }

  return (
    <Dialog title={t('Delete branch')} onClose={onClose} busy={busy}>
      {hasRooms ? (
        <Alert as="p" variant="warning" role="alert">
          {withName(branch.rooms.length === 1
            ? t('{name} still has {count} room.', { count: 1 })
            : t('{name} still has {count} rooms.', { count: branch.rooms.length }), branch.name)}{' '}
          {t('Delete the rooms first.')}
        </Alert>
      ) : (
        <p>{withName(t('Delete {name}? It has no rooms.'), branch.name)}</p>
      )}
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy} data-autofocus>{t('Cancel')}</Button>
        <Button variant="destructive" onClick={onDelete} disabled={busy || hasRooms}>
          {busy ? t('Deleting…') : t('Delete branch')}
        </Button>
      </div>
    </Dialog>
  );
}
