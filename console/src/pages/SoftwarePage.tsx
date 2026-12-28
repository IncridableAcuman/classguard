import { useState, type FormEvent } from 'react';
import { useAuth } from '../auth/AuthContext';
import { ApiError, describeError } from '../api/client';
import { api } from '../api/endpoints';
import {
  fileTypeOf, softwareApi, uploadPackage, type DeployKind, type DeployLevel, type Deployment, type SilentKind,
  type SoftwarePackage,
} from '../api/software';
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
import { Checkbox } from '../components/ui/checkbox';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { NativeSelect } from '../components/ui/native-select';
import { PageActions, PageHeader } from '../components/ui/page-header';

/** Software deployment (map 9.7 to 9.12, D-258): packages, silent install and removal, status per computer. */

const SILENT_LABEL: Record<SilentKind, string> = {
  msi: L('Windows Installer (msiexec /qn)'), nsis: L('NSIS installer (/S)'),
  inno: L('Inno Setup installer (/VERYSILENT)'), quiet: L('Other installer (/quiet /norestart)'),
};
const LEVEL_LABEL: Record<DeployLevel, string> = {
  device: L('One computer'), room: L('A room'), branch: L('A branch'), organization: L('The whole organization'),
  earlier: L('Computers with an earlier version'),
};
const TASK_STATE: Record<string, string> = {
  waiting: L('Waiting'), delivered: L('Running'), succeeded: L('Done'), failed: L('Failed'), expired: L('Expired'),
};

/** The translated sentence of a refusal of the software routes. */
export function softwareProblem(failure: unknown): string {
  if (failure instanceof ApiError) {
    switch (failure.code) {
      case 'parts_missing': return t('Parts of the package are missing. Upload it again.');
      case 'not_msi': return t('The file is not a Windows Installer package.');
      case 'not_exe': return t('The file is not a Windows program.');
      case 'name_used': return t('A package with this name and version exists already.');
      case 'device_not_active': return t('No active computer is there to deploy to.');
      case 'validation_failed':
        if (failure.field === 'size') return t('The file is larger than the allowed size.');
        if (failure.field === 'programName') return t('Enter the program name as Windows lists it.');
        if (failure.field === 'packageId') return t('The package is not ready or was archived.');
        if (failure.field === 'fileName') return t('Choose an .msi or .exe file.');
        break;
    }
  }
  return describeError(failure);
}

/**
 * Map 9.8, D-286: installs a ready package on every computer that has an earlier version of the program from
 * ClassGuard; the answer is the sentence for the toast.
 */
export async function updateEarlier(packageId: string): Promise<string> {
  try {
    const answer = await softwareApi.deploy({ kind: 'install', packageId, level: 'earlier' });
    return t('Update sent to {count} computers with an earlier version.', { count: answer.tasks });
  } catch (failure) {
    if (failure instanceof ApiError && failure.code === 'device_not_active') return t('No computer has an earlier version to update.');
    throw failure;
  }
}

export const mib = (bytes: number) => `${(bytes / 1048576).toFixed(1)} MiB`;

