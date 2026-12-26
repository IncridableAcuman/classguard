import { useState, type FormEvent } from 'react';
import { Check, Lock, Minus, Pencil, Plus, ShieldCheck, Trash2, Users } from 'lucide-react';
import { ApiError, describeError } from '../api/client';
import type { CustomRole, Roles } from '../api/users';
import { ROLE_LABEL, usersApi } from '../api/users';
import { useAuth } from '../auth/AuthContext';
import { Dialog } from '../components/Dialog';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { useLoad } from '../components/useLoad';
import { Alert, FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card, CardDescription, CardHeader } from '../components/ui/card';
import { Checkbox } from '../components/ui/checkbox';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { PageActions, PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { cn } from '../lib/utils';

/** The organization's permission codes in reading order, with what each allows (SRS §5, D-185). */
const PERMISSIONS: { area: string; items: { code: string; label: string; text: string }[] }[] = [
  {
    area: 'Devices',
    items: [
      { code: 'device.read', label: 'See devices', text: 'Devices, rooms, structure, their state and history.' },
      { code: 'device.enroll', label: 'Enroll devices', text: 'Create enrollment tokens for new computers.' },
      { code: 'device.manage', label: 'Manage devices', text: 'Rooms and places of computers, revoke and retire.' },
      { code: 'group.manage', label: 'Manage groups', text: 'Create groups and change their members.' },
    ],
  },
  {
    area: 'Protection',
    items: [
      { code: 'policy.read', label: 'See rules and policies', text: 'Website rules, timetables and policies.' },
      { code: 'policy.manage', label: 'Manage rules and policies', text: 'Change, publish and assign them.' },
    ],
  },
  {
    area: 'Administration',
    items: [
      { code: 'user.manage', label: 'Manage users', text: 'Invite people, change their role and scope.' },
      { code: 'audit.read', label: 'Read the audit log', text: 'Who changed what, and when.' },
      { code: 'data.export', label: 'Export data', text: 'Download reports and records.' },
    ],
  },
];

const ALL_CODES = PERMISSIONS.flatMap((g) => g.items.map((i) => i.code));
const LABEL = Object.fromEntries(PERMISSIONS.flatMap((g) => g.items.map((i) => [i.code, i.label])));

/** A managing permission brings its reading permission (D-188); the server stores both. */
const IMPLIES: Record<string, string> = {
  'device.enroll': 'device.read',
  'device.manage': 'device.read',
  'group.manage': 'device.read',
  'policy.manage': 'policy.read',
};

export function withImplied(codes: Iterable<string>): Set<string> {
  const all = new Set(codes);
  for (const c of [...all]) if (IMPLIES[c]) all.add(IMPLIES[c]);
  return all;
}

function roleError(failure: unknown): string {
  if (failure instanceof ApiError) {
    if (failure.code === 'already_exists') return 'A role with this name already exists (capital letters do not count).';
    if (failure.code === 'state_conflict')
      return 'This role is still given to users or open invitations, or the organization already has 50 roles.';
    if (failure.code === 'permission_missing') return 'You cannot give permissions you do not hold yourself. Nothing was changed.';
    if (failure.code === 'old_revision') return 'Someone else changed this role meanwhile. The list was reloaded; try again.';
    if (failure.code === 'invalid_value' && failure.field === 'name') return 'The name needs 1 to 60 characters, without leading or trailing spaces.';
    if (failure.code === 'invalid_value' && failure.field === 'permissions') return 'Choose at least one permission.';
  }
  return describeError(failure);
}

/**
 * Roles (map sections 2.10 and 2.11): the built-in roles and the organization's own custom roles. A custom role is a
 * name and a set of permissions; a change applies to all its users at their next request.
 */
export function RolesPage() {
  const { me } = useAuth();
  const [version, setVersion] = useState(0);
  const [open, setOpen] = useState<null | { kind: 'edit'; role: CustomRole | null } | { kind: 'delete'; role: CustomRole }>(null);
  const roles = useLoad((signal) => usersApi.roles(signal), [version]);
  const refresh = () => setVersion((v) => v + 1);
  const scope = (me as unknown as { scope?: { organizationWide: boolean } } | null)?.scope;
  const wholeOrganization = scope?.organizationWide ?? true;
  const mine = new Set(me?.permissions ?? []);

  return (
    <section aria-labelledby="roles-title">
      <PageHeader>
        <div>
          <h1 id="roles-title">Roles</h1>
          <p className="text-muted-foreground">
            A role decides what a person may do. Build your own roles from single permissions next to the built-in ones.
          </p>
        </div>
        <PageActions>
          <Button
            onClick={() => setOpen({ kind: 'edit', role: null })}
            disabled={!wholeOrganization}
            title={wholeOrganization ? undefined : 'Only users of the whole organization change roles'}
          >
            <Plus aria-hidden="true" />
            New role…
          </Button>
        </PageActions>
      </PageHeader>

      {!wholeOrganization && (
        <Alert>Your scope is limited to some branches or rooms, so you can read roles but not change them.</Alert>
      )}

      {roles.loading && !roles.data ? (
        <Loading label="Loading roles" />
      ) : roles.error ? (
        <ErrorState message={describeError(roles.error)} onRetry={roles.reload} />
      ) : roles.data ? (
        <>
          <h2 className="mt-2 mb-3 text-sm font-semibold tracking-wider text-muted-foreground uppercase">Custom roles</h2>
          {roles.data.custom.length === 0 ? (
            <EmptyState title="No custom roles yet">
              Create one when a built-in role gives too much or too little, for example a lab assistant who only enrolls computers.
            </EmptyState>
          ) : (
            <div className="grid grid-cols-1 gap-4 md:grid-cols-2 xl:grid-cols-3">
              {roles.data.custom.map((r) => (
                <RoleCard
                  key={r.id}
                  role={r}
                  canChange={wholeOrganization && r.grantable}
                  onEdit={() => setOpen({ kind: 'edit', role: r })}
                  onDelete={() => setOpen({ kind: 'delete', role: r })}
                />
              ))}
            </div>
          )}

          <h2 className="mt-8 mb-3 text-sm font-semibold tracking-wider text-muted-foreground uppercase">Compare roles</h2>
          <Matrix roles={roles.data} />
        </>
      ) : null}

      {open?.kind === 'edit' && (
        <RoleDialog
          role={open.role}
          mine={mine}
          onClose={() => setOpen(null)}
          onDone={() => {
            setOpen(null);
            refresh();
          }}
          onStale={refresh}
        />
      )}
      {open?.kind === 'delete' && (
        <DeleteDialog
          role={open.role}
          onClose={() => setOpen(null)}
          onDone={() => {
            setOpen(null);
            refresh();
          }}
        />
      )}
    </section>
  );
}

function RoleCard({ role, canChange, onEdit, onDelete }: { role: CustomRole; canChange: boolean; onEdit: () => void; onDelete: () => void }) {
  return (
    <Card as="section" aria-labelledby={`role-${role.id}`} className="flex flex-col">
      <CardHeader className="mb-2 items-start">
        <div className="min-w-0">
          <h3 id={`role-${role.id}`} className="truncate text-base font-semibold">{role.name}</h3>
          <p className="mt-1 flex items-center gap-1.5 text-xs text-muted-foreground">
            <Users className="size-3.5" aria-hidden="true" />
            {role.users === 1 ? '1 user' : `${role.users} users`}
          </p>
        </div>
        {!role.grantable && (
          <Badge variant="outline" title="This role holds permissions you do not have">
            <Lock aria-hidden="true" />
            Beyond yours
          </Badge>
        )}
      </CardHeader>
      <ul className="m-0 mb-4 flex list-none flex-wrap gap-1.5 p-0" aria-label={`Permissions of ${role.name}`}>
        {ALL_CODES.filter((c) => role.permissions.includes(c)).map((c) => (
          <li key={c}>
            <Badge variant="info">{LABEL[c] ?? c}</Badge>
          </li>
        ))}
      </ul>
      <div className="mt-auto flex gap-2">
        <Button variant="outline" size="sm" onClick={onEdit} disabled={!canChange} aria-label={`Edit ${role.name}`}>
          <Pencil aria-hidden="true" />
          Edit
        </Button>
        <Button
          variant="ghost"
          size="sm"
          className="text-destructive hover:bg-destructive/10 hover:text-destructive"
          onClick={onDelete}
          disabled={!canChange}
          aria-label={`Delete ${role.name}`}
        >
          <Trash2 aria-hidden="true" />
          Delete
        </Button>
      </div>
    </Card>
  );
}

/** Every role against every permission, so the difference between roles is visible at a glance. */
function Matrix({ roles }: { roles: Roles }) {
  const columns = [
    ...roles.builtIn.map((b) => ({ key: b.role, name: ROLE_LABEL[b.role] ?? b.role, builtIn: true, permissions: new Set(b.permissions) })),
    ...roles.custom.map((c) => ({ key: c.id, name: c.name, builtIn: false, permissions: new Set(c.permissions) })),
  ];
  return (
    <Table aria-label="Permissions of every role">
      <TableHeader>
        <TableRow>
          <TableHead scope="col">Permission</TableHead>
          {columns.map((c) => (
            <TableHead key={c.key} scope="col" className="text-center normal-case tracking-normal">
              <span className="inline-flex items-center gap-1">
                {c.builtIn && <ShieldCheck className="size-3.5" aria-hidden="true" />}
                {c.name}
              </span>
            </TableHead>
          ))}
        </TableRow>
      </TableHeader>
      <TableBody>
        {PERMISSIONS.map((group) => (
          <MatrixGroup key={group.area} group={group} columns={columns} />
        ))}
      </TableBody>
    </Table>
  );
}

function MatrixGroup({
  group,
  columns,
}: {
  group: (typeof PERMISSIONS)[number];
  columns: { key: string; name: string; permissions: Set<string> }[];
}) {
  return (
    <>
      <TableRow className="bg-muted/30 hover:bg-muted/30">
        <TableCell colSpan={columns.length + 1} className="py-2 text-xs font-semibold tracking-wider text-muted-foreground uppercase">
          {group.area}
        </TableCell>
      </TableRow>
      {group.items.map((p) => (
        <TableRow key={p.code}>
          <TableCell>
            <span className="font-medium">{p.label}</span>
            <span className="block text-xs text-muted-foreground">{p.text}</span>
          </TableCell>
          {columns.map((c) => (
            <TableCell key={c.key} className="text-center">
              {c.permissions.has(p.code) ? (
                <Check className="inline size-4 text-success" aria-label={`${c.name}: yes`} />
              ) : (
                <Minus className="inline size-4 text-muted-foreground/40" aria-label={`${c.name}: no`} />
              )}
            </TableCell>
          ))}
        </TableRow>
      ))}
    </>
  );
}

/** Create or change a custom role: a name and permissions the actor holds (D-187). */
function RoleDialog({
  role,
  mine,
  onClose,
  onDone,
  onStale,
}: {
  role: CustomRole | null;
  mine: Set<string>;
  onClose: () => void;
  onDone: () => void;
  onStale: () => void;
}) {
  const toast = useToast();
  const [name, setName] = useState(role?.name ?? '');
  const [chosen, setChosen] = useState<Set<string>>(new Set(role?.permissions ?? []));
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const effective = withImplied(chosen);

  function toggle(code: string, on: boolean) {
    const next = new Set(chosen);
    if (on) next.add(code);
    else next.delete(code);
    setChosen(next);
  }

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const trimmed = name.trim();
    if (!trimmed || trimmed.length > 60) {
      setError('The name needs 1 to 60 characters.');
      return;
    }
    if (effective.size === 0) {
      setError('Choose at least one permission.');
      return;
    }
    setBusy(true);
    setError(null);
    const permissions = ALL_CODES.filter((c) => effective.has(c));
    try {
      if (role) {
        await usersApi.changeRole(role.id, trimmed, permissions, role.revision);
        toast('success', role.users > 0 ? `Role ${trimmed} changed for its ${role.users} ${role.users === 1 ? 'user' : 'users'}.` : `Role ${trimmed} changed.`);
      } else {
        await usersApi.createRole(trimmed, permissions);
        toast('success', `Role ${trimmed} created.`);
      }
      onDone();
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'old_revision') onStale();
      setError(roleError(failure));
      setBusy(false);
    }
  }

  return (
    <Dialog title={role ? `Edit role ${role.name}` : 'New role'} onClose={onClose} busy={busy} size="lg">
      <form onSubmit={onSubmit} noValidate aria-label={role ? 'Edit role' : 'New role'}>
        <Field>
          <span>Name</span>
          <Input value={name} onChange={(e) => setName(e.target.value)} maxLength={60} placeholder="Lab assistant" />
        </Field>
        {role && role.users > 0 && (
          <Alert variant="warning">
            {role.users === 1 ? '1 user has' : `${role.users} users have`} this role. A change applies to them at their next step in the console.
          </Alert>
        )}
        <fieldset className="m-0 border-0 p-0">
          <legend className="mb-2 text-sm font-medium">Permissions</legend>
          <div className="grid gap-3 md:grid-cols-3">
            {PERMISSIONS.map((group) => (
              <div key={group.area} className="rounded-xl border p-3">
                <p className="mb-2 text-xs font-semibold tracking-wider text-muted-foreground uppercase">{group.area}</p>
                <div className="flex flex-col gap-1">
                  {group.items.map((p) => {
                    const implied = !chosen.has(p.code) && effective.has(p.code);
                    const notMine = !mine.has(p.code);
                    return (
                      <label
                        key={p.code}
                        className={cn(
                          'flex cursor-pointer items-start gap-2.5 rounded-lg p-2 text-sm transition-colors hover:bg-accent',
                          effective.has(p.code) && 'bg-primary/5',
                          (implied || notMine) && 'cursor-not-allowed',
                          notMine && 'opacity-50',
                        )}
                      >
                        <Checkbox
                          className="mt-0.5"
                          checked={effective.has(p.code)}
                          disabled={implied || notMine || busy}
                          onChange={(e) => toggle(p.code, e.target.checked)}
                        />
                        <span>
                          <span className="block font-medium">{p.label}</span>
                          <span className="block text-xs text-muted-foreground">
                            {notMine ? 'You do not hold this permission.' : implied ? 'Comes with a managing permission.' : p.text}
                          </span>
                        </span>
                      </label>
                    );
                  })}
                </div>
              </div>
            ))}
          </div>
        </fieldset>
        <CardDescription className="mt-3">
          {effective.size === 0 ? 'No permission chosen.' : `${effective.size} ${effective.size === 1 ? 'permission' : 'permissions'}.`} Where
          a person works is set per user on the Users page.
        </CardDescription>
        {error && <FormError>{error}</FormError>}
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <Button variant="outline" onClick={onClose} disabled={busy}>
            Cancel
          </Button>
          <Button type="submit" disabled={busy}>
            {busy ? 'Saving…' : role ? 'Save role' : 'Create role'}
          </Button>
        </div>
      </form>
    </Dialog>
  );
}

function DeleteDialog({ role, onClose, onDone }: { role: CustomRole; onClose: () => void; onDone: () => void }) {
  const toast = useToast();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  async function onDelete() {
    setBusy(true);
    setError(null);
    try {
      await usersApi.deleteRole(role.id);
      toast('success', `Role ${role.name} deleted.`);
      onDone();
    } catch (failure) {
      setError(roleError(failure));
      setBusy(false);
    }
  }
  return (
    <Dialog title="Delete role" onClose={onClose} busy={busy}>
      <p>
        Delete <strong>{role.name}</strong>? This cannot be undone.
      </p>
      {role.users > 0 && (
        <Alert variant="warning">
          {role.users === 1 ? '1 user has' : `${role.users} users have`} this role. Give them another role on the Users page first; the server
          refuses to delete a role in use.
        </Alert>
      )}
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy} data-autofocus>
          Keep role
        </Button>
        <Button variant="destructive" onClick={onDelete} disabled={busy}>
          {busy ? 'Deleting…' : 'Delete role'}
        </Button>
      </div>
    </Dialog>
  );
}
