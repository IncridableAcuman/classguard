import { useMemo, useState, type FormEvent } from 'react';
import { t } from '../i18n';
import { History, KeyRound, LogOut, Search, ShieldCheck, ShieldOff, Upload, UserCheck, UserPlus, UserX, Users } from 'lucide-react';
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
import { PendingResetNotice } from '../components/PendingResetNotice';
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
    if (failure.code === 'permission_missing') return t('This is beyond your own permissions or scope. Nothing was changed.');
    if (failure.code === 'old_revision') return t('Someone else changed this user meanwhile. The list was reloaded; try again.');
    if (failure.code === 'state_conflict') return t('The last active owner cannot lose the owner role or be disabled.');
    if (failure.code === 'already_exists') return t('This e-mail address already has an account in this organization.');
    if (failure.code === 'not_found') return t('This user is not found, or is outside your scope.');
    if (failure.code === 'invalid_value' && failure.field === 'scope')
      return t('The server refused this scope: an owner works in the whole organization, and a limited scope needs 1 to 12 branches or rooms.');
    if (failure.code === 'invalid_value' && failure.field === 'email') return t('Enter a valid e-mail address.');
    if (failure.code === 'invalid_value' && failure.field === 'name') return t("Enter the person's name (at most 200 characters).");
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
          <h1 id="users-title">{t('Users')}</h1>
          <p className="text-muted-foreground">
            {t('People who work in the console: their role decides what they may do, their scope where.')}
          </p>
        </div>
        <PageActions>
          <Button variant="outline" onClick={() => setOpen({ kind: 'import' })}>
            <Upload aria-hidden="true" />
            {t('Import…')}
          </Button>
          <Button onClick={() => setOpen({ kind: 'add' })}>
            <UserPlus aria-hidden="true" />
            {t('Add user…')}
          </Button>
        </PageActions>
      </PageHeader>

      {list.data && (
        <div className="mb-5 grid grid-cols-1 gap-3 sm:grid-cols-3" aria-label={t('Summary')}>
          <Stat icon={Users} label={list.data.nextCursor ? t('Users on this page') : t('Users')} value={items.length} />
          <Stat icon={UserCheck} label={t('Active')} value={active} tone="text-success" />
          <Stat icon={UserX} label={t('Disabled')} value={items.length - active} tone="text-muted-foreground" />
        </div>
      )}

      <div className="mb-4 flex flex-wrap items-center gap-2 rounded-xl border bg-card/60 p-2 shadow-xs" role="search">
        <span className="relative">
          <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" aria-hidden="true" />
          <Input
            type="search"
            className="w-72 pl-9"
            placeholder={t('Search by name or e-mail')}
            aria-label={t('Search users by name or e-mail')}
            value={query}
            onChange={(e) => setQuery(e.target.value)}
          />
        </span>
        {query && (
          <span className="text-sm text-muted-foreground">
            {t('{shown} of {count} on this page', { shown: shown.length, count: items.length })}
          </span>
        )}
      </div>

      {list.loading && !list.data ? (
        <Loading label={t('Loading users')} />
      ) : list.error ? (
        <ErrorState message={userError(list.error)} onRetry={list.reload} />
      ) : shown.length === 0 ? (
        query ? (
          <EmptyState title={t('No user matches')}>{t('Change the search text.')}</EmptyState>
        ) : (
          <EmptyState title={t('No users yet')}>{t('Add the people who work with ClassGuard.')}</EmptyState>
        )
      ) : (
        <>
          <Table aria-busy={list.loading}>
            <TableHeader>
              <TableRow>
                <TableHead scope="col">{t('User')}</TableHead>
                <TableHead scope="col">{t('Role')}</TableHead>
                <TableHead scope="col">{t('Scope')}</TableHead>
                <TableHead scope="col">{t('State')}</TableHead>
                <TableHead scope="col"><span className="sr-only">{t('Actions')}</span></TableHead>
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
                          {u.id === me?.user.id && <span className="ml-1.5 text-xs font-normal text-muted-foreground">{t('(you)')}</span>}
                        </span>
                        <span className="flex min-w-0 items-center gap-1.5 text-xs text-muted-foreground">
                          <span className="truncate">{u.email}</span>
                          {/* D-243: whether the user confirmed the address with an e-mailed code. */}
                          {u.emailVerified
                            ? <Badge variant="success" data-testid="user-email-verified">{t('Confirmed')}</Badge>
                            : <Badge variant="warning" data-testid="user-email-verified">{t('Not confirmed')}</Badge>}
                        </span>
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
                      {u.state === 'active' ? t('Active') : t('Disabled')}
                    </Badge>
                  </TableCell>
                  <TableCell className="text-right">
                    <Button
                      variant="outline"
                      size="sm"
                      disabled={!u.manageable}
                      title={u.manageable ? undefined : t('Beyond your own permissions or scope')}
                      aria-label={t('Manage {name}', { name: u.name })}
                      onClick={() => setOpen({ kind: 'manage', user: u })}
                    >
                      {t('Manage…')}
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
      setError(t('Enter a valid e-mail address.'));
      return;
    }
    if (!name.trim()) {
      setError(t("Enter the person's name as colleagues should see it."));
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
      toast('success', t('Account for {name} created.', { name: answer.user.name }));
      onCreated?.();
    } catch (failure) {
      setError(userError(failure));
    } finally {
      setBusy(false);
    }
  }

  if (created) {
    return (
      <Dialog title={t('Account created')} onClose={onClose}>
        <OneTimePasswordPanel
          title={t('Sign-in details for {name}', { name: created.name })}
          signInName={me?.organization?.signInName ?? null}
          email={created.email}
          password={created.password}
          note={t('Give these to the person privately. At the first sign-in they must choose their own password.')}
        />
        <div className="mt-6 flex justify-end">
          <Button onClick={onClose} data-autofocus>
            {t('Done')}
          </Button>
        </div>
      </Dialog>
    );
  }

  return (
    <Dialog title={t('Add user')} onClose={onClose} busy={busy} size="lg">
      <form onSubmit={onSubmit} noValidate aria-label={t('Add user')}>
        <div className="grid gap-x-4 sm:grid-cols-2">
          <Field>
            <span>{t('Name')}</span>
            <Input autoComplete="off" value={name} onChange={(e) => setName(e.target.value)} maxLength={200} />
          </Field>
          <Field>
            <span>{t('E-mail address')}</span>
            <Input type="email" autoComplete="off" value={email} onChange={(e) => setEmail(e.target.value)} maxLength={254} />
          </Field>
          <Field>
            <span>{t('Role')}</span>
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
          {t('ClassGuard creates a one-time password. The person signs in with it, sets up the authenticator and then chooses their own password.')}
        </p>
        {error && <FormError>{error}</FormError>}
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <Button variant="outline" onClick={onClose} disabled={busy}>
            {t('Cancel')}
          </Button>
          <Button type="submit" disabled={busy}>
            {busy ? t('Creating…') : t('Create account')}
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
    if (!first || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(first)) return t('Line {line}: "{value}" is not an e-mail address.', { line: i + 1, value: first ?? '' });
    if (!name) return t("Line {line}: add the person's name after the e-mail address.", { line: i + 1 });
    if (seen.has(first.toLowerCase())) return t('Line {line}: {email} appears twice.', { line: i + 1, email: first });
    seen.add(first.toLowerCase());
    let role = fallback;
    if (second) {
      const code = second.toLowerCase().replace(/[\s-]+/g, '_');
      const custom = roles?.custom.find((c) => c.name.toLowerCase() === second.toLowerCase());
      if (['owner', 'it_administrator', 'read_only_operator'].includes(code)) role = code;
      else if (custom) role = `custom:${custom.id}`;
      else return t('Line {line}: "{value}" is not a known role.', { line: i + 1, value: second });
    }
    rows.push({ line: i + 1, email: first, name, role });
  }
  if (rows.length === 0) return t('Add at least one e-mail address.');
  if (rows.length > 100) return t('At most 100 people at once.');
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
      setError(t('The file is too large; at most 100 people at once.'));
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
    toast(ok === done.length ? 'success' : 'error', t('{ok} of {count} accounts created.', { ok, count: done.length }));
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
      toast('success', t('Sign-in details copied as CSV.'));
    } catch {
      toast('error', t('The browser did not allow copying.'));
    }
  }

  if (rows) {
    const finished = !busy;
    return (
      <Dialog title={t('Import users')} onClose={onClose} busy={busy} size="lg">
        <p className="mb-3 text-muted-foreground">
          {finished ? t('Done.') : t('Creating accounts…')}{' '}
          {t('Each one-time password is shown only now; hand each to its person privately. At the first sign-in each person chooses an own password.')}
        </p>
        <Table wrapClassName="shadow-none">
          <TableHeader>
            <TableRow>
              <TableHead scope="col">{t('E-mail')}</TableHead>
              <TableHead scope="col">{t('Result')}</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {rows.map((r) => (
              <TableRow key={r.line}>
                <TableCell className="font-medium">{r.email}</TableCell>
                <TableCell>
                  {!r.result ? (
                    <span className="text-muted-foreground">{t('Waiting…')}</span>
                  ) : 'password' in r.result ? (
                    <code className="font-mono text-xs select-all" aria-label={t('One-time password for {email}', { email: r.email })}>{r.result.password}</code>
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
            {t('Copy sign-in details (CSV)')}
          </Button>
          <Button onClick={onClose} disabled={!finished}>
            {t('Done')}
          </Button>
        </div>
      </Dialog>
    );
  }

  return (
    <Dialog title={t('Import users')} onClose={onClose} busy={busy} size="lg">
      <form onSubmit={onStart} noValidate aria-label={t('Import users')}>
        <p className="mb-3 text-muted-foreground">
          {t('One person per line:')} <code className="font-mono text-xs">e-mail,name</code> {t('or')}{' '}
          <code className="font-mono text-xs">e-mail,name,role</code>{' '}
          {t('(owner, it_administrator, read_only_operator or a custom role name). Every line becomes an account with its own one-time password.')}
        </p>
        <Field>
          <span>{t('People')}</span>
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
            <span>{t('Or a CSV file')}</span>
            <Input type="file" accept=".csv,.txt,text/csv,text/plain" onChange={(e) => onFile(e.target.files?.[0])} />
          </Field>
          <Field>
            <span>{t('Role for lines without one')}</span>
            <RolePicker roles={roles} value={role} onChange={setRole} />
          </Field>
        </div>
        <ScopePicker branches={branches} draft={scope} onChange={setScope} disabled={busy} />
        {error && <FormError>{error}</FormError>}
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <Button variant="outline" onClick={onClose}>
            {t('Cancel')}
          </Button>
          <Button type="submit">{t('Create accounts')}</Button>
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
  const [busy, setBusy] = useState<null | 'role' | 'scope' | 'state' | 'sessions' | 'reset' | 'factor'>(null);
  const [error, setError] = useState<string | null>(null);
  const [confirm, setConfirm] = useState<null | 'disable' | 'sessions' | 'reset' | 'factor'>(null);
  const [reason, setReason] = useState('');
  const [resetPassword, setResetPassword] = useState<string | null>(null);
  // FR-IAM-009/4: when the reset waits, the time the one-time password starts to work.
  const [resetEffectiveAt, setResetEffectiveAt] = useState<string | null>(null);
  const [resetsStarted, setResetsStarted] = useState(0);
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
      setError(`${problem} ${t('Change the scope to the whole organization first.')}`);
      return;
    }
    run('role', () => usersApi.changeUser(user.id, { ...roleFromChoice(role), revision: user.revision }), (u) => {
      toast('success', t('{name} is now {role}. Their sessions ended.', { name: u.name, role: roleName(u) }));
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
      toast('success', t('Scope of {name} changed. Their sessions ended.', { name: u.name }));
      onChanged(u);
    });
  };
  const setState = (state: 'active' | 'disabled') =>
    run('state', () => usersApi.changeUser(user.id, { state, revision: user.revision }), (u) => {
      setConfirm(null);
      toast('success', state === 'disabled'
        ? t('{name} is disabled and signed out.', { name: u.name })
        : t('{name} is active again.', { name: u.name }));
      onChanged(u);
    });
  const endSessions = () =>
    run('sessions', () => usersApi.endSessionsOf(user.id), (a) => {
      setConfirm(null);
      toast('success', a.ended === 1 ? t('1 session ended.') : t('{count} sessions ended.', { count: a.ended }));
    });
  const startReset = () => {
    if (!reason.trim()) {
      setError(t('Give a reason; it is recorded in the audit log.'));
      return;
    }
    run('reset', () => usersApi.resetPassword(user.id, reason.trim()), (answer) => {
      setConfirm(null);
      setReason('');
      setResetPassword(answer.temporaryPassword);
      setResetEffectiveAt(answer.effectiveAt ?? null);
      setResetsStarted((n) => n + 1);
    });
  };
  // FR-IAM-006/1: an owner resets the second factor of someone who lost the phone and the recovery codes.
  const startFactorReset = () => {
    if (!reason.trim()) {
      setError(t('Give a reason; it is recorded in the audit log.'));
      return;
    }
    run('factor', () => api.resetUserFactor(user.id, reason.trim()), (answer) => {
      setConfirm(null);
      setReason('');
      setResetsStarted((n) => n + 1);
      toast('success', answer?.effectiveAt
        ? t('The second factor reset of {name} waits until {time}, because the password was reset in the last 7 days.', { name: user.name, time: dateTime(answer.effectiveAt) })
        : t('Second factor of {name} reset. Their sessions ended; at the next sign-in they set up the authenticator again.', { name: user.name }));
    });
  };

  return (
    <Dialog title={t('Manage {name}', { name: user.name })} onClose={onClose} busy={busy !== null} size="lg">
      <div className="-mt-2 mb-5 flex items-center gap-3 rounded-xl border bg-muted/30 p-3">
        <Avatar name={user.name} />
        <span className="min-w-0 flex-1">
          <span className="block font-semibold">{user.name}</span>
          <span className="block truncate text-xs text-muted-foreground">
            {user.email} · {user.emailVerified ? t('e-mail confirmed') : t('e-mail not confirmed')}
          </span>
        </span>
        <Badge variant={user.state === 'active' ? 'success' : 'neutral'}>{user.state === 'active' ? t('Active') : t('Disabled')}</Badge>
      </div>

      <div className="mb-4 inline-flex rounded-lg bg-muted p-1" role="tablist" aria-label={t('Sections')}>
        {(['access', 'activity'] as const).map((k) => (
          <button
            key={k}
            type="button"
            role="tab"
            aria-selected={tab === k}
            onClick={() => setTab(k)}
            className={`cursor-pointer rounded-md px-3 py-1.5 text-sm font-medium transition-colors ${
              tab === k ? 'bg-card text-foreground shadow-sm' : 'text-muted-foreground hover:text-foreground'
            }`}
          >
            {k === 'access' ? t('Role and access') : t('Activity')}
          </button>
        ))}
      </div>

      {error && <FormError>{error}</FormError>}

      {tab === 'activity' ? (
        can('audit.read') ? (
          <Activity userId={user.id} />
        ) : (
          <p className="text-muted-foreground">{t('Reading the activity needs the audit permission.')}</p>
        )
      ) : (
        <div className="flex flex-col gap-5">
          <section className="rounded-xl border p-4">
            <h3 className="mb-3 text-sm font-semibold">{t('Role')}</h3>
            <div className="flex flex-wrap items-end gap-2">
              <span className="min-w-56 flex-1">
                <label className="sr-only" htmlFor="manage-role">{t('Role')}</label>
                <RolePicker id="manage-role" roles={roles} value={role} onChange={setRole} disabled={own || busy !== null} />
              </span>
              <Button onClick={saveRole} disabled={own || !roleChanged || busy !== null}>
                {busy === 'role' ? t('Saving…') : t('Change role')}
              </Button>
            </div>
            {own && <p className="mt-2 text-xs text-muted-foreground">{t('You cannot change your own role.')}</p>}
          </section>

          <section aria-labelledby="scope-title" className="rounded-xl border p-4">
            <h3 id="scope-title" className="sr-only">{t('Scope')}</h3>
            <ScopePicker
              branches={branches}
              draft={scope}
              onChange={setScope}
              ownerRole={user.role === 'owner'}
              disabled={own || busy !== null}
            />
            <div className="mt-3 flex justify-end">
              <Button onClick={saveScope} disabled={own || !scopeChanged || busy !== null}>
                {busy === 'scope' ? t('Saving…') : t('Change scope')}
              </Button>
            </div>
          </section>

          <section aria-labelledby="work-details-title" className="rounded-xl border p-4">
            <h3 id="work-details-title" className="mb-3 text-sm font-semibold">{t('Work details')}</h3>
            <UserWorkDetails
              user={user}
              onSaved={(revision) => {
                toast('success', t('Work details of {name} saved.', { name: user.name }));
                onChanged({ ...user, revision });
              }}
              onStale={onStale}
            />
          </section>

          <section aria-labelledby="access-title" className="rounded-xl border p-4">
            <h3 id="access-title" className="mb-3 text-sm font-semibold">{t('Access')}</h3>
            <PendingResetNotice userId={user.id} name={user.name} refresh={resetsStarted} />
            {resetPassword && (
              <div className="mb-3">
                <OneTimePasswordPanel
                  title={t('New one-time password for {name}', { name: user.name })}
                  signInName={me?.organization?.signInName ?? null}
                  email={user.email}
                  password={resetPassword}
                  note={resetEffectiveAt
                    ? t('This password works only from {time}: the second factor was reset in the last 7 days, so the reset waits 24 hours and the user and every owner can stop it. Their sessions ended now.', { time: dateTime(resetEffectiveAt) })
                    : t('Their sessions ended. Give this to the person privately; at the next sign-in they choose their own password.')}
                />
              </div>
            )}
            {confirm === 'reset' ? (
              <div className="rounded-lg bg-muted/40 p-3">
                <Field className="mb-2">
                  <span>{t('Reason for the reset')}</span>
                  <Input value={reason} onChange={(e) => setReason(e.target.value)} maxLength={500} placeholder={t('Forgot the password')} />
                </Field>
                <div className="flex justify-end gap-2">
                  <Button variant="outline" size="sm" onClick={() => setConfirm(null)}>{t('Back')}</Button>
                  <Button size="sm" onClick={startReset} disabled={busy !== null}>
                    {busy === 'reset' ? t('Creating…') : t('Create one-time password')}
                  </Button>
                </div>
              </div>
            ) : confirm === 'factor' ? (
              <div className="rounded-lg border border-destructive/20 bg-destructive/5 p-3 text-sm">
                <p className="mb-3">
                  {t('Reset the second factor of {name}? Their authenticator and recovery codes stop working, every session ends, and they set up a new authenticator at the next sign-in.', { name: user.name })}
                </p>
                <Field className="mb-2">
                  <span>{t('Reason for the reset')}</span>
                  <Input value={reason} onChange={(e) => setReason(e.target.value)} maxLength={500} placeholder={t('Lost the phone')} />
                </Field>
                <div className="flex justify-end gap-2">
                  <Button variant="outline" size="sm" onClick={() => setConfirm(null)}>{t('Back')}</Button>
                  <Button variant="destructive" size="sm" onClick={startFactorReset} disabled={busy !== null}>
                    {busy === 'factor' ? t('Resetting…') : t('Reset second factor')}
                  </Button>
                </div>
              </div>
            ) : confirm === 'disable' || confirm === 'sessions' ? (
              <div className="rounded-lg border border-destructive/20 bg-destructive/5 p-3 text-sm">
                <p className="mb-3">
                  {confirm === 'disable'
                    ? t('Disable {name}? They are signed out everywhere and cannot sign in until enabled again.', { name: user.name })
                    : t('End every session of {name}? They must sign in again on every browser.', { name: user.name })}
                </p>
                <div className="flex justify-end gap-2">
                  <Button variant="outline" size="sm" onClick={() => setConfirm(null)} data-autofocus>{t('Back')}</Button>
                  <Button
                    variant="destructive"
                    size="sm"
                    disabled={busy !== null}
                    onClick={() => (confirm === 'disable' ? setState('disabled') : endSessions())}
                  >
                    {confirm === 'disable'
                      ? (busy === 'state' ? t('Disabling…') : t('Disable user'))
                      : busy === 'sessions' ? t('Ending…') : t('End all sessions')}
                  </Button>
                </div>
              </div>
            ) : (
              <div className="flex flex-wrap gap-2">
                {user.state === 'active' ? (
                  <Button variant="outline" onClick={() => setConfirm('disable')} disabled={own || busy !== null}>
                    <UserX aria-hidden="true" />
                    {t('Disable…')}
                  </Button>
                ) : (
                  <Button variant="outline" onClick={() => setState('active')} disabled={busy !== null}>
                    <UserCheck aria-hidden="true" />
                    {busy === 'state' ? t('Enabling…') : t('Enable')}
                  </Button>
                )}
                <Button variant="outline" onClick={() => setConfirm('sessions')} disabled={own || busy !== null}>
                  <LogOut aria-hidden="true" />
                  {t('Sign out everywhere…')}
                </Button>
                <Button variant="outline" onClick={() => setConfirm('reset')} disabled={own || busy !== null}>
                  <KeyRound aria-hidden="true" />
                  {t('Reset password…')}
                </Button>
                <Button variant="outline" onClick={() => { setError(null); setConfirm('factor'); }} disabled={own || busy !== null}>
                  <ShieldOff aria-hidden="true" />
                  {t('Reset second factor…')}
                </Button>
              </div>
            )}
          </section>
        </div>
      )}

      <div className="mt-6 flex justify-end">
        <Button variant="outline" onClick={onClose} disabled={busy !== null}>
          {t('Close')}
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
  if (details.loading && !details.data) return <Loading label={t('Loading work details')} />;
  if (details.error) return <ErrorState message={userError(details.error)} onRetry={details.reload} />;
  return (
    <WorkDetailsForm
      key={details.data!.revision}
      details={details.data!}
      label={t('Work details of {name}', { name: user.name })}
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
  if (events.loading && !events.data) return <Loading label={t('Loading activity')} />;
  if (events.error) return <ErrorState message={describeError(events.error)} onRetry={events.reload} />;
  const items = events.data?.items ?? [];
  if (items.length === 0) return <EmptyState title={t('No recorded activity')} />;
  return (
    <ol className="m-0 max-h-80 list-none overflow-auto p-0" aria-label={t('Activity')}>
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