export function SoftwarePage() {
  const { can } = useAuth();
  const manage = can('device.manage');
  const list = useLoad((signal) => softwareApi.packages(signal), []);
  const deployments = useLoad((signal) => softwareApi.deployments(undefined, signal), []);
  const [adding, setAdding] = useState(false);
  const [deploying, setDeploying] = useState<{ kind: DeployKind; pkg: SoftwarePackage | null } | null>(null);
  const [archiving, setArchiving] = useState<SoftwarePackage | null>(null);
  const toast = useToast();
  const data = list.data;
  // Plain files (D-269) have their own page.
  const items = data?.items.filter((p) => p.fileType !== 'file') ?? [];
  const ready = items.filter((p) => p.state === 'ready' && !p.archivedAt);
  const byId = new Map((data?.items ?? []).map((p) => [p.id, p]));

  async function archive(p: SoftwarePackage) {
    try {
      await softwareApi.archive(p.id);
      toast('success', t('Package {name} archived.', { name: p.name }));
      setArchiving(null);
      list.reload();
    } catch (failure) {
      toast('error', softwareProblem(failure));
    }
  }

  return (
    <section aria-labelledby="software-title">
      <PageHeader>
        <div>
          <h1 id="software-title">{t('Software')}</h1>
          <p className="text-muted-foreground">
            {t('Install programs silently on computers, rooms or branches, and remove them. The agent checks the signed checksum before it runs a file.')}
          </p>
        </div>
        <PageActions>
          <Button variant="outline" onClick={() => { list.reload(); deployments.reload(); }}>{t('Refresh')}</Button>
          {manage && (
            <Button variant="outline" onClick={() => setDeploying({ kind: 'uninstall', pkg: null })}>
              {t('Remove a program')}
            </Button>
          )}
          {manage && data && <Button onClick={() => setAdding(true)}>{t('Upload package')}</Button>}
        </PageActions>
      </PageHeader>
      {list.loading && !data ? (
        <Loading label={t('Loading packages')} />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : data ? (
        <>
          <Card className="mb-5" role="region" aria-labelledby="packages-title">
            <h2 id="packages-title">{t('Packages')}</h2>
            {items.length === 0 ? (
              <EmptyState title={t('No packages')}>{t('Upload an .msi or .exe installer to deploy it.')}</EmptyState>
            ) : (
              <ul className="divide-y">
                {items.map((p) => (
                  <li key={p.id} className="flex flex-wrap items-center justify-between gap-2 py-3"
                    aria-label={`${p.name} ${p.version}`}>
                    <div>
                      <div className="font-semibold">{p.name} {p.version}</div>
                      <div className="text-muted-foreground text-sm">
                        {p.fileName} · {mib(p.size)}{p.silent && <> · {t(SILENT_LABEL[p.silent])}</>}
                        {p.programName && <> · {t('Listed in Windows as “{name}”', { name: p.programName })}</>}
                      </div>
                      {p.sha256 && <div className="text-muted-foreground font-mono text-xs break-all">SHA-256 {p.sha256}</div>}
                    </div>
                    <div className="flex flex-wrap items-center gap-2">
                      {p.archivedAt ? <Badge variant="outline">{t('Archived')}</Badge>
                        : p.state === 'ready' ? <Badge variant="success">{t('Ready')}</Badge>
                          : <Badge variant="neutral">{t('Uploading')}</Badge>}
                      {manage && p.state === 'ready' && !p.archivedAt && (
                        <>
                          <Button size="sm" onClick={() => setDeploying({ kind: 'install', pkg: p })}>{t('Install')}</Button>
                          {p.programName && (
                            <Button size="sm" variant="outline" onClick={() => setDeploying({ kind: 'uninstall', pkg: p })}>
                              {t('Remove')}
                            </Button>
                          )}
                        </>
                      )}
                      {manage && !p.archivedAt && (
                        <Button size="sm" variant="outline" onClick={() => setArchiving(p)}>
                          {p.state === 'ready' ? t('Archive') : t('Delete')}
                        </Button>
                      )}
                    </div>
                  </li>
                ))}
              </ul>
            )}
          </Card>
          <DeploymentsCard deployments={(deployments.data?.items ?? []).filter((d) => d.kind !== 'file')} byId={byId}
            error={deployments.error} onRetry={deployments.reload} />
        </>
      ) : null}
      {adding && data && (
        <UploadDialog partSize={data.partSize} maxSize={data.maxSize} onClose={() => setAdding(false)}
          onDone={() => { setAdding(false); list.reload(); }} />
      )}
      {deploying && (
        <DeployDialog kind={deploying.kind} pkg={deploying.pkg} packages={ready} onClose={() => setDeploying(null)}
          onDone={() => { setDeploying(null); deployments.reload(); }} />
      )}
      {archiving && (
        <Dialog title={t('Archive package')} onClose={() => setArchiving(null)}>
          <p>{t('{name} {version} takes no new deployments after this. Running deployments go on.',
            { name: archiving.name, version: archiving.version ?? '' })}</p>
          <div className="mt-6 flex justify-end gap-2">
            <Button variant="outline" onClick={() => setArchiving(null)}>{t('Cancel')}</Button>
            <Button variant="destructive" onClick={() => archive(archiving)}>{t('Archive')}</Button>
          </div>
        </Dialog>
      )}
    </section>
  );
}

export function DeploymentsCard({ deployments, byId, error, onRetry }: {
  deployments: Deployment[]; byId: Map<string, SoftwarePackage>; error: unknown; onRetry: () => void;
}) {
  const [open, setOpen] = useState<string | null>(null);
  return (
    <Card role="region" aria-labelledby="deployments-title">
      <h2 id="deployments-title">{t('Deployments')}</h2>
      {error ? <ErrorState message={describeError(error)} onRetry={onRetry} />
        : deployments.length === 0 ? <p className="text-muted-foreground">{t('Nothing deployed yet.')}</p> : (
          <ul className="divide-y">
            {deployments.map((d) => {
              const pkg = d.packageId ? byId.get(d.packageId) : undefined;
              const subject = d.kind === 'install'
                ? t('Install {name}', { name: pkg ? `${pkg.name} ${pkg.version}` : '?' })
                : d.kind === 'file' ? t('Send {name}', { name: pkg?.name ?? '?' })
                  : t('Remove {name}', { name: d.programName ?? '?' });
              return (
                <li key={d.batchId} className="py-3" aria-label={subject}>
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div>
                      <div className="font-semibold">{subject}</div>
                      <div className="text-muted-foreground text-sm">{dateTime(d.createdAt)}{d.createdBy ? ` · ${d.createdBy}` : ''}</div>
                    </div>
                    <Button size="sm" variant="outline" onClick={() => setOpen(open === d.batchId ? null : d.batchId)}>
                      {open === d.batchId ? t('Hide computers') : t('Show computers')}
                    </Button>
                  </div>
                  <dl className="mt-1 flex flex-wrap gap-x-4 gap-y-1 text-sm">
                    {Object.entries(TASK_STATE).map(([state, label]) => (
                      <div key={state} className="flex gap-1"><dt>{t(label)}:</dt><dd className="font-semibold">{d.states[state] ?? 0}</dd></div>
                    ))}
                  </dl>
                  {open === d.batchId && <DeploymentDevices batch={d.batchId} />}
                </li>
              );
            })}
          </ul>
        )}
    </Card>
  );
}

function DeploymentDevices({ batch }: { batch: string }) {
  const devices = useLoad((signal) => softwareApi.deployment(batch, signal), [batch]);
  if (devices.loading && !devices.data) return <Loading label={t('Loading computers')} />;
  if (devices.error) return <ErrorState message={describeError(devices.error)} onRetry={devices.reload} />;
  return (
    <table className="mt-2 w-full text-sm">
      <thead><tr><th className="text-left">{t('Computer')}</th><th className="text-left">{t('State')}</th><th className="text-left">{t('Result')}</th></tr></thead>
      <tbody>
        {(devices.data?.items ?? []).map((d) => (
          <tr key={d.deviceId}>
            <td>{d.deviceName}</td>
            <td>{t(TASK_STATE[d.task.state] ?? d.task.state)}</td>
            <td className="text-muted-foreground">{d.task.message ?? ''}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}

function UploadDialog({ partSize, maxSize, onClose, onDone }: {
  partSize: number; maxSize: number; onClose: () => void; onDone: () => void;
}) {
  const [file, setFile] = useState<File | null>(null);
  const [name, setName] = useState('');
  const [version, setVersion] = useState('');
  const [silent, setSilent] = useState<SilentKind>('quiet');
  const [programName, setProgramName] = useState('');
  const [update, setUpdate] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);
  const [progress, setProgress] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const toast = useToast();
  const type = file ? fileTypeOf(file.name) : null;

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (!file || !type) { setProblem(t('Choose an .msi or .exe file.')); return; }
    if (file.size > maxSize) { setProblem(t('The file is larger than the allowed size.')); return; }
    if (!name.trim() || !version.trim()) { setProblem(t('Enter the name and version of the program.')); return; }
    setBusy(true);
    setProblem(null);
    try {
      const pkg = await softwareApi.start({
        name: name.trim(), version: version.trim(), fileName: file.name, silent: type === 'msi' ? 'msi' : silent,
        programName: programName.trim() || undefined, size: file.size,
      });
      setProgress(t('Sending part {done} of {all}', { done: 0, all: pkg.partsExpected }));
      await uploadPackage(pkg, file, partSize, (done) => setProgress(t('Sending part {done} of {all}', { done, all: pkg.partsExpected })));
      toast('success', t('Package {name} is ready to install.', { name: pkg.name }));
      if (update) {
        try {
          toast('success', await updateEarlier(pkg.id));
        } catch (failure) {
          toast('error', softwareProblem(failure));
        }
      }
      onDone();
    } catch (failure) {
      setBusy(false);
      setProgress(null);
      setProblem(softwareProblem(failure));
    }
  }

  return (
    <Dialog title={t('Upload package')} onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        <Field>
          <span>{t('Installer (.msi or .exe)')}</span>
          <Input type="file" accept=".msi,.exe" onChange={(e) => setFile(e.target.files?.[0] ?? null)} />
        </Field>
        <Field><span>{t('Name')}</span><Input value={name} maxLength={100} onChange={(e) => setName(e.target.value)} /></Field>
        <Field><span>{t('Version')}</span><Input value={version} maxLength={50} onChange={(e) => setVersion(e.target.value)} /></Field>
        {type === 'exe' && (
          <Field>
            <span>{t('Silent switches')}</span>
            <NativeSelect value={silent} onChange={(e) => setSilent(e.target.value as SilentKind)}>
              {(['nsis', 'inno', 'quiet'] as SilentKind[]).map((s) => <option key={s} value={s}>{t(SILENT_LABEL[s])}</option>)}
            </NativeSelect>
          </Field>
        )}
        <Field>
          <span>{t('Program name as Windows lists it (optional, for removal)')}</span>
          <Input value={programName} maxLength={200} onChange={(e) => setProgramName(e.target.value)} />
        </Field>
        <label className="mt-2 flex items-center gap-2 text-sm">
          <Checkbox checked={update} onChange={(e) => setUpdate(e.target.checked)} />
          {t('Update the computers that have an earlier version of this program')}
        </label>
        <p className="text-muted-foreground text-sm">{t('At most {size}.', { size: mib(maxSize) })}</p>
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

export function DeployDialog({ kind, pkg, packages, onClose, onDone }: {
  kind: DeployKind; pkg: SoftwarePackage | null; packages: SoftwarePackage[]; onClose: () => void; onDone: () => void;
}) {
  const [packageId, setPackageId] = useState(pkg?.id ?? '');
  const [programName, setProgramName] = useState('');
  const [level, setLevel] = useState<DeployLevel>('room');
  const [targetId, setTargetId] = useState('');
  const [search, setSearch] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const toast = useToast();
  const branches = useLoad((signal) => api.branches(signal), []);
  const devices = useLoad((signal) => (level === 'device'
    ? api.devices({ search: search || undefined }, signal) : Promise.resolve(null)), [level, search]);

  const byName = kind === 'uninstall' && !pkg;
  const levels = (Object.keys(LEVEL_LABEL) as DeployLevel[]).filter((l) => l !== 'earlier' || kind === 'install');
  const noTarget = level === 'organization' || level === 'earlier';
  const title = kind === 'install' ? t('Install {name}', { name: pkg ? `${pkg.name} ${pkg.version}` : '' })
    : kind === 'file' ? t('Send {name}', { name: pkg?.name ?? '' })
      : t('Remove {name}', { name: pkg?.programName ?? t('a program') });

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (byName && !programName.trim()) { setProblem(t('Enter the program name as Windows lists it.')); return; }
    if (!byName && !packageId) { setProblem(t('Choose a package.')); return; }
    if (!noTarget && !targetId) { setProblem(t('Choose where to deploy.')); return; }
    setBusy(true);
    setProblem(null);
    try {
      const answer = await softwareApi.deploy({
        kind, level, targetId: noTarget ? undefined : targetId,
        packageId: byName ? undefined : packageId, programName: byName ? programName.trim() : undefined,
      });
      toast('success', answer.skipped > 0
        ? t('Sent to {count} computers; {skipped} not active were skipped.', { count: answer.tasks, skipped: answer.skipped })
        : t('Sent to {count} computers.', { count: answer.tasks }));
      onDone();
    } catch (failure) {
      setBusy(false);
      setProblem(softwareProblem(failure));
    }
  }

  const rooms = (branches.data?.items ?? []).flatMap((b) => b.rooms.map((r) => ({ id: r.id, name: `${b.name} · ${r.name}` })));
  return (
    <Dialog title={title} onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        {byName ? (
          <Field>
            <span>{t('Program name as Windows lists it')}</span>
            <Input value={programName} maxLength={200} onChange={(e) => setProgramName(e.target.value)} />
          </Field>
        ) : !pkg && (
          <Field>
            <span>{t('Package')}</span>
            <NativeSelect value={packageId} onChange={(e) => setPackageId(e.target.value)}>
              <option value="">{t('Choose…')}</option>
              {packages.map((p) => <option key={p.id} value={p.id}>{p.name} {p.version}</option>)}
            </NativeSelect>
          </Field>
        )}
        <Field>
          <span>{t('Where')}</span>
          <NativeSelect value={level} onChange={(e) => { setLevel(e.target.value as DeployLevel); setTargetId(''); }}>
            {levels.map((l) => <option key={l} value={l}>{t(LEVEL_LABEL[l])}</option>)}
          </NativeSelect>
        </Field>
        {level === 'room' && (
          <Field>
            <span>{t('Room')}</span>
            <NativeSelect value={targetId} onChange={(e) => setTargetId(e.target.value)}>
              <option value="">{t('Choose…')}</option>
              {rooms.map((r) => <option key={r.id} value={r.id}>{r.name}</option>)}
            </NativeSelect>
          </Field>
        )}
        {level === 'branch' && (
          <Field>
            <span>{t('Branch')}</span>
            <NativeSelect value={targetId} onChange={(e) => setTargetId(e.target.value)}>
              <option value="">{t('Choose…')}</option>
              {(branches.data?.items ?? []).map((b) => <option key={b.id} value={b.id}>{b.name}</option>)}
            </NativeSelect>
          </Field>
        )}
        {level === 'device' && (
          <>
            <Field><span>{t('Search computers')}</span><Input value={search} onChange={(e) => setSearch(e.target.value)} /></Field>
            <Field>
              <span>{t('Computer')}</span>
              <NativeSelect value={targetId} onChange={(e) => setTargetId(e.target.value)}>
                <option value="">{t('Choose…')}</option>
                {(devices.data?.items ?? []).map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
              </NativeSelect>
            </Field>
          </>
        )}
        <p className="text-muted-foreground text-sm">
          {kind === 'install'
            ? `${level === 'earlier' ? `${t('Only computers where ClassGuard installed an earlier version that is still there get it; a newer version is never replaced.')} ` : ''}${t('Computers that are off get the task when they connect, within 7 days.')}`
            : kind === 'file'
              ? t('The file is saved in the ClassGuard folder (Public Documents on Windows, /srv/classguard/files on Linux) and replaces a file of the same name. Computers that are off get it within 7 days.')
              : t('Only programs with a silent removal are removed; others are reported as refused.')}
        </p>
        {problem && <FormError>{problem}</FormError>}
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <Button variant="outline" onClick={onClose} disabled={busy}>{t('Cancel')}</Button>
          <Button type="submit" disabled={busy}>
            {kind === 'install' ? t('Install') : kind === 'file' ? t('Send') : t('Remove')}
          </Button>
        </div>
      </form>
    </Dialog>
  );
}
