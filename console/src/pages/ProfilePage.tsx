import { useState, type FormEvent } from 'react';
import { Briefcase, Building2, Clock, Globe, KeyRound, Laptop, LogOut, Mail, MapPin, ShieldCheck, Smartphone } from 'lucide-react';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { SignInEntry } from '../api/users';
import { detailsApi, ROLE_LABEL, usersApi } from '../api/users';
import { WorkDetailsForm } from './WorkDetailsForm';
import { useAuth } from '../auth/AuthContext';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { useLoad } from '../components/useLoad';
import { dateTime } from '../format';
import { Alert, FormError } from '../components/ui/alert';
import { Avatar } from '../components/ui/avatar';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card, CardDescription, CardHeader } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

/** The scope that GET /api/v1/me carries since D-186: identities only. */
interface MeScope {
  organizationWide: boolean;
  branches: string[];
  rooms: string[];
}

const ACTION_LABEL: Record<string, string> = {
  'signin.succeeded': 'Signed in',
  'signin.failed': 'Sign-in failed',
  'signin.wait_started': 'Sign-in paused after failures',
  'signout.completed': 'Signed out',
  'session.ended': 'Session ended',
  'user.sessions_ended': 'Signed out everywhere by an administrator',
  'access.known_browser_ended': 'Remembered browser forgotten',
  'access.unusual_sign_in': 'Unusual sign-in',
};

function actionLabel(action: string): string {
  return ACTION_LABEL[action] ?? action.replace(/[._]/g, ' ');
}

/**
 * The own account (map 4.11): who I am in this organization, my password, where I am signed in and my sign-in
 * history (FR-IAM-004, D-184). The second-factor card follows when its routes exist.
 */
export function ProfilePage() {
  const { me } = useAuth();
  const scope = (me as unknown as { scope?: MeScope } | null)?.scope;
  const limited = scope && !scope.organizationWide;
  const branches = useLoad((signal) => (limited ? api.branches(signal).then((a) => a.items) : Promise.resolve([])), [limited]);
  if (!me) return null;

  let where = 'Whole organization';
  if (limited) {
    const names: string[] = [];
    for (const b of branches.data ?? []) {
      if (scope.branches.includes(b.id)) names.push(b.name);
      for (const r of b.rooms) if (scope.rooms.includes(r.id)) names.push(`${r.name} (${b.name})`);
    }
    where = names.length > 0 ? names.join(', ') : `${scope.branches.length + scope.rooms.length} places`;
  }

  return (
    <section aria-labelledby="profile-title">
      <PageHeader>
        <div>
          <h1 id="profile-title">Profile</h1>
          <p className="text-muted-foreground">Your account, your password and where you are signed in.</p>
        </div>
      </PageHeader>

      <Card className="relative mb-5 overflow-hidden p-0">
        <div aria-hidden="true" className="h-24 bg-linear-to-r from-primary/80 via-indigo-500/70 to-violet-500/70" />
        <div className="flex flex-col gap-4 px-6 pb-6 sm:flex-row sm:items-end">
          <Avatar name={me.user.name} className="-mt-10 size-20 text-xl ring-4 ring-card" />
          <div className="min-w-0 flex-1">
            <h2 className="m-0 text-xl">{me.user.name}</h2>
            <p className="flex items-center gap-1.5 text-sm text-muted-foreground">
              <Mail className="size-3.5" aria-hidden="true" />
              {me.user.email}
            </p>
          </div>
          <Badge variant="info" className="self-start sm:self-end">
            <ShieldCheck aria-hidden="true" />
            {ROLE_LABEL[me.role] ?? me.role}
          </Badge>
        </div>
        <dl className="m-0 grid grid-cols-1 gap-px border-t bg-border text-sm sm:grid-cols-3">
          <Fact icon={Building2} label="Organization" value={me.organization?.name ?? 'Platform'} />
          <Fact icon={MapPin} label="Works in" value={where} />
          <Fact icon={Clock} label="This session ends" value={dateTime(me.sessionEndsAt)} />
        </dl>
      </Card>

      <div className="grid grid-cols-1 gap-5 lg:grid-cols-2">
        <PasswordCard />
        <Card as="section" aria-labelledby="factor-title">
          <CardHeader className="mb-2">
            <h2 id="factor-title">Second factor</h2>
            <Badge variant="outline">Coming</Badge>
          </CardHeader>
          <CardDescription>
            A code from an authenticator app at sign-in. Registering it, new recovery codes and its state appear here
            once the server offers them.
          </CardDescription>
          <div className="mt-4 flex items-center gap-3 rounded-lg border border-dashed p-3 text-sm text-muted-foreground">
            <Smartphone className="size-5" aria-hidden="true" />
            Not available in this version yet.
          </div>
        </Card>
      </div>

      {me.organization && <WorkDetailsCard />}
      <Sessions />
      <SignIns />
    </section>
  );
}

