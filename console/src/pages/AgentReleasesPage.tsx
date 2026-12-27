import { useRef, useState, type FormEvent } from 'react';
import { ApiError, describeError } from '../api/client';
import {
  agentInstallerApi, agentReleaseApi, type InstallerSystem, installerVersionOk, nextStage, parseSignedRelease, partBase64, type AgentRelease, type KeyId, type ReleaseCounts,
  type ReleaseOverview, type ReleaseState,
} from '../api/agentReleases';
import { Dialog } from '../components/Dialog';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { useLoad } from '../components/useLoad';
import { dateTime } from '../format';
import { L, t } from '../i18n';
import { FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { PageActions, PageHeader } from '../components/ui/page-header';
import { Textarea } from '../components/ui/textarea';

const STATE_LABEL: Record<ReleaseState, string> = {
  uploading: L('Uploading'), registered: L('Ready'), rolling: L('Rolling out'), stopped: L('Stopped'),
};
const STATE_BADGE: Record<ReleaseState, 'neutral' | 'info' | 'success' | 'danger'> = {
  uploading: 'neutral', registered: 'info', rolling: 'success', stopped: 'danger',
};
const KEY_LABEL: Record<KeyId, string> = { primary: L('Primary key'), reserve: L('Reserve key') };

/** The translated sentence of a refusal of the release routes. */
export function releaseProblem(failure: unknown): string {
  if (failure instanceof ApiError) {
    switch (failure.code) {
      case 'key_missing': return t('Enter the public key named by the release first.');
      case 'version_exists': return t('This version is registered for this system already.');
      case 'parts_missing': return t('Parts of the program file are missing.');
      case 'package_mismatch': return t('The program file does not match the signed size and checksum.');
      case 'too_early': return t('The next stage starts at least 24 hours after the first.');
      case 'no_answer_unconfirmed': return t('Confirm the number of computers without an answer.');
      case 'repeat_used': return t('The stopped stage was repeated once already.');
      case 'not_msi': return t('The file is not a Windows Installer package.');
      case 'not_deb': return t('The file is not a Debian package.');
      case 'state_conflict': return t('The release is not in a state that allows this.');
      case 'revision_conflict': return t('Changed by someone else. Refresh and try again.');
      case 'invalid_value':
        if (failure.field === 'signature') return t('The signature does not match the description and key.');
        if (failure.field === 'description') return t('The signed description is not one this agent reads.');
        if (failure.field === 'publicKey') return t('Enter the public key printed by classguard-release public.');
        break;
    }
  }
  return describeError(failure);
}

/**
 * Map 6.10, 6.11 (FR-AGENT-008, FR-AGENT-009): for the Platform Operator, the update keys, the agent releases with
 * their stages and counts (numbers only, no computer names), and the agent versions in use.
 */
export function AgentReleasesPage() {
  const overview = useLoad((signal) => agentReleaseApi.overview(signal), []);
  const [adding, setAdding] = useState(false);
  const o = overview.data;
  return (
    <section aria-labelledby="releases-title">
      <PageHeader>
        <div>
          <h1 id="releases-title">{t('Agent releases')}</h1>
          <p className="text-muted-foreground">
            {t('Signed agent versions, their staged rollout and the versions on computers.')}
          </p>
        </div>
        <PageActions>
          <Button variant="outline" onClick={overview.reload} disabled={overview.loading}>{t('Refresh')}</Button>
          {o && <Button onClick={() => setAdding(true)}>{t('Add release')}</Button>}
        </PageActions>
      </PageHeader>
      {overview.loading && !o ? (
        <Loading label={t('Loading agent releases')} />
      ) : overview.error ? (
        <ErrorState message={describeError(overview.error)} onRetry={overview.reload} />
      ) : o ? (
        <>
          <KeysCard overview={o} onChanged={overview.reload} />
          <InstallerCard system="windows" />
          <InstallerCard system="linux" />
          <Card className="mb-5" aria-labelledby="versions-title" role="region">
            <h2 id="versions-title">{t('Versions in use')}</h2>
            {o.versionsInUse.length === 0 ? (
              <p className="text-muted-foreground">{t('No computer has reported its agent version yet.')}</p>
            ) : (
              <div className="flex flex-wrap gap-2">
                {o.versionsInUse.map((v) => (
                  <Badge key={v.version} variant="outline">
                    {t('{version}: {count} computers', { version: v.version, count: v.devices })}
                  </Badge>
                ))}
              </div>
            )}
          </Card>
          {o.items.length === 0 ? (
            <EmptyState title={t('No agent releases')}>
              {t('Sign a release offline with classguard-release, then add it here.')}
            </EmptyState>
          ) : (
            o.items.map((r) => <ReleaseCard key={r.id} release={r} partSize={o.partSize} onChanged={overview.reload} />)
          )}
          {adding && (
            <AddReleaseDialog partSize={o.partSize} onClose={() => setAdding(false)}
              onDone={() => { setAdding(false); overview.reload(); }} />
          )}
        </>
      ) : null}
    </section>
  );
}

function KeysCard({ overview, onChanged }: { overview: ReleaseOverview; onChanged: () => void }) {
  const [editing, setEditing] = useState<KeyId | null>(null);
  return (
    <Card className="mb-5" role="region" aria-labelledby="keys-title">
      <h2 id="keys-title">{t('Update keys')}</h2>
      <p className="text-muted-foreground mb-3 text-sm">
        {t('The public halves of the offline signing keys built into the agent. The server checks every release with them.')}
      </p>
      <ul className="grid gap-2 sm:grid-cols-2">
        {(['primary', 'reserve'] as KeyId[]).map((id) => {
          const key = overview.keys.find((k) => k.keyId === id);
          return (
            <li key={id} className="rounded-md border p-3">
              <div className="flex items-center justify-between gap-2">
                <strong>{t(KEY_LABEL[id])}</strong>
                <Button size="sm" variant="outline" onClick={() => setEditing(id)}>
                  {key ? t('Change') : t('Enter')}
                </Button>
              </div>
              {key ? (
                <div className="text-muted-foreground mt-1 text-sm">
                  <code className="break-all">{key.publicKey}</code>
                  <div>{t('{name}, {time}', { name: key.changedByName, time: dateTime(key.changedAt) })}</div>
                </div>
              ) : (
                <div className="text-muted-foreground mt-1 text-sm">{t('Not entered')}</div>
              )}
            </li>
          );
        })}
      </ul>
      {editing && (
        <KeyDialog keyId={editing} onClose={() => setEditing(null)}
          onDone={() => { setEditing(null); onChanged(); }} />
      )}
    </Card>
  );
}

function KeyDialog({ keyId, onClose, onDone }: { keyId: KeyId; onClose: () => void; onDone: () => void }) {
  const [value, setValue] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const toast = useToast();
  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (!value.trim()) {
      setProblem(t('Enter the public key printed by classguard-release public.'));
      return;
    }
    setBusy(true);
    try {
      await agentReleaseApi.setKey(keyId, value.trim());
      toast('success', t('Key saved.'));
      onDone();
    } catch (failure) {
      setBusy(false);
      setProblem(releaseProblem(failure));
    }
  }
  return (
    <Dialog title={t(KEY_LABEL[keyId])} onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        <Field>
          <span>{t('Public key (base64)')}</span>
          <Input value={value} onChange={(e) => setValue(e.target.value)} aria-invalid={!!problem} />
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

/** Sends the parts not stored yet, then completes the release. */
async function upload(release: AgentRelease, file: Blob, partSize: number, progress: (done: number) => void) {
  const parts = Math.max(1, Math.ceil(file.size / partSize));
  for (let i = release.partsStored; i < parts; i++) {
    await agentReleaseApi.part(release.id, i, await partBase64(file, i, partSize));
    progress(i + 1);
  }
  return agentReleaseApi.complete(release.id);
}

function AddReleaseDialog({ partSize, onClose, onDone }: { partSize: number; onClose: () => void; onDone: () => void }) {
  const [signedFile, setSignedFile] = useState<File | null>(null);
  const [program, setProgram] = useState<File | null>(null);
  const [notes, setNotes] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  const [progress, setProgress] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const toast = useToast();

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (!signedFile || !program) {
      setProblem(t('Choose the signed description (release.json) and the program file.'));
      return;
    }
    const signed = parseSignedRelease(await signedFile.text());
    if (!signed) {
      setProblem(t('The chosen description is not a release.json of classguard-release sign.'));
      return;
    }
    setBusy(true);
    setProblem(null);
    try {
      const release = await agentReleaseApi.register(signed, notes);
      if (program.size !== release.size) {
        setBusy(false);
        setProblem(t('The program file does not match the signed size and checksum.'));
        await agentReleaseApi.remove(release.id).catch(() => undefined);
        return;
      }
      setProgress(t('Sending part {done} of {all}', { done: 0, all: release.partsExpected }));
      await upload(release, program, partSize,
        (done) => setProgress(t('Sending part {done} of {all}', { done, all: release.partsExpected })));
      toast('success', t('Release {version} is ready to roll out.', { version: release.version }));
      onDone();
    } catch (failure) {
      setBusy(false);
      setProgress(null);
      setProblem(releaseProblem(failure));
    }
  }

  return (
    <Dialog title={t('Add release')} onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        <Field>
          <span>{t('Signed description (release.json)')}</span>
          <Input type="file" accept=".json,application/json"
            onChange={(e) => setSignedFile(e.target.files?.[0] ?? null)} />
        </Field>
        <Field>
          <span>{t('Program file')}</span>
          <Input type="file" onChange={(e) => setProgram(e.target.files?.[0] ?? null)} />
        </Field>
        <Field>
          <span>{t('Notes (optional)')}</span>
          <Textarea value={notes} maxLength={500} onChange={(e) => setNotes(e.target.value)} />
        </Field>
        {progress && <p role="status" className="text-muted-foreground text-sm">{progress}</p>}
        {problem && <FormError>{problem}</FormError>}
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <Button variant="outline" onClick={onClose} disabled={busy}>{t('Cancel')}</Button>
          <Button type="submit" disabled={busy}>{busy ? t('Sending…') : t('Add')}</Button>
        </div>
      </form>
    </Dialog>
  );
}

function Counts({ label, counts }: { label: string; counts: ReleaseCounts }) {
  const items: [string, number][] = [
    [L('Fetched'), counts.fetched], [L('Installing'), counts.installing], [L('Confirmed'), counts.confirmed],
    [L('Returned to the earlier version'), counts.rolledBack], [L('Refused'), counts.refused],
    [L('No answer'), counts.noAnswer],
  ];
  return (
    <div>
      <div className="text-muted-foreground text-sm">{label}</div>
      <dl className="mt-1 flex flex-wrap gap-x-4 gap-y-1 text-sm">
        {items.map(([name, value]) => (
          <div key={name} className="flex gap-1"><dt>{t(name)}:</dt><dd className="font-semibold">{value}</dd></div>
        ))}
      </dl>
    </div>
  );
}

type Action = { kind: 'stage'; stage: number } | { kind: 'stop' } | { kind: 'repeat' } | { kind: 'delete' };

function ReleaseCard({ release: r, partSize, onChanged }: {
  release: AgentRelease; partSize: number; onChanged: () => void;
}) {
  const [action, setAction] = useState<Action | null>(null);
  const [resuming, setResuming] = useState<string | null>(null);
  const [problem, setProblem] = useState<string | null>(null);
  const fileInput = useRef<HTMLInputElement>(null);
  const toast = useToast();
  const next = nextStage(r);
  const name = `${r.version} · ${r.os}-${r.arch}`;

  async function resume(file: File) {
    setProblem(null);
    if (file.size !== r.size) {
      setProblem(t('The program file does not match the signed size and checksum.'));
      return;
    }
    try {
      setResuming(t('Sending part {done} of {all}', { done: r.partsStored, all: r.partsExpected }));
      await upload(r, file, partSize,
        (done) => setResuming(t('Sending part {done} of {all}', { done, all: r.partsExpected })));
      toast('success', t('Release {version} is ready to roll out.', { version: r.version }));
      onChanged();
    } catch (failure) {
      setProblem(releaseProblem(failure));
    } finally {
      setResuming(null);
    }
  }

  return (
    <Card className="mb-4" role="region" aria-label={t('Release {name}', { name })}>
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div>
          <h2 className="mb-1">{name}</h2>
          <div className="flex flex-wrap items-center gap-2 text-sm">
            <Badge variant={STATE_BADGE[r.state]}>{t(STATE_LABEL[r.state])}</Badge>
            {r.stage > 0 && <Badge variant="outline">{t('Stage {stage}%', { stage: r.stage })}</Badge>}
            {r.downgradeAllowed && <Badge variant="warning">{t('May replace a newer version')}</Badge>}
            <span className="text-muted-foreground">
              {t('{key}, {size} bytes, added by {name} {time}', {
                key: t(KEY_LABEL[r.keyId]), size: r.size, name: r.createdByName, time: dateTime(r.createdAt),
              })}
            </span>
          </div>
          {r.notes && <p className="mt-2 whitespace-pre-line">{r.notes}</p>}
          {r.state === 'stopped' && r.stopReason && (
            <p className="mt-2 text-sm">{t('Stopped {time}: {reason}', { time: dateTime(r.stoppedAt), reason: r.stopReason })}</p>
          )}
          {r.state === 'rolling' && r.stage === 5 && r.nextStageFrom && (
            <p className="text-muted-foreground mt-1 text-sm">
              {t('Stage 25% may start from {time}.', { time: dateTime(r.nextStageFrom) })}
            </p>
          )}
        </div>
        <div className="flex flex-wrap gap-2">
          {r.state === 'uploading' && (
            <>
              <input ref={fileInput} type="file" className="hidden" aria-label={t('Program file of {name}', { name })}
                onChange={(e) => { const f = e.target.files?.[0]; if (f) void resume(f); }} />
              <Button size="sm" onClick={() => fileInput.current?.click()} disabled={!!resuming}>
                {t('Send the program file')}
              </Button>
            </>
          )}
          {next !== null && (
            <Button size="sm" onClick={() => setAction({ kind: 'stage', stage: next })}>
              {t('Start stage {stage}%', { stage: next })}
            </Button>
          )}
          {r.state === 'rolling' && (
            <Button size="sm" variant="destructive" onClick={() => setAction({ kind: 'stop' })}>{t('Stop')}</Button>
          )}
          {r.state === 'stopped' && !r.repeated && (
            <Button size="sm" variant="outline" onClick={() => setAction({ kind: 'repeat' })}>{t('Repeat the stage')}</Button>
          )}
          {(r.state === 'uploading' || r.state === 'registered') && (
            <Button size="sm" variant="outline" onClick={() => setAction({ kind: 'delete' })}>{t('Delete')}</Button>
          )}
        </div>
      </div>
      {r.state === 'uploading' && (
        <p className="text-muted-foreground mt-2 text-sm">
          {resuming ?? t('{stored} of {all} parts of the program file stored.', { stored: r.partsStored, all: r.partsExpected })}
        </p>
      )}
      {problem && <FormError>{problem}</FormError>}
      {r.stage > 0 && (
        <div className="mt-3 grid gap-3 sm:grid-cols-2">
          <Counts label={t('This stage')} counts={r.stageCounts} />
          <Counts label={t('All stages')} counts={r.totalCounts} />
        </div>
      )}
      {action && (
        <ActionDialog release={r} action={action} onClose={() => setAction(null)}
          onDone={() => { setAction(null); onChanged(); }} />
      )}
    </Card>
  );
}

function ActionDialog({ release: r, action, onClose, onDone }: {
  release: AgentRelease; action: Action; onClose: () => void; onDone: () => void;
}) {
  const [reason, setReason] = useState('');
  const [confirmed, setConfirmed] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const toast = useToast();
  const noAnswer = action.kind === 'stage' ? r.stageCounts.noAnswer : 0;
  const withReason = action.kind === 'stop' || action.kind === 'repeat';
  const title = action.kind === 'stage' ? t('Start stage {stage}%', { stage: action.stage })
    : action.kind === 'stop' ? t('Stop the rollout') : action.kind === 'repeat' ? t('Repeat the stage')
      : t('Delete release');

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (withReason && (!reason.trim() || reason.trim().length > 500)) {
      setProblem(t('Enter a reason of at most 500 characters.'));
      return;
    }
    if (noAnswer > 0 && Number(confirmed.trim()) !== noAnswer) {
      setProblem(t('Enter the number of computers without an answer: {count}.', { count: noAnswer }));
      return;
    }
    setBusy(true);
    try {
      if (action.kind === 'stage') {
        await agentReleaseApi.stage(r.id, action.stage, r.revision, noAnswer > 0 ? noAnswer : undefined);
        toast('success', t('Stage {stage}% started.', { stage: action.stage }));
      } else if (action.kind === 'stop') {
        await agentReleaseApi.stop(r.id, reason.trim(), r.revision);
        toast('success', t('Rollout stopped.'));
      } else if (action.kind === 'repeat') {
        await agentReleaseApi.repeat(r.id, reason.trim(), r.revision);
        toast('success', t('Stage repeated.'));
      } else {
        await agentReleaseApi.remove(r.id);
        toast('success', t('Release deleted.'));
      }
      onDone();
    } catch (failure) {
      setBusy(false);
      setProblem(releaseProblem(failure));
    }
  }

  return (
    <Dialog title={title} onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        {action.kind === 'stage' && (
          <p className="mb-3">
            {action.stage === 5
              ? t('About 5% of the computers of this system, at least one, get the new version.')
              : action.stage === 25
                ? t('About 25% of the computers get the new version.')
                : t('Every computer of this system gets the new version.')}
          </p>
        )}
        {action.kind === 'stop' && <p className="mb-3">{t('No further computer gets this version. Computers that have it keep it.')}</p>}
        {action.kind === 'repeat' && <p className="mb-3">{t('The stopped stage runs once more. This is possible only once.')}</p>}
        {action.kind === 'delete' && <p className="mb-3">{t('The release and its stored program file are deleted.')}</p>}
        {noAnswer > 0 && (
          <Field>
            <span>{t('{count} computers fetched the version over an hour ago and did not answer. Enter this number to go on.', { count: noAnswer })}</span>
            <Input inputMode="numeric" value={confirmed} onChange={(e) => setConfirmed(e.target.value)} />
          </Field>
        )}
        {withReason && (
          <Field>
            <span>{t('Reason')}</span>
            <Textarea value={reason} maxLength={500} onChange={(e) => setReason(e.target.value)} aria-invalid={!!problem} />
          </Field>
        )}
        {problem && <FormError>{problem}</FormError>}
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <Button variant="outline" onClick={onClose} disabled={busy}>{t('Cancel')}</Button>
          <Button type="submit" variant={action.kind === 'stop' || action.kind === 'delete' ? 'destructive' : 'default'}
            disabled={busy}>
            {busy ? t('Saving…') : title}
          </Button>
        </div>
      </form>
    </Dialog>
  );
}

