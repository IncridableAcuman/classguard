import { useState, type FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError, request } from '../api/client';
import type { DepartmentDetails } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { Dialog } from '../components/Dialog';
import { useToast } from '../components/Toasts';
import { groupNameProblem } from '../groupName';
import { FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Card, CardHeader } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { NativeSelect } from '../components/ui/native-select';
import { Textarea } from '../components/ui/textarea';
import { Breadcrumb, PageActions, PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { t } from '../i18n';

interface ListedUser { id: string; name: string; email: string; state: string }

/** One department (D-190): name and description, its rooms (group.manage) and its staff (user.manage). */
export function DepartmentDetailsPage() {
  const { id = '' } = useParams();
  const { can } = useAuth();
  const manage = can('group.manage');
  const people = can('user.manage');
  const navigate = useNavigate();
  const toast = useToast();
  const [open, setOpen] = useState<null | 'edit' | 'delete'>(null);
  const department = useLoad((signal) => api.department(id, signal).catch((e: unknown) => {
    if (e instanceof ApiError && e.status === 404) return null;
    throw e;
  }), [id]);
  const branches = useLoad((signal) => api.branches(signal), []);
  const users = useLoad((signal) => people
    ? request<{ items: ListedUser[] }>('/api/v1/users', { query: { limit: 200 }, signal })
    : Promise.resolve({ items: [] as ListedUser[] }), [people]);

  if (department.loading && !department.data) return <Loading label={t('Loading department')} />;
  if (department.error) return <ErrorState page message={describeError(department.error)} onRetry={department.reload} />;
  const d = department.data;
  if (!d) return <ErrorState page title={t('Department not found')} message={t('This department does not exist or was deleted.')} />;

  async function change(kind: 'rooms' | 'members', change: { add?: string[]; remove?: string[] }, done: string) {
    try {
      await (kind === 'rooms' ? api.changeDepartmentRooms(id, change) : api.changeDepartmentMembers(id, change));
      toast('success', done);
    } catch (failure) {
      toast('error', failure instanceof ApiError && failure.code === 'state_conflict'
        ? t('A disabled user cannot be added.') : describeError(failure));
    }
    department.reload();
  }

  const inDepartment = new Set(d.rooms.map((r) => r.id));
  const freeRooms = (branches.data?.items ?? []).flatMap((b) =>
    b.rooms.filter((r) => !inDepartment.has(r.id)).map((r) => ({ id: r.id, label: `${b.name} / ${r.name}`, other: !!r.departmentId })));
  const members = new Set((d.members ?? []).map((m) => m.id));
  const freeUsers = (users.data?.items ?? []).filter((u) => u.state === 'active' && !members.has(u.id));

  return (
    <section aria-labelledby="department-title">
      <Breadcrumb><Link to="/departments">{t('Departments')}</Link> / {d.name}</Breadcrumb>
      <PageHeader>
        <div>
          <h1 id="department-title">{d.name}</h1>
          <p className="text-muted-foreground whitespace-pre-line">{d.description || t('No description.')}</p>
        </div>
        {manage && (
          <PageActions>
            <Button variant="outline" onClick={() => setOpen('edit')}>{t('Edit…')}</Button>
            <Button variant="destructive" onClick={() => setOpen('delete')}>{t('Delete…')}</Button>
          </PageActions>
        )}
      </PageHeader>

      <Card as="section" className="mt-5" aria-labelledby="department-rooms-title">
        <CardHeader><h2 id="department-rooms-title">{t('Rooms ({count})', { count: d.rooms.length })}</h2></CardHeader>
        {manage && (
          <AddPicker label={t('Add room')} options={freeRooms.map((r) => ({ id: r.id,
            label: r.other ? t('{name} (moves from another department)', { name: r.label }) : r.label }))}
            onAdd={(roomId, label) => change('rooms', { add: [roomId] }, t('{name} added.', { name: label }))} />
        )}
        {d.rooms.length === 0 ? (
          <EmptyState title={t('No rooms in this department')} />
        ) : (
          <Table>
            <TableHeader><TableRow>
              <TableHead scope="col">{t('Branch')}</TableHead><TableHead scope="col">{t('Room')}</TableHead>
              {manage && <TableHead scope="col"><span className="sr-only">{t('Actions')}</span></TableHead>}
            </TableRow></TableHeader>
            <TableBody>
              {d.rooms.map((r) => (
                <TableRow key={r.id}>
                  <TableCell>{r.branchName}</TableCell>
                  <TableCell><Link to={`/rooms/${r.id}`}>{r.name}</Link></TableCell>
                  {manage && <TableCell>
                    <Button size="sm" variant="outline" aria-label={t('Remove {name} from the department', { name: r.name })}
                      onClick={() => change('rooms', { remove: [r.id] }, t('{name} removed.', { name: r.name }))}>
                      {t('Remove')}
                    </Button>
                  </TableCell>}
                </TableRow>
              ))}
            </TableBody>
          </Table>
        )}
      </Card>

      <Card as="section" className="mt-5" aria-labelledby="department-staff-title">
        <CardHeader><h2 id="department-staff-title">{t('Staff ({count})', { count: d.memberCount })}</h2></CardHeader>
        {d.members === null ? (
          <p className="text-sm text-muted-foreground">{t('Only an owner (user management) sees and changes the staff.')}</p>
        ) : (
          <>
            <AddPicker label={t('Add person')} options={freeUsers.map((u) => ({ id: u.id, label: `${u.name} (${u.email})` }))}
              onAdd={(userId, label) => change('members', { add: [userId] }, t('{name} added.', { name: label }))} />
            {d.members.length === 0 ? (
              <EmptyState title={t('Nobody in this department')} />
            ) : (
              <Table>
                <TableHeader><TableRow>
                  <TableHead scope="col">{t('Name')}</TableHead><TableHead scope="col">{t('Email')}</TableHead>
                  <TableHead scope="col"><span className="sr-only">{t('Actions')}</span></TableHead>
                </TableRow></TableHeader>
                <TableBody>
                  {d.members.map((m) => (
                    <TableRow key={m.id}>
                      <TableCell>{m.name}</TableCell>
                      <TableCell>{m.email}</TableCell>
                      <TableCell>
                        <Button size="sm" variant="outline" aria-label={t('Remove {name} from the department', { name: m.name })}
                          onClick={() => change('members', { remove: [m.id] }, t('{name} removed.', { name: m.name }))}>
                          {t('Remove')}
                        </Button>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            )}
          </>
        )}
      </Card>

      {open === 'edit' && <EditDialog department={d} onClose={() => setOpen(null)} onDone={department.reload} />}
      {open === 'delete' && (
        <DeleteDialog department={d} onClose={() => setOpen(null)}
          onDone={() => { toast('success', t('Department {name} deleted.', { name: d.name })); navigate('/departments'); }} />
      )}
    </section>
  );
}

function AddPicker({ label, options, onAdd }: {
  label: string; options: { id: string; label: string }[]; onAdd: (id: string, label: string) => Promise<void>;
}) {
  const [chosen, setChosen] = useState('');
  const [busy, setBusy] = useState(false);
  const option = options.find((o) => o.id === chosen);
  return (
    <div className="mb-3 flex flex-wrap items-end gap-2">
      <Field className="mb-0 min-w-64 flex-1">
        <span>{label}</span>
        <NativeSelect value={chosen} onChange={(e) => setChosen(e.target.value)} disabled={busy || options.length === 0}>
          <option value="">{options.length === 0 ? t('Nothing left to add') : t('Choose…')}</option>
          {options.map((o) => <option key={o.id} value={o.id}>{o.label}</option>)}
        </NativeSelect>
      </Field>
      <Button disabled={!option || busy} onClick={async () => {
        if (!option) return;
        setBusy(true);
        await onAdd(option.id, option.label);
        setChosen('');
        setBusy(false);
      }}>{t('Add')}</Button>
    </div>
  );
}

function EditDialog({ department, onClose, onDone }: { department: DepartmentDetails; onClose: () => void; onDone: () => void }) {
  const toast = useToast();
  const [name, setName] = useState(department.name);
  const [description, setDescription] = useState(department.description);
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const issue = groupNameProblem(name) ?? (description.trim() !== description || description.length > 500
      ? t('The description has at most 500 characters and no spaces at its start or end.') : null);
    setProblem(issue);
    if (issue) return;
    setBusy(true);
    try {
      await api.changeDepartment(department.id, name, description, department.revision);
      toast('success', t('Department saved.'));
      onDone();
      onClose();
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'old_revision') onDone();
      setProblem(failure instanceof ApiError && failure.code === 'already_exists'
        ? t('Another department has this name.') : describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog title={t('Edit department')} onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        <Field>
          <span>{t('Name')}</span>
          <Input value={name} maxLength={100} onChange={(e) => setName(e.target.value)} />
        </Field>
        <Field>
          <span>{t('Description (optional)')}</span>
          <Textarea value={description} maxLength={500} rows={4} onChange={(e) => setDescription(e.target.value)} />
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

function DeleteDialog({ department, onClose, onDone }: { department: DepartmentDetails; onClose: () => void; onDone: () => void }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  // One sentence for the translation; the name is shown in bold where {name} stands.
  const [before, after = ''] = t(
    'Delete {name}? Its {rooms} rooms and {people} people stay; they are only no longer in a department.',
    { rooms: department.roomCount, people: department.memberCount },
  ).split('{name}');
  return (
    <Dialog title={t('Delete department')} onClose={onClose} busy={busy}>
      <p>
        {before}<strong>{department.name}</strong>{after}
      </p>
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy} data-autofocus>{t('Cancel')}</Button>
        <Button variant="destructive" disabled={busy} onClick={async () => {
          setBusy(true);
          try {
            await api.deleteDepartment(department.id);
            onDone();
          } catch (failure) {
            setError(describeError(failure));
            setBusy(false);
          }
        }}>{busy ? t('Deleting…') : t('Delete department')}</Button>
      </div>
    </Dialog>
  );
}
