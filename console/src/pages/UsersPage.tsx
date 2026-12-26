import { useMemo, useState, type FormEvent } from 'react';
import { History, KeyRound, LogOut, Search, ShieldCheck, Upload, UserCheck, UserPlus, UserX, Users } from 'lucide-react';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { OrgUser, Roles } from '../api/users';
import { detailsApi, roleName, scopeSummary, usersApi } from '../api/users';
import { WorkDetailsForm } from './WorkDetailsForm';
import { useAuth } from '../auth/AuthContext';
import { Dialog } from '../components/Dialog';
import { Pager } from '../components/Pager';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { useLoad } from '../components/useLoad';
import { dateTime } from '../format';
import { FormError } from '../components/ui/alert';
import { Avatar } from '../components/ui/avatar';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { PageActions, PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { Textarea } from '../components/ui/textarea';
import {
  OneTimePasswordPanel,
  RolePicker,
  roleChoice,
  roleFromChoice,
  ScopePicker,
  scopeDraftOf,
  scopeProblem,
  scopeRequestOf,
  type RoleChoice,
  type ScopeDraft,
} from './UserControls';

type Open = null | { kind: 'add' } | { kind: 'import' } | { kind: 'manage'; user: OrgUser };

/** What the server's refusals of a user change mean here (D-185 to D-187). */
function userError(failure: unknown): string {
  if (failure instanceof ApiError) {
    if (failure.code === 'permission_missing') return 'This is beyond your own permissions or scope. Nothing was changed.';
    if (failure.code === 'old_revision') return 'Someone else changed this user meanwhile. The list was reloaded; try again.';
    if (failure.code === 'state_conflict') return 'The last active owner cannot lose the owner role or be disabled.';
    if (failure.code === 'already_exists') return 'This e-mail address already has an account in this organization.';
    if (failure.code === 'not_found') return 'This user is not found, or is outside your scope.';
    if (failure.code === 'invalid_value' && failure.field === 'scope')
      return 'The server refused this scope: an owner works in the whole organization, and a limited scope needs 1 to 12 branches or rooms.';
    if (failure.code === 'invalid_value' && failure.field === 'email') return 'Enter a valid e-mail address.';
    if (failure.code === 'invalid_value' && failure.field === 'name') return 'Enter the person\'s name (at most 200 characters).';
  }
  return describeError(failure);
}

/**
 * Users of the organization (map section 4, FR-ORG-003): who works here, with which role and where. An administrator
 * creates each account with a one-time password (PO decision 2026-12-26: no sign-up, no invitation link); the person
 * replaces it at the first sign-in. The server decides every change again (D-187).
 */
export function UsersPage() {
  const { me } = useAuth();
  const [cursors, setCursors] = useState<(string | undefined)[]>([undefined]);
  const cursor = cursors[cursors.length - 1];
  const [version, setVersion] = useState(0);
  const [query, setQuery] = useState('');
  const [open, setOpen] = useState<Open>(null);
  const list = useLoad((signal) => usersApi.users(cursor, signal), [cursor, version]);
  const roles = useLoad((signal) => usersApi.roles(signal).catch(() => null), []);
  const branches = useLoad((signal) => api.branches(signal).then((a) => a.items).catch(() => []), []);
  const refresh = () => setVersion((v) => v + 1);

  const items = list.data?.items ?? [];
  const shown = useMemo(() => {
    const q = query.trim().toLowerCase();
    return q ? items.filter((u) => u.name.toLowerCase().includes(q) || u.email.toLowerCase().includes(q)) : items;
  }, [items, query]);
  const active = items.filter((u) => u.state === 'active').length;

  return (
    <section aria-labelledby="users-title">
      <PageHeader>
        <div>
          <h1 id="users-title">Users</h1>
          <p className="text-muted-foreground">
            People who work in the console: their role decides what they may do, their scope where.
          </p>
        </div>
        <PageActions>
          <Button variant="outline" onClick={() => setOpen({ kind: 'import' })}>
            <Upload aria-hidden="true" />
            Import…
          </Button>
          <Button onClick={() => setOpen({ kind: 'add' })}>
            <UserPlus aria-hidden="true" />
            Add user…
          </Button>
        </PageActions>
      </PageHeader>

      {list.data && (
        <div className="mb-5 grid grid-cols-1 gap-3 sm:grid-cols-3" aria-label="Summary">
          <Stat icon={Users} label={list.data.nextCursor ? 'Users on this page' : 'Users'} value={items.length} />
          <Stat icon={UserCheck} label="Active" value={active} tone="text-success" />
          <Stat icon={UserX} label="Disabled" value={items.length - active} tone="text-muted-foreground" />
        </div>
      )}

      <div className="mb-4 flex flex-wrap items-center gap-2 rounded-xl border bg-card/60 p-2 shadow-xs" role="search">
        <span className="relative">
          <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" aria-hidden="true" />
          <Input
            type="search"
            className="w-72 pl-9"
            placeholder="Search by name or e-mail"
            aria-label="Search users by name or e-mail"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
          />
        </span>
        {query && (
          <span className="text-sm text-muted-foreground">
            {shown.length} of {items.length} on this page
          </span>
        )}
      </div>

      {list.loading && !list.data ? (
        <Loading label="Loading users" />
      ) : list.error ? (
        <ErrorState message={userError(list.error)} onRetry={list.reload} />
      ) : shown.length === 0 ? (
        query ? (
          <EmptyState title="No user matches">Change the search text.</EmptyState>
        ) : (
          <EmptyState title="No users yet">Add the people who work with ClassGuard.</EmptyState>
        )
      ) : (
        <>
          <Table aria-busy={list.loading}>
            <TableHeader>
              <TableRow>
                <TableHead scope="col">User</TableHead>
                <TableHead scope="col">Role</TableHead>
                <TableHead scope="col">Scope</TableHead>
                <TableHead scope="col">State</TableHead>
                <TableHead scope="col"><span className="sr-only">Actions</span></TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {shown.map((u) => (
                <TableRow key={u.id}>
                  <TableCell>
                    <span className="flex items-center gap-3">
                      <Avatar name={u.name} className="size-8" />
                      <span className="min-w-0">
                        <span className="block font-medium">
                          {u.name}
                          {u.id === me?.user.id && <span className="ml-1.5 text-xs font-normal text-muted-foreground">(you)</span>}
                        </span>
                        <span className="block truncate text-xs text-muted-foreground">{u.email}</span>
                      </span>
                    </span>
                  </TableCell>
                  <TableCell>
                    <Badge variant={u.role === 'owner' ? 'info' : u.role === 'custom' ? 'warning' : 'neutral'}>
                      {u.role === 'owner' && <ShieldCheck aria-hidden="true" />}
                      {roleName(u)}
                    </Badge>
                  </TableCell>
                  <TableCell className="max-w-64 truncate text-muted-foreground" title={scopeSummary(u.scope)}>
                    {scopeSummary(u.scope)}
                  </TableCell>
                  <TableCell>
                    <Badge variant={u.state === 'active' ? 'success' : 'neutral'}>
                      {u.state === 'active' ? 'Active' : 'Disabled'}
                    </Badge>
                  </TableCell>
                  <TableCell className="text-right">
                    <Button
                      variant="outline"
                      size="sm"
                      disabled={!u.manageable}
                      title={u.manageable ? undefined : 'Beyond your own permissions or scope'}
                      aria-label={`Manage ${u.name}`}
                      onClick={() => setOpen({ kind: 'manage', user: u })}
                    >
                      Manage…
                    </Button>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
          <Pager
            page={cursors.length}
            hasPrevious={cursors.length > 1}
            hasNext={!!list.data?.nextCursor}
            disabled={list.loading}
            onPrevious={() => setCursors((c) => c.slice(0, -1))}
            onNext={() => setCursors((c) => [...c, list.data?.nextCursor ?? undefined])}
          />
        </>
      )}

      {open?.kind === 'add' && (
        <AddUserDialog roles={roles.data ?? null} branches={branches.data ?? []} onClose={() => setOpen(null)} onCreated={refresh} />
      )}
      {open?.kind === 'import' && (
        <ImportDialog roles={roles.data ?? null} branches={branches.data ?? []} onClose={() => setOpen(null)} onCreated={refresh} />
      )}
      {open?.kind === 'manage' && (
        <ManageDialog
          user={open.user}
          own={open.user.id === me?.user.id}
          roles={roles.data ?? null}
          branches={branches.data ?? []}
          onChanged={(u) => {
            setOpen({ kind: 'manage', user: u });
            refresh();
          }}
          onStale={refresh}
          onClose={() => setOpen(null)}
        />
      )}
    </section>
  );
}

function Stat({ icon: Icon, label, value, tone }: { icon: typeof Users; label: string; value: number; tone?: string }) {
  return (
    <Card className="flex items-center gap-4 p-4">
      <span className="inline-grid size-10 place-items-center rounded-xl bg-primary/10 text-primary">
        <Icon className="size-5" aria-hidden="true" />
      </span>
      <span>
        <span className={`block text-2xl font-semibold tracking-tight tabular-nums ${tone ?? ''}`}>{value}</span>
        <span className="block text-xs text-muted-foreground">{label}</span>
      </span>
    </Card>
  );
}

type BranchList = Awaited<ReturnType<typeof api.branches>>['items'];

/**
 * Add one person: e-mail, name, role and scope. The answer holds the one-time password, shown once; the person
 * replaces it at the first sign-in.
 */
function AddUserDialog({ roles, branches, onClose, onCreated }: {
  roles: Roles | null;
  branches: BranchList;
  onClose: () => void;
  onCreated?: () => void;
}) {
  const toast = useToast();
  const { me } = useAuth();
  const [email, setEmail] = useState('');
  const [name, setName] = useState('');
  const [role, setRole] = useState<RoleChoice>('read_only_operator');
  const [scope, setScope] = useState<ScopeDraft>(scopeDraftOf(null));
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [created, setCreated] = useState<{ email: string; name: string; password: string } | null>(null);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const address = email.trim();
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(address)) {
      setError('Enter a valid e-mail address.');
      return;
    }
    if (!name.trim()) {
      setError('Enter the person\'s name as colleagues should see it.');
      return;
    }
    const problem = scopeProblem(scope, role);
    if (problem) {
      setError(problem);
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const answer = await usersApi.createUser({
        email: address,
        name: name.trim(),
        ...roleFromChoice(role),
        scope: scopeRequestOf(scope),
      });
      setCreated({ email: answer.user.email, name: answer.user.name, password: answer.temporaryPassword });
      toast('success', `Account for ${answer.user.name} created.`);
      onCreated?.();
    } catch (failure) {
      setError(userError(failure));
    } finally {
      setBusy(false);
    }
  }

  if (created) {
    return (
      <Dialog title="Account created" onClose={onClose}>
        <OneTimePasswordPanel
          title={`Sign-in details for ${created.name}`}
          signInName={me?.organization?.signInName ?? null}
          email={created.email}
          password={created.password}
          note="Give these to the person privately. At the first sign-in they must choose their own password."
        />
        <div className="mt-6 flex justify-end">
          <Button onClick={onClose} data-autofocus>
            Done
          </Button>
        </div>
      </Dialog>
    );
  }

  return (
    <Dialog title="Add user" onClose={onClose} busy={busy} size="lg">
      <form onSubmit={onSubmit} noValidate aria-label="Add user">
        <div className="grid gap-x-4 sm:grid-cols-2">
          <Field>
            <span>Name</span>
            <Input autoComplete="off" value={name} onChange={(e) => setName(e.target.value)} maxLength={200} />
          </Field>
          <Field>
            <span>E-mail address</span>
            <Input type="email" autoComplete="off" value={email} onChange={(e) => setEmail(e.target.value)} maxLength={254} />
          </Field>
          <Field>
            <span>Role</span>
            <RolePicker
              roles={roles}
              value={role}
              onChange={(r) => {
                setRole(r);
                if (r === 'owner') setScope({ ...scope, organizationWide: true });
              }}
            />
          </Field>
        </div>
        <ScopePicker branches={branches} draft={scope} onChange={setScope} ownerRole={role === 'owner'} disabled={busy} />
        <p className="mt-3 text-xs text-muted-foreground">
          ClassGuard creates a one-time password. The person signs in with it, sets up the authenticator and then
          chooses their own password.
        </p>
        {error && <FormError>{error}</FormError>}
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <Button variant="outline" onClick={onClose} disabled={busy}>
            Cancel
          </Button>
          <Button type="submit" disabled={busy}>
            {busy ? 'Creating…' : 'Create account'}
          </Button>
        </div>
      </form>
    </Dialog>
  );
}

interface ImportRow {
  line: number;
  email: string;
  name: string;
  role: RoleChoice;
  result?: { password: string } | { error: string };
}

/** "e-mail,name[,role]" per line; the role is a built-in code or a custom role name, else the default role. */
export function parseImport(text: string, roles: Roles | null, fallback: RoleChoice): ImportRow[] | string {
  const rows: ImportRow[] = [];
  const seen = new Set<string>();
  const lines = text.split(/\r?\n/);
  for (let i = 0; i < lines.length; i++) {
    const raw = lines[i]!.trim();
    if (!raw || raw.startsWith('#')) continue;
    const [first, name, second] = raw.split(/[,;\t]/).map((p) => p.trim());
    if (i === 0 && first?.toLowerCase() === 'email') continue;
    if (!first || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(first)) return `Line ${i + 1}: "${first ?? ''}" is not an e-mail address.`;
    if (!name) return `Line ${i + 1}: add the person's name after the e-mail address.`;
    if (seen.has(first.toLowerCase())) return `Line ${i + 1}: ${first} appears twice.`;
    seen.add(first.toLowerCase());
    let role = fallback;
    if (second) {
      const code = second.toLowerCase().replace(/[\s-]+/g, '_');
      const custom = roles?.custom.find((c) => c.name.toLowerCase() === second.toLowerCase());
      if (['owner', 'it_administrator', 'read_only_operator'].includes(code)) role = code;
      else if (custom) role = `custom:${custom.id}`;
      else return `Line ${i + 1}: "${second}" is not a known role.`;
    }
    rows.push({ line: i + 1, email: first, name, role });
  }
  if (rows.length === 0) return 'Add at least one e-mail address.';
  if (rows.length > 100) return 'At most 100 people at once.';
  return rows;
}

/**
 * Bulk import (map 4.9): one account per line, one after the other, each with its own one-time password to hand
 * over. There is no bulk route on the server; every account is checked by the server like a single one.
 */
function ImportDialog({ roles, branches, onClose, onCreated }: {
  roles: Roles | null;
  branches: BranchList;
  onClose: () => void;
  onCreated?: () => void;
}) {
  const [text, setText] = useState('');
  const [role, setRole] = useState<RoleChoice>('read_only_operator');
  const [scope, setScope] = useState<ScopeDraft>(scopeDraftOf(null));
  const [rows, setRows] = useState<ImportRow[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const toast = useToast();

  async function onFile(file: File | undefined) {
    if (!file) return;
    if (file.size > 100_000) {
      setError('The file is too large; at most 100 people at once.');
      return;
    }
    setText(await file.text());
  }

  async function onStart(event: FormEvent) {
    event.preventDefault();
    const parsed = parseImport(text, roles, role);
    if (typeof parsed === 'string') {
      setError(parsed);
      return;
    }
    for (const r of parsed) {
      const problem = scopeProblem(scope, r.role);
      if (problem) {
        setError(`${r.email}: ${problem}`);
        return;
      }
    }
    setError(null);
    setBusy(true);
    const done: ImportRow[] = parsed.map((r) => ({ ...r }));
    setRows(done);
    for (const r of done) {
      try {
        const answer = await usersApi.createUser({
          email: r.email,
          name: r.name,
          ...roleFromChoice(r.role),
          scope: scopeRequestOf(scope),
        });
        r.result = { password: answer.temporaryPassword };
      } catch (failure) {
        r.result = { error: userError(failure) };
      }
      setRows([...done]);
    }
    setBusy(false);
    const ok = done.filter((r) => r.result && 'password' in r.result).length;
    toast(ok === done.length ? 'success' : 'error', `${ok} of ${done.length} accounts created.`);
    if (ok > 0) onCreated?.();
  }

  async function copyAll() {
    if (!rows) return;
    const csv = ['email,name,one_time_password']
      .concat(rows.filter((r) => r.result && 'password' in r.result).map((r) => {
        const res = r.result as { password: string };
        return `${r.email},${r.name.replace(/[,\n]/g, ' ')},${res.password}`;
      }))
      .join('\n');
    try {
      await navigator.clipboard.writeText(csv);
      toast('success', 'Sign-in details copied as CSV.');
    } catch {
      toast('error', 'The browser did not allow copying.');
    }
  }

  if (rows) {
    const finished = !busy;
    return (
      <Dialog title="Import users" onClose={onClose} busy={busy} size="lg">
        <p className="mb-3 text-muted-foreground">
          {finished ? 'Done.' : 'Creating accounts…'} Each one-time password is shown only now; hand each to its person
          privately. At the first sign-in each person chooses an own password.
        </p>
        <Table wrapClassName="shadow-none">
          <TableHeader>
            <TableRow>
              <TableHead scope="col">E-mail</TableHead>
              <TableHead scope="col">Result</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {rows.map((r) => (
              <TableRow key={r.line}>
                <TableCell className="font-medium">{r.email}</TableCell>
                <TableCell>
                  {!r.result ? (
                    <span className="text-muted-foreground">Waiting…</span>
                  ) : 'password' in r.result ? (
                    <code className="font-mono text-xs select-all" aria-label={`One-time password for ${r.email}`}>{r.result.password}</code>
                  ) : (
                    <span className="text-destructive">{r.result.error}</span>
                  )}
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <Button variant="outline" onClick={copyAll} disabled={!finished}>
            Copy sign-in details (CSV)
          </Button>
          <Button onClick={onClose} disabled={!finished}>
            Done
          </Button>
        </div>
      </Dialog>
    );
  }

  return (
    <Dialog title="Import users" onClose={onClose} busy={busy} size="lg">
      <form onSubmit={onStart} noValidate aria-label="Import users">
        <p className="mb-3 text-muted-foreground">
          One person per line: <code className="font-mono text-xs">e-mail,name</code> or{' '}
          <code className="font-mono text-xs">e-mail,name,role</code> (owner, it_administrator, read_only_operator or a
          custom role name). Every line becomes an account with its own one-time password.
        </p>
        <Field>
          <span>People</span>
          <Textarea
            rows={7}
            value={text}
            onChange={(e) => setText(e.target.value)}
            placeholder={'teacher1@school.uz,Aziza Karimova\nteacher2@school.uz,Bobur Aliyev,it_administrator'}
            spellCheck={false}
          />
        </Field>
        <div className="grid gap-x-4 sm:grid-cols-2">
          <Field>
            <span>Or a CSV file</span>
            <Input type="file" accept=".csv,.txt,text/csv,text/plain" onChange={(e) => onFile(e.target.files?.[0])} />
          </Field>
          <Field>
            <span>Role for lines without one</span>
            <RolePicker roles={roles} value={role} onChange={setRole} />
          </Field>
        </div>
        <ScopePicker branches={branches} draft={scope} onChange={setScope} disabled={busy} />
        {error && <FormError>{error}</FormError>}
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <Button variant="outline" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit">Create accounts</Button>
        </div>
      </form>
    </Dialog>
  );
}

/**
 * One user: role, scope, access and activity. Each change is its own request with the last known revision, because
 * the server takes exactly one of role, state and scope at a time.
 */
function ManageDialog({
  user,
  own,
  roles,
  branches,
  onChanged,
  onStale,
  onClose,
}: {
  user: OrgUser;
  own: boolean;
  roles: Roles | null;
  branches: BranchList;
  onChanged: (user: OrgUser) => void;
  onStale: () => void;
  onClose: () => void;
}) {
  const { can, me } = useAuth();
  const toast = useToast();
  const [role, setRole] = useState<RoleChoice>(roleChoice(user.role, user.customRoleId));
  const [scope, setScope] = useState<ScopeDraft>(scopeDraftOf(user.scope));
  const [busy, setBusy] = useState<null | 'role' | 'scope' | 'state' | 'sessions' | 'reset'>(null);
  const [error, setError] = useState<string | null>(null);
  const [confirm, setConfirm] = useState<null | 'disable' | 'sessions' | 'reset'>(null);
  const [reason, setReason] = useState('');
  const [resetPassword, setResetPassword] = useState<string | null>(null);
  const [tab, setTab] = useState<'access' | 'activity'>('access');

  const roleChanged = role !== roleChoice(user.role, user.customRoleId);
  const scopeChanged = JSON.stringify(scopeRequestOf(scope)) !== JSON.stringify(scopeRequestOf(scopeDraftOf(user.scope)));

  async function run<T>(what: NonNullable<typeof busy>, action: () => Promise<T>, done: (answer: T) => void) {
    setBusy(what);
    setError(null);
    try {
      done(await action());
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'old_revision') onStale();
      setError(userError(failure));
    } finally {
      setBusy(null);
    }
  }

  const saveRole = () => {
    const problem = scopeProblem(scopeDraftOf(user.scope), role);
    if (problem) {
      setError(`${problem} Change the scope to the whole organization first.`);
      return;
    }
    run('role', () => usersApi.changeUser(user.id, { ...roleFromChoice(role), revision: user.revision }), (u) => {
      toast('success', `${u.name} is now ${roleName(u)}. Their sessions ended.`);
      onChanged(u);
    });
  };
  const saveScope = () => {
    const problem = scopeProblem(scope, roleChoice(user.role, user.customRoleId));
    if (problem) {
      setError(problem);
      return;
    }
    run('scope', () => usersApi.changeUser(user.id, { scope: scopeRequestOf(scope), revision: user.revision }), (u) => {
      toast('success', `Scope of ${u.name} changed. Their sessions ended.`);
      onChanged(u);
    });
  };
  const setState = (state: 'active' | 'disabled') =>
    run('state', () => usersApi.changeUser(user.id, { state, revision: user.revision }), (u) => {
      setConfirm(null);
      toast('success', state === 'disabled' ? `${u.name} is disabled and signed out.` : `${u.name} is active again.`);
      onChanged(u);
    });
  const endSessions = () =>
    run('sessions', () => usersApi.endSessionsOf(user.id), (a) => {
      setConfirm(null);
      toast('success', a.ended === 1 ? '1 session ended.' : `${a.ended} sessions ended.`);
    });
  const startReset = () => {
    if (!reason.trim()) {
      setError('Give a reason; it is recorded in the audit log.');
      return;
    }
    run('reset', () => usersApi.resetPassword(user.id, reason.trim()), (answer) => {
      setConfirm(null);
      setReason('');
      setResetPassword(answer.temporaryPassword);
    });
  };

  return (
    <Dialog title={`Manage ${user.name}`} onClose={onClose} busy={busy !== null} size="lg">
      <div className="-mt-2 mb-5 flex items-center gap-3 rounded-xl border bg-muted/30 p-3">
        <Avatar name={user.name} />
        <span className="min-w-0 flex-1">
          <span className="block font-semibold">{user.name}</span>
          <span className="block truncate text-xs text-muted-foreground">{user.email}</span>
        </span>
        <Badge variant={user.state === 'active' ? 'success' : 'neutral'}>{user.state === 'active' ? 'Active' : 'Disabled'}</Badge>
      </div>

      <div className="mb-4 inline-flex rounded-lg bg-muted p-1" role="tablist" aria-label="Sections">
        {(['access', 'activity'] as const).map((t) => (
          <button
            key={t}
            type="button"
            role="tab"
            aria-selected={tab === t}
            onClick={() => setTab(t)}
            className={`cursor-pointer rounded-md px-3 py-1.5 text-sm font-medium transition-colors ${
              tab === t ? 'bg-card text-foreground shadow-sm' : 'text-muted-foreground hover:text-foreground'
            }`}
          >
            {t === 'access' ? 'Role and access' : 'Activity'}
          </button>
        ))}
      </div>

      {error && <FormError>{error}</FormError>}

      {tab === 'activity' ? (
        can('audit.read') ? (
          <Activity userId={user.id} />
        ) : (
          <p className="text-muted-foreground">Reading the activity needs the audit permission.</p>
        )
      ) : (
        <div className="flex flex-col gap-5">
          <section className="rounded-xl border p-4">
            <h3 className="mb-3 text-sm font-semibold">Role</h3>
            <div className="flex flex-wrap items-end gap-2">
              <span className="min-w-56 flex-1">
                <label className="sr-only" htmlFor="manage-role">Role</label>
                <RolePicker id="manage-role" roles={roles} value={role} onChange={setRole} disabled={own || busy !== null} />
              </span>
              <Button onClick={saveRole} disabled={own || !roleChanged || busy !== null}>
                {busy === 'role' ? 'Saving…' : 'Change role'}
              </Button>
            </div>
            {own && <p className="mt-2 text-xs text-muted-foreground">You cannot change your own role.</p>}
          </section>

          <section aria-labelledby="scope-title" className="rounded-xl border p-4">
            <h3 id="scope-title" className="sr-only">Scope</h3>
            <ScopePicker
              branches={branches}
              draft={scope}
              onChange={setScope}
              ownerRole={user.role === 'owner'}
              disabled={own || busy !== null}
            />
            <div className="mt-3 flex justify-end">
              <Button onClick={saveScope} disabled={own || !scopeChanged || busy !== null}>
                {busy === 'scope' ? 'Saving…' : 'Change scope'}
              </Button>
            </div>
          </section>

          <section aria-labelledby="work-details-title" className="rounded-xl border p-4">
            <h3 id="work-details-title" className="mb-3 text-sm font-semibold">Work details</h3>
            <UserWorkDetails
              user={user}
              onSaved={(revision) => {
                toast('success', `Work details of ${user.name} saved.`);
                onChanged({ ...user, revision });
              }}
              onStale={onStale}
            />
          </section>

          <section aria-labelledby="access-title" className="rounded-xl border p-4">
            <h3 id="access-title" className="mb-3 text-sm font-semibold">Access</h3>
            {resetPassword && (
              <div className="mb-3">
                <OneTimePasswordPanel
                  title={`New one-time password for ${user.name}`}
                  signInName={me?.organization?.signInName ?? null}
                  email={user.email}
                  password={resetPassword}
                  note="Their sessions ended. Give this to the person privately; at the next sign-in they choose their own password."
                />
              </div>
            )}
            {confirm === 'reset' ? (
              <div className="rounded-lg bg-muted/40 p-3">
                <Field className="mb-2">
                  <span>Reason for the reset</span>
                  <Input value={reason} onChange={(e) => setReason(e.target.value)} maxLength={500} placeholder="Forgot the password" />
                </Field>
                <div className="flex justify-end gap-2">
                  <Button variant="outline" size="sm" onClick={() => setConfirm(null)}>Back</Button>
                  <Button size="sm" onClick={startReset} disabled={busy !== null}>
                    {busy === 'reset' ? 'Creating…' : 'Create one-time password'}
                  </Button>
                </div>
              </div>
            ) : confirm === 'disable' || confirm === 'sessions' ? (
              <div className="rounded-lg border border-destructive/20 bg-destructive/5 p-3 text-sm">
                <p className="mb-3">
                  {confirm === 'disable'
                    ? `Disable ${user.name}? They are signed out everywhere and cannot sign in until enabled again.`
                    : `End every session of ${user.name}? They must sign in again on every browser.`}
                </p>
                <div className="flex justify-end gap-2">
                  <Button variant="outline" size="sm" onClick={() => setConfirm(null)} data-autofocus>Back</Button>
                  <Button
                    variant="destructive"
                    size="sm"
                    disabled={busy !== null}
                    onClick={() => (confirm === 'disable' ? setState('disabled') : endSessions())}
                  >
                    {confirm === 'disable' ? (busy === 'state' ? 'Disabling…' : 'Disable user') : busy === 'sessions' ? 'Ending…' : 'End all sessions'}
                  </Button>
                </div>
              </div>
            ) : (
              <div className="flex flex-wrap gap-2">
                {user.state === 'active' ? (
                  <Button variant="outline" onClick={() => setConfirm('disable')} disabled={own || busy !== null}>
                    <UserX aria-hidden="true" />
                    Disable…
                  </Button>
                ) : (
                  <Button variant="outline" onClick={() => setState('active')} disabled={busy !== null}>
                    <UserCheck aria-hidden="true" />
                    {busy === 'state' ? 'Enabling…' : 'Enable'}
                  </Button>
                )}
                <Button variant="outline" onClick={() => setConfirm('sessions')} disabled={own || busy !== null}>
                  <LogOut aria-hidden="true" />
                  Sign out everywhere…
                </Button>
                <Button variant="outline" onClick={() => setConfirm('reset')} disabled={own || busy !== null}>
                  <KeyRound aria-hidden="true" />
                  Reset password…
                </Button>
              </div>
            )}
          </section>
        </div>
      )}

      <div className="mt-6 flex justify-end">
        <Button variant="outline" onClick={onClose} disabled={busy !== null}>
          Close
        </Button>
      </div>
    </Dialog>
  );
}

/** What the user did, newest first: audit records with them as actor (map 4.10, GET /api/v1/audit-events?actor). */
/**
 * Job title and work phone of a user (D-194). A change raises the user's revision, so the dialog takes the new one for
 * its next change of role, scope or state.
 */
function UserWorkDetails({ user, onSaved, onStale }: { user: OrgUser; onSaved: (revision: number) => void; onStale: () => void }) {
  const details = useLoad((signal) => detailsApi.of(user.id, signal), [user.id]);
  if (details.loading && !details.data) return <Loading label="Loading work details" />;
  if (details.error) return <ErrorState message={userError(details.error)} onRetry={details.reload} />;
  return (
    <WorkDetailsForm
      key={details.data!.revision}
      details={details.data!}
      label={`Work details of ${user.name}`}
      onSave={async (jobTitle, workPhone) => {
        try {
          const saved = await detailsApi.change(user.id, jobTitle, workPhone, details.data!.revision);
          details.replace(saved);
          onSaved(saved.revision);
        } catch (failure) {
          if (failure instanceof ApiError && failure.code === 'old_revision') {
            onStale();
            details.reload();
          }
          throw failure;
        }
      }}
    />
  );
}

function Activity({ userId }: { userId: string }) {
  const events = useLoad((signal) => usersApi.activityOf(userId, undefined, signal), [userId]);
  if (events.loading && !events.data) return <Loading label="Loading activity" />;
  if (events.error) return <ErrorState message={describeError(events.error)} onRetry={events.reload} />;
  const items = events.data?.items ?? [];
  if (items.length === 0) return <EmptyState title="No recorded activity" />;
  return (
    <ol className="m-0 max-h-80 list-none overflow-auto p-0" aria-label="Activity">
      {items.map((e) => (
        <li key={e.id} className="flex items-start gap-3 border-b py-2.5 text-sm last:border-b-0">
          <History className="mt-0.5 size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
          <span className="min-w-0 flex-1">
            <span className="font-mono text-xs">{e.action}</span>
            {e.target.name && <span className="text-muted-foreground"> · {e.target.name}</span>}
            <span className="block text-xs text-muted-foreground">{dateTime(e.time)}</span>
          </span>
          <Badge variant={e.result === 'success' ? 'success' : e.result === 'refused' ? 'warning' : 'danger'}>{e.result}</Badge>
        </li>
      ))}
    </ol>
  );
}
