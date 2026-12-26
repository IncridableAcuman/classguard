import { useEffect, useState, type FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { AssignmentAnswer, Policy, PolicySettings, PolicyVersion } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { Dialog } from '../components/Dialog';
import { useToast } from '../components/Toasts';
import { AuditTrail } from '../components/AuditTrail';
import { dateTime } from '../format';
import { lockProblem, OS_NAMES, policyNameProblem, settingLabel, settingsSummary, settingValue } from '../policyText';
import { Alert, FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card, CardHeader } from '../components/ui/card';
import { Checkbox } from '../components/ui/checkbox';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { Breadcrumb, PageActions, PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { Circle, CircleCheck, CircleDashed } from 'lucide-react';
import { cn } from '../lib/utils';

const STEP_TONE: Record<string, string> = {
  done: 'border-success/25 bg-success/5',
  open: 'bg-muted/40',
  unavailable: 'border-dashed bg-muted/60 text-muted-foreground',
};

type Open = null | 'publish' | 'archive' | 'assign' | { restore: PolicyVersion };

/** One policy (FR-POL-001, FR-POL-002): draft, versions, assignments, and where it stands. */
export function PolicyDetailsPage() {
  const { id = '' } = useParams();
  const { can } = useAuth();
  const [open, setOpen] = useState<Open>(null);
  const [version, setVersion] = useState(0);
  const policy = useLoad((signal) => api.policy(id, signal), [id, version]);
  const refresh = () => setVersion((n) => n + 1);

  if (policy.loading && !policy.data) return <Loading label="Loading policy" />;
  if (policy.error) {
    if (policy.error instanceof ApiError && policy.error.status === 404) {
      return <ErrorState title="Policy not found" message="This policy does not exist or belongs to another organization." />;
    }
    return <ErrorState message={describeError(policy.error)} onRetry={policy.reload} />;
  }
  const p = policy.data;
  if (!p) return null;
  const manage = can('policy.manage') && p.state === 'active';

  return (
    <section aria-labelledby="policy-title">
      <Breadcrumb><Link to="/policies">Policies</Link> / {p.name}</Breadcrumb>
      <PageHeader>
        <div>
          <h1 id="policy-title">{p.name}</h1>
          <div className="mt-1.5 inline-flex flex-wrap gap-1.5">
            {p.state === 'archived' && <Badge>Archived</Badge>}
            {p.currentVersion === null ? (
              <Badge>Draft only</Badge>
            ) : (
              <Badge variant="success">Version {p.currentVersion} published</Badge>
            )}
            {p.currentVersion !== null && !p.draft.published && (
              <Badge variant="warning">Unpublished draft changes</Badge>
            )}
          </div>
        </div>
        {manage && (
          <PageActions>
            <Button variant="destructive" onClick={() => setOpen('archive')}>Archive…</Button>
          </PageActions>
        )}
      </PageHeader>

      <StatusCard policy={p} />

      <div className="grid grid-cols-[repeat(auto-fill,minmax(320px,1fr))] gap-4">
        <DraftCard policy={p} manage={manage} onSaved={refresh} onPublish={() => setOpen('publish')} />
        <AssignmentsCard policy={p} manage={manage} onChange={() => setOpen('assign')} />
      </div>

      <Card as="section" className="mt-5" aria-labelledby="versions-title">
        <h2 id="versions-title">Versions</h2>
        {p.versions.length === 0 ? (
          <EmptyState title="No published version yet">Publish the draft to create version 1.</EmptyState>
        ) : (
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead scope="col">Version</TableHead>
                <TableHead scope="col">Settings</TableHead>
                <TableHead scope="col">What changed</TableHead>
                <TableHead scope="col">Published by</TableHead>
                <TableHead scope="col">Time</TableHead>
                {manage && <TableHead scope="col"><span className="sr-only">Actions</span></TableHead>}
              </TableRow>
            </TableHeader>
            <TableBody>
              {p.versions.map((v) => (
                <TableRow key={v.version}>
                  <TableCell>
                    {v.version}
                    {v.version === p.currentVersion && <Badge variant="success"> current</Badge>}
                    {v.restoredFrom !== null && <div className="text-muted-foreground text-xs">Restored from version {v.restoredFrom}</div>}
                  </TableCell>
                  <TableCell>{settingsSummary(v.settings)}</TableCell>
                  <TableCell>
                    <ul className="m-0 list-none p-0">
                      {v.changes.map((c) => (
                        <li key={c.setting}>
                          {settingLabel(c.setting)}: {settingValue(c.setting, c.before)} → {settingValue(c.setting, c.after)}
                        </li>
                      ))}
                    </ul>
                  </TableCell>
                  <TableCell>{v.publishedBy.name}</TableCell>
                  <TableCell>{dateTime(v.publishedAt)}</TableCell>
                  {manage && (
                    <TableCell>
                      {v.version !== p.currentVersion && (
                        <Button variant="outline" size="sm" onClick={() => setOpen({ restore: v })}>
                          Restore…
                        </Button>
                      )}
                    </TableCell>
                  )}
                </TableRow>
              ))}
            </TableBody>
        </Table>
        )}
      </Card>

      {can('audit.read') && <AuditTrail targetId={p.id} version={version} subject="policy" />}

      {open === 'publish' && <PublishDialog policy={p} onClose={() => setOpen(null)} onDone={refresh} />}
      {open && typeof open === 'object' && (
        <PublishDialog policy={p} restore={open.restore} onClose={() => setOpen(null)} onDone={refresh} />
      )}
      {open === 'archive' && <ArchiveDialog policy={p} onClose={() => setOpen(null)} onStale={refresh} />}
      {open === 'assign' && <AssignDialog policy={p} onClose={() => setOpen(null)} onDone={refresh} />}
    </section>
  );
}

/**
 * The stages kept apart on purpose: created, published, assigned, delivered, applied. Delivery and results need the
 * agent (FR-POL-003, FR-POL-004; B-11), so the console never shows them as reached.
 */
function StatusCard({ policy }: { policy: Policy }) {
  const steps: { label: string; state: 'done' | 'open' | 'unavailable'; text: string }[] = [
    { label: 'Created', state: 'done', text: dateTime(policy.createdAt) },
    {
      label: 'Published',
      state: policy.currentVersion === null ? 'open' : 'done',
      text: policy.currentVersion === null ? 'No version yet' : `Version ${policy.currentVersion}`,
    },
    {
      label: 'Assigned',
      state: policy.groups.length === 0 ? 'open' : 'done',
      text: policy.groups.length === 0 ? 'No group' : `${policy.groups.length} ${policy.groups.length === 1 ? 'group' : 'groups'}`,
    },
    { label: 'Delivered to devices', state: 'unavailable', text: 'Not available: needs the ClassGuard agent' },
    { label: 'Applied by devices', state: 'unavailable', text: 'Not available: results come only from agents' },
  ];
  return (
    <Card as="section" className="mt-5" aria-labelledby="status-title">
      <h2 id="status-title">Where this policy stands</h2>
      <ol className="m-0 mb-3 grid list-none grid-cols-[repeat(auto-fit,minmax(170px,1fr))] gap-2 p-0">
        {steps.map((s) => (
          <li key={s.label} className={cn('flex flex-col gap-0.5 rounded-lg border px-3 py-2.5 text-sm', STEP_TONE[s.state])}>
            <strong className="flex items-center gap-1.5">
              {s.state === 'done' ? (
                <CircleCheck className="size-4 text-success" aria-hidden="true" />
              ) : s.state === 'open' ? (
                <Circle className="size-4 text-muted-foreground" aria-hidden="true" />
              ) : (
                <CircleDashed className="size-4 text-muted-foreground" aria-hidden="true" />
              )}
              {s.label}
            </strong>
            <span>{s.text}</span>
          </li>
        ))}
      </ol>
      <p className="text-muted-foreground text-xs">
        Assigning decides which devices are meant to receive the policy. No device has received or applied it: the agent
        that delivers policies and reports results is not available yet (blocker B-11).
      </p>
    </Card>
  );
}

function DraftCard({
  policy,
  manage,
  onSaved,
  onPublish,
}: {
  policy: Policy;
  manage: boolean;
  onSaved: () => void;
  onPublish: () => void;
}) {
  const toast = useToast();
  const [name, setName] = useState(policy.name);
  const [firewall, setFirewall] = useState(policy.draft.settings.firewall === true);
  const [lock, setLock] = useState(policy.draft.settings.screenLockMinutes?.toString() ?? '');
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    setName(policy.name);
    setFirewall(policy.draft.settings.firewall === true);
    setLock(policy.draft.settings.screenLockMinutes?.toString() ?? '');
  }, [policy]);

  const settings: PolicySettings = { firewall: firewall ? true : null, screenLockMinutes: lock.trim() === '' ? null : Number(lock.trim()) };
  const dirty =
    name !== policy.name ||
    settings.firewall !== policy.draft.settings.firewall ||
    settings.screenLockMinutes !== policy.draft.settings.screenLockMinutes;
  const empty = settings.firewall === null && settings.screenLockMinutes === null;

  async function onSave(event: FormEvent) {
    event.preventDefault();
    const issue = policyNameProblem(name) ?? lockProblem(lock);
    setProblem(issue);
    if (issue) return;
    setBusy(true);
    try {
      await api.changePolicy(policy.id, { name, settings }, policy.revision);
      toast('success', 'Draft saved. It is not published yet.');
      onSaved();
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'old_revision') onSaved();
      setProblem(
        failure instanceof ApiError && failure.code === 'already_exists'
          ? 'Another policy already has this name.'
          : failure instanceof ApiError && failure.field?.startsWith('settings.')
            ? `The server refused the value of ${settingLabel(failure.field.slice(9))}.`
            : describeError(failure),
      );
    } finally {
      setBusy(false);
    }
  }

  if (!manage) {
    return (
      <Card as="section" aria-labelledby="draft-title">
        <h2 id="draft-title">Draft</h2>
        <p>{settingsSummary(policy.draft.settings)}</p>
        <p className="text-muted-foreground text-xs">Last changed {dateTime(policy.draft.changedAt)} by {policy.draft.changedBy}</p>
      </Card>
    );
  }

  return (
    <Card as="section" aria-labelledby="draft-title">
      <h2 id="draft-title">Draft</h2>
      <form onSubmit={onSave} noValidate>
        <Field>
          <span>Name</span>
          <Input value={name} maxLength={100} onChange={(e) => setName(e.target.value)} />
        </Field>
        <fieldset className="m-0 mb-3 flex flex-col gap-2 border-0 p-0 [&_legend]:mb-2 [&_legend]:text-sm [&_legend]:font-medium [&>label]:inline-flex [&>label]:items-center [&>label]:gap-2 [&>label]:text-sm">
          <legend>Settings</legend>
          <label>
            <Checkbox type="checkbox" checked={firewall} onChange={(e) => setFirewall(e.target.checked)} />
            Turn the firewall on
          </label>
          <Field>
            <span>Screen lock after (minutes, 1–60; empty = not managed)</span>
            <Input inputMode="numeric" value={lock} onChange={(e) => setLock(e.target.value)} aria-label="Screen lock minutes" />
          </Field>
        </fieldset>
        {problem && <FormError>{problem}</FormError>}
        <p className="text-muted-foreground text-xs">Last changed {dateTime(policy.draft.changedAt)} by {policy.draft.changedBy}</p>
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <Button variant="outline" type="submit" disabled={busy || !dirty}>{busy ? 'Saving…' : 'Save draft'}</Button>
          <Button
           
           
            onClick={onPublish}
            disabled={busy || dirty || empty || policy.draft.published}
            title={dirty ? 'Save the draft first' : policy.draft.published ? 'The draft equals the current version' : undefined}>
            Publish…
          </Button>
        </div>
        {empty && <p className="text-muted-foreground text-xs">Choose at least one setting before publishing.</p>}
        {dirty && <p className="text-muted-foreground text-xs">Save the draft before publishing.</p>}
      </form>
    </Card>
  );
}