/** What differs between the Windows MSI (D-177) and the Linux Debian package (D-264). */
const INSTALLER_KIND: Record<InstallerSystem, {
  title: () => string; about: () => string; none: () => string; extension: string; label: () => string;
  choose: () => string; file: RegExp;
}> = {
  windows: {
    title: () => t('Windows installer'),
    about: () => t('The MSI built with build-msi.sh for this server. Schools download it next to their room code.'),
    none: () => t('No installer uploaded. Schools see only the manual command.'),
    extension: '.msi',
    label: () => t('Installer file (.msi)'),
    choose: () => t('Choose the .msi file built with build-msi.sh.'),
    file: /(\d+\.\d+\.\d+)\.msi$/i,
  },
  linux: {
    title: () => t('Linux package'),
    about: () => t('The Debian package (amd64) built with build-deb.sh for this server, for Ubuntu, Debian and Mint. Schools download it next to their room code.'),
    none: () => t('No Linux package uploaded. Schools see only the Windows installer and the manual command.'),
    extension: '.deb',
    label: () => t('Package file (.deb)'),
    choose: () => t('Choose the .deb file built with build-deb.sh.'),
    file: /_(\d+\.\d+\.\d+)_amd64\.deb$/i,
  },
};

/**
 * Map 6.4: an installer of this server, the Windows MSI (D-177) or the Linux Debian package (D-264). Schools download
 * it next to their room code; a new upload replaces the earlier one of the same system.
 */