/** Own job title and work phone for the employee directory (map 4.12, D-194). */
function WorkDetailsCard() {
  const toast = useToast();
  const details = useLoad((signal) => detailsApi.own(signal), []);
  return (
    <Card as="section" className="mt-5" aria-labelledby="work-title">
      <CardHeader className="mb-2">
        <h2 id="work-title">Work details</h2>
        <Briefcase className="size-4 text-muted-foreground" aria-hidden="true" />
      </CardHeader>
      <CardDescription className="mb-4">Shown to your colleagues in the employee directory.</CardDescription>
      {details.loading && !details.data ? (
        <Loading label="Loading work details" />
      ) : details.error ? (
        <ErrorState message={describeError(details.error)} onRetry={details.reload} />
      ) : (
        <WorkDetailsForm
          key={details.data!.revision}
          details={details.data!}
          label="Work details"
          onSave={async (jobTitle, workPhone) => {
            details.replace(await detailsApi.changeOwn(jobTitle, workPhone));
            toast('success', 'Work details saved.');
          }}
        />
      )}
    </Card>
  );
}

function Fact({ icon: Icon, label, value }: { icon: typeof Globe; label: string; value: string }) {
  return (
    <div className="flex items-start gap-3 bg-card px-6 py-4">
      <Icon className="mt-0.5 size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
      <div className="min-w-0">
        <dt className="text-xs text-muted-foreground">{label}</dt>
        <dd className="m-0 font-medium break-words">{value}</dd>
      </div>
    </div>
  );
}

/** PUT /api/v1/me/password: on success every session of the account ends, this one too. */
function PasswordCard() {
  const { reload } = useAuth();
  const toast = useToast();
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [again, setAgain] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    if (!current || !next) {
      setError('Enter your current and your new password.');
      return;
    }
    if (next.length < 12 || next.length > 128) {
      setError('The new password needs 12 to 128 characters.');
      return;
    }
    if (next !== again) {
      setError('The two new passwords differ.');
      return;
    }
    setBusy(true);
    try {
      await usersApi.changePassword(current, next);
      toast('success', 'Password changed. Every session ended; sign in with the new password.');
      reload();
    } catch (failure) {
      setCurrent('');
      setError(
        failure instanceof ApiError && failure.field === 'currentPassword'
          ? 'The current password is wrong.'
          : failure instanceof ApiError && failure.field === 'newPassword'
            ? 'The server refused the new password: it is too short, too long or too common.'
            : describeError(failure),
      );
      setBusy(false);
    }
  }

  return (
    <Card as="section" aria-labelledby="password-title">
      <CardHeader className="mb-2">
        <h2 id="password-title">Password</h2>
        <KeyRound className="size-4 text-muted-foreground" aria-hidden="true" />
      </CardHeader>
      <CardDescription className="mb-4">At least 12 characters and not a common password. All your sessions end.</CardDescription>
      <form onSubmit={onSubmit} noValidate aria-label="Change password">
        <Field>
          <span>Current password</span>
          <Input type="password" autoComplete="current-password" value={current} onChange={(e) => setCurrent(e.target.value)} />
        </Field>
        <div className="grid gap-x-4 sm:grid-cols-2">
          <Field>
            <span>New password</span>
            <Input type="password" autoComplete="new-password" value={next} onChange={(e) => setNext(e.target.value)} maxLength={128} />
          </Field>
          <Field>
            <span>New password again</span>
            <Input type="password" autoComplete="new-password" value={again} onChange={(e) => setAgain(e.target.value)} maxLength={128} />
          </Field>
        </div>
        {error && <FormError>{error}</FormError>}
        <div className="flex justify-end">
          <Button type="submit" disabled={busy}>
            {busy ? 'Changing…' : 'Change password'}
          </Button>
        </div>
      </form>
    </Card>
  );
}