function AssignmentsCard({ policy, manage, onChange }: { policy: Policy; manage: boolean; onChange: () => void }) {
  return (
    <Card as="section" aria-labelledby="assign-title">
      <CardHeader>
        <h2 id="assign-title">Assigned groups</h2>
        {manage && (
          <Button variant="outline" size="sm" onClick={onChange} disabled={policy.currentVersion === null}
            title={policy.currentVersion === null ? 'Publish a version first' : undefined}>
            Change…
          </Button>
        )}
      </CardHeader>
      {policy.groups.length === 0 ? (
        <p className="text-muted-foreground">
          Not assigned.{policy.currentVersion === null && manage ? ' A published version is needed before assigning.' : ''}
        </p>
      ) : (
        <ul className="m-0 flex list-none flex-wrap gap-1.5 p-0 [&_li]:rounded-full [&_li]:bg-secondary [&_li]:px-2.5 [&_li]:py-0.5 [&_li]:text-xs [&_li]:font-medium">
          {policy.groups.map((g) => (
            <li key={g.id}><Link to={`/groups/${g.id}`}>{g.name ?? g.id}</Link></li>
          ))}
        </ul>
      )}
    </Card>
  );
}

function verificationText(failure: unknown): string | null {
  return failure instanceof ApiError && failure.code === 'verification_required'
    ? 'Second-factor verification required. The server refused this change because it needs a verification within the last 5 minutes, and second-factor verification is not available yet (decision B-8 is open). Nothing was changed.'
    : null;
}