function InstallerCard({ system }: { system: InstallerSystem }) {
  const kind = INSTALLER_KIND[system];
  const all = useLoad((signal) => agentInstallerApi.list(signal), []);
  const list = { ...all, data: all.data && { ...all.data, items: all.data.items.filter((i) => i.system === system) } };
  const [adding, setAdding] = useState(false);
  const [removing, setRemoving] = useState<string | null>(null);
  const [problem, setProblem] = useState<string | null>(null);
  const toast = useToast();
  const ready = list.data?.items.find((i) => i.state === 'ready');
  const unfinished = list.data?.items.filter((i) => i.state === 'uploading') ?? [];

  async function remove(id: string) {
    setRemoving(id);
    setProblem(null);
    try {
      await agentInstallerApi.remove(id);
      toast('success', t('Installer deleted.'));
      list.reload();
    } catch (failure) {
      setProblem(releaseProblem(failure));
    } finally {
      setRemoving(null);
    }
  }

  return (
    <Card className="mb-5" role="region" aria-labelledby={`installer-title-${system}`}>
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div>
          <h2 id={`installer-title-${system}`}>{kind.title()}</h2>
          <p className="text-muted-foreground text-sm">{kind.about()}</p>
        </div>
        {list.data && (
          <Button size="sm" onClick={() => setAdding(true)}>{ready ? t('Replace installer') : t('Upload installer')}</Button>
        )}
      </div>
      {list.loading && !list.data ? (
        <Loading label={t('Loading the installer')} />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : (
        <>
          {ready ? (
            <div className="mt-2 text-sm" data-testid={`ready-installer-${system}`}>
              <strong>{ready.fileName}</strong>
              <span className="text-muted-foreground">
                {' · '}{t('{size} bytes, uploaded by {name} {time}', {
                  size: ready.size, name: ready.createdByName, time: dateTime(ready.readyAt),
                })}
              </span>
              <div className="text-muted-foreground break-all">SHA-256: <code>{ready.sha256}</code></div>
              {ready.notes && <p className="mt-1 whitespace-pre-line">{ready.notes}</p>}
              <Button className="mt-2" size="sm" variant="outline" disabled={removing === ready.id}
                onClick={() => void remove(ready.id)}>{t('Delete')}</Button>
            </div>
          ) : (
            <p className="text-muted-foreground mt-2 text-sm">{kind.none()}</p>
          )}
          {unfinished.map((i) => (
            <div key={i.id} className="mt-2 flex flex-wrap items-center gap-2 text-sm">
              <Badge variant="neutral">{t('Uploading')}</Badge>
              <span>{t('{name}: {stored} of {all} parts stored.', { name: i.fileName, stored: i.partsStored, all: i.partsExpected })}</span>
              <Button size="sm" variant="outline" disabled={removing === i.id} onClick={() => void remove(i.id)}>
                {t('Delete')}
              </Button>
            </div>
          ))}
          {problem && <FormError>{problem}</FormError>}
        </>
      )}
      {adding && list.data && (
        <InstallerDialog system={system} partSize={list.data.partSize} onClose={() => setAdding(false)}
          onDone={() => { setAdding(false); list.reload(); }} />
      )}
    </Card>
  );
}

function InstallerDialog({ system, partSize, onClose, onDone }: {
  system: InstallerSystem; partSize: number; onClose: () => void; onDone: () => void;
}) {
  const kind = INSTALLER_KIND[system];
  const [file, setFile] = useState<File | null>(null);
  const [version, setVersion] = useState('');
  const [notes, setNotes] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  const [progress, setProgress] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const toast = useToast();

  function choose(f: File | null) {
    setFile(f);
    const found = f && kind.file.exec(f.name);
    if (found?.[1] && !version) setVersion(found[1]);
  }

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (!file || !file.name.toLowerCase().endsWith(kind.extension)) {
      setProblem(kind.choose());
      return;
    }
    if (!installerVersionOk(version)) {
      setProblem(t('Enter the package version, for example 0.2.0 (at most 255.255.65535).'));
      return;
    }
    setBusy(true);
    setProblem(null);
    try {
      const started = await agentInstallerApi.start(system, version, file.size, notes);
      for (let i = 0; i < started.partsExpected; i++) {
        setProgress(t('Sending part {done} of {all}', { done: i + 1, all: started.partsExpected }));
        await agentInstallerApi.part(started.id, i, await partBase64(file, i, partSize));
      }
      const ready = await agentInstallerApi.complete(started.id);
      toast('success', t('{name} is ready for the schools.', { name: ready.fileName }));
      onDone();
    } catch (failure) {
      setBusy(false);
      setProgress(null);
      setProblem(releaseProblem(failure));
    }
  }

  return (
    <Dialog title={system === 'linux' ? t('Upload Linux package') : t('Upload installer')} onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        <Field>
          <span>{kind.label()}</span>
          <Input type="file" accept={kind.extension} onChange={(e) => choose(e.target.files?.[0] ?? null)} />
        </Field>
        <Field>
          <span>{t('Version')}</span>
          <Input value={version} onChange={(e) => setVersion(e.target.value)} placeholder="0.2.0" />
        </Field>
        <Field>
          <span>{t('Notes (optional)')}</span>
          <Textarea value={notes} maxLength={500} onChange={(e) => setNotes(e.target.value)} />
        </Field>
        {progress && <p role="status" className="text-muted-foreground text-sm">{progress}</p>}
        {problem && <FormError>{problem}</FormError>}
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <Button variant="outline" onClick={onClose} disabled={busy}>{t('Cancel')}</Button>
          <Button type="submit" disabled={busy}>{busy ? t('Sending…') : t('Upload')}</Button>
        </div>
      </form>
    </Dialog>
  );
}