function Sessions() {
  const { reload } = useAuth();
  const toast = useToast();
  const [version, setVersion] = useState(0);
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const list = useLoad((signal) => usersApi.ownSessions(signal), [version]);
  const items = list.data?.items ?? [];
  const others = items.filter((s) => !s.current).length;

  async function end(id: string, current: boolean) {
    setBusy(id);
    setError(null);
    try {
      await usersApi.endOwnSession(id);
      if (current) {
        reload();
        return;
      }
      toast('success', 'Session ended.');
      setVersion((v) => v + 1);
    } catch (failure) {
      setError(describeError(failure));
    } finally {
      setBusy(null);
    }
  }

  async function endOthers() {
    setBusy('others');
    setError(null);
    try {
      const answer = await usersApi.endOtherSessions();
      toast('success', answer.ended === 1 ? '1 other session ended.' : `${answer.ended} other sessions ended.`);
      setVersion((v) => v + 1);
    } catch (failure) {
      setError(describeError(failure));
    } finally {
      setBusy(null);
    }
  }

  return (
    <Card as="section" className="mt-5" aria-labelledby="sessions-title">
      <CardHeader>
        <div>
          <h2 id="sessions-title">Where you are signed in</h2>
          <CardDescription className="mt-1">End a session you do not recognize, then change your password.</CardDescription>
        </div>
        <Button variant="outline" onClick={endOthers} disabled={others === 0 || busy !== null}>
          <LogOut aria-hidden="true" />
          {busy === 'others' ? 'Ending…' : 'End all other sessions'}
        </Button>
      </CardHeader>
      {error && <FormError>{error}</FormError>}
      {list.loading && !list.data ? (
        <Loading label="Loading sessions" />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : (
        <ul className="m-0 grid list-none gap-2 p-0">
          {items.map((s) => (
            <li
              key={s.id}
              className={`flex flex-wrap items-center gap-3 rounded-xl border p-3 ${s.current ? 'border-primary/30 bg-primary/5' : ''}`}
            >
              <span className="inline-grid size-9 place-items-center rounded-lg bg-muted text-muted-foreground">
                <Laptop className="size-4.5" aria-hidden="true" />
              </span>
              <span className="min-w-0 flex-1 text-sm">
                <span className="flex items-center gap-2 font-medium">
                  {s.browser ?? 'Unknown browser'}
                  {s.current && <Badge variant="info">This browser</Badge>}
                </span>
                <span className="block text-xs text-muted-foreground">
                  {s.networkAddress ?? 'Address not recorded'} · started {dateTime(s.startedAt)} · last active{' '}
                  {dateTime(s.lastActivityAt)}
                </span>
              </span>
              <Button
                variant="outline"
                size="sm"
                disabled={busy !== null}
                aria-label={s.current ? 'Sign out of this browser' : `End session in ${s.browser ?? 'unknown browser'}`}
                onClick={() => end(s.id, s.current)}
              >
                {busy === s.id ? 'Ending…' : s.current ? 'Sign out' : 'End'}
              </Button>
            </li>
          ))}
        </ul>
      )}
    </Card>
  );
}

function SignIns() {
  const list = useLoad((signal) => usersApi.signIns(signal), []);
  const items: SignInEntry[] = list.data?.items ?? [];
  const tone = (r: SignInEntry['result']) => (r === 'success' ? 'success' : r === 'refused' ? 'warning' : 'danger');
  return (
    <Card as="section" className="mt-5" aria-labelledby="signins-title">
      <CardHeader>
        <div>
          <h2 id="signins-title">Sign-in history</h2>
          <CardDescription className="mt-1">Your last 100 sign-ins, sign-outs and refusals.</CardDescription>
        </div>
      </CardHeader>
      {list.loading && !list.data ? (
        <Loading label="Loading sign-in history" />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : items.length === 0 ? (
        <EmptyState title="No sign-ins recorded" />
      ) : (
        <>
          {items.some((e) => e.action === 'access.unusual_sign_in') && (
            <Alert variant="warning">An unusual sign-in is recorded. If it was not you, change your password now.</Alert>
          )}
          <Table wrapClassName="shadow-none">
            <TableHeader>
              <TableRow>
                <TableHead scope="col">Time</TableHead>
                <TableHead scope="col">Event</TableHead>
                <TableHead scope="col">Address</TableHead>
                <TableHead scope="col">Result</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {items.map((e) => (
                <TableRow key={e.id}>
                  <TableCell className="whitespace-nowrap text-muted-foreground tabular-nums">{dateTime(e.time)}</TableCell>
                  <TableCell>
                    {actionLabel(e.action)}
                    {e.reason && <span className="block text-xs text-muted-foreground">{e.reason.replace(/_/g, ' ')}</span>}
                  </TableCell>
                  <TableCell className="font-mono text-xs">{e.networkAddress ?? '—'}</TableCell>
                  <TableCell>
                    <Badge variant={tone(e.result)}>{e.result}</Badge>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </>
      )}
    </Card>
  );
}