function PublishDialog({
  policy,
  restore,
  onClose,
  onDone,
}: {
  policy: Policy;
  restore?: PolicyVersion;
  onClose: () => void;
  onDone: () => void;
}) {
  const toast = useToast();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const next = (policy.currentVersion ?? 0) + 1;
  const content = restore ? restore.settings : policy.draft.settings;

  async function onConfirm() {
    setBusy(true);
    setError(null);
    try {
      const answer = restore
        ? await api.restorePolicyVersion(policy.id, restore.version)
        : await api.publishPolicy(policy.id, policy.revision);
      toast('success', `Version ${answer.version} of ${policy.name} published.`);
      onDone();
      onClose();
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'old_revision') onDone();
      setError(
        verificationText(failure) ??
          (failure instanceof ApiError && failure.field === 'unchanged'
            ? 'Nothing to publish: the content equals the current version.'
            : describeError(failure)),
      );
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog title={restore ? `Restore version ${restore.version}` : 'Publish draft'} onClose={onClose} busy={busy}>
      <p>
        This creates <strong>version {next}</strong> of {policy.name} with: {settingsSummary(content)}.
      </p>
      <ul className="my-3 list-disc space-y-1 pl-5 text-sm">
        <li>A published version can never be changed; a later change needs a new version.</li>
        <li>
          {policy.groups.length === 0
            ? 'The policy is not assigned, so no device is meant to receive it yet.'
            : `It becomes the version meant for the devices of ${policy.groups.length} assigned ${policy.groups.length === 1 ? 'group' : 'groups'}. Delivery needs the agent, which is not available yet.`}
        </li>
      </ul>
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy}>Cancel</Button>
        <Button onClick={onConfirm} disabled={busy}>
          {busy ? 'Publishing…' : `Publish version ${next}`}
        </Button>
      </div>
    </Dialog>
  );
}

function ArchiveDialog({ policy, onClose, onStale }: { policy: Policy; onClose: () => void; onStale: () => void }) {
  const toast = useToast();
  const navigate = useNavigate();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const assigned = policy.groups.length > 0;

  async function onArchive() {
    setBusy(true);
    setError(null);
    try {
      await api.archivePolicy(policy.id);
      toast('success', `Policy ${policy.name} archived.`);
      navigate('/policies', { replace: true });
    } catch (failure) {
      setError(
        failure instanceof ApiError && failure.field === 'still_assigned'
          ? 'The policy is still assigned. Remove all group assignments first.'
          : describeError(failure),
      );
      onStale();
      setBusy(false);
    }
  }

  return (
    <Dialog title="Archive policy" onClose={onClose} busy={busy}>
      {assigned ? (
        <p>
          <strong>{policy.name}</strong> is assigned to {policy.groups.length}{' '}
          {policy.groups.length === 1 ? 'group' : 'groups'}. Remove all assignments before archiving.
        </p>
      ) : (
        <p>
          Archive <strong>{policy.name}</strong>? It disappears from the policy list and cannot be changed or assigned
          any more. Its versions and history stay readable.
        </p>
      )}
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy} data-autofocus>Cancel</Button>
        <Button variant="destructive" onClick={onArchive} disabled={busy || assigned}>
          {busy ? 'Archiving…' : 'Archive policy'}
        </Button>
      </div>
    </Dialog>
  );
}

function AssignDialog({ policy, onClose, onDone }: { policy: Policy; onClose: () => void; onDone: () => void }) {
  const toast = useToast();
  const groups = useLoad((signal) => api.groups(undefined, signal), []);
  const [chosen, setChosen] = useState<Set<string>>(new Set(policy.groups.map((g) => g.id)));
  const [preview, setPreview] = useState<AssignmentAnswer | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  function toggle(id: string, on: boolean) {
    const next = new Set(chosen);
    if (on) next.add(id);
    else next.delete(id);
    setChosen(next);
    setPreview(null);
  }

  async function onPreview() {
    setBusy(true);
    setError(null);
    try {
      setPreview(await api.assignPolicy(policy.id, [...chosen], true));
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
      // PA-36 is open: assignments carry no revision, so the server replaces the set as sent. Re-read the policy
      // first so that a change made by someone else after this dialog opened is not overwritten unseen. This
      // narrows the window; only a revision on the server (PA-36) would close it.
      const fresh = await api.policy(policy.id);
      const before = new Set(policy.groups.map((g) => g.id));
      if (fresh.groups.length !== before.size || fresh.groups.some((g) => !before.has(g.id))) {
        setError(
          'Someone else changed the assignments of this policy after you opened this dialog. Nothing was saved. Close the dialog to see the current groups, then try again.',
        );
        setPreview(null);
        onDone();
        return;
      }
      const answer = await api.assignPolicy(policy.id, [...chosen], false);
      toast('success', answer.changed ? `Assignments of ${policy.name} saved.` : 'Nothing changed.');
      onDone();
      onClose();
    } catch (failure) {
      setError(verificationText(failure) ?? describeError(failure));
      setPreview(null);
    } finally {
      setBusy(false);
    }
  }

  const items = groups.data?.items ?? [];
  return (
    <Dialog title={`Assign ${policy.name}`} onClose={onClose} busy={busy}>
      <p className="text-muted-foreground text-xs">Choose the groups whose devices are meant to receive version {policy.currentVersion}.</p>
      <div className="my-3 max-h-64 overflow-auto rounded-lg border p-1.5">
        {groups.loading ? (
          <Loading label="Loading groups" />
        ) : groups.error ? (
          <FormError>{describeError(groups.error)}</FormError>
        ) : items.length === 0 ? (
          <p className="text-muted-foreground">No groups exist. Create one on the Groups page.</p>
        ) : (
          items.map((g) => (
            <label key={g.id} className="flex cursor-pointer items-center gap-2.5 rounded-md px-2 py-1.5 text-sm hover:bg-accent">
              <Checkbox type="checkbox" checked={chosen.has(g.id)} onChange={(e) => toggle(g.id, e.target.checked)} />
              {g.name} <span className="text-muted-foreground text-xs">{g.deviceCount} {g.deviceCount === 1 ? 'device' : 'devices'}</span>
            </label>
          ))
        )}
      </div>
      {preview && (
        <Alert role="status">
          <strong>
            {preview.totalDevices} {preview.totalDevices === 1 ? 'device' : 'devices'} would be meant to receive this policy
          </strong>
          {preview.totalDevices > 0 && (
            <ul className="m-0 list-none p-0">
              {Object.entries(preview.affectedDevices).map(([os, n]) => (
                <li key={os}>{OS_NAMES[os] ?? os}: {n}</li>
              ))}
            </ul>
          )}
          <div className="text-muted-foreground text-xs">
            {chosen.size === 0 ? 'No group chosen: the policy would no longer be assigned. ' : ''}
            Counts pending and active devices. Later members of these groups are included automatically.
          </div>
        </Alert>
      )}
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy}>Cancel</Button>
        {preview ? (
          <Button onClick={onConfirm} disabled={busy}>
            {busy ? 'Saving…' : 'Confirm assignment'}
          </Button>
        ) : (
          <Button onClick={onPreview} disabled={busy || groups.loading}>
            {busy ? 'Checking…' : 'Preview'}
          </Button>
        )}
      </div>
    </Dialog>
  );
}
