import { useState, type FormEvent } from 'react';
import { useAuth } from '../auth/AuthContext';
import { ApiError, describeError } from '../api/client';
import { softwareApi, uploadPackage, type SoftwarePackage } from '../api/software';
import { Dialog } from '../components/Dialog';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { useLoad } from '../components/useLoad';
import { dateTime } from '../format';
import { t } from '../i18n';
import { FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { PageActions, PageHeader } from '../components/ui/page-header';
import { DeployDialog, DeploymentsCard, mib, softwareProblem } from './SoftwarePage';

/**
 * Files to computers (map section 11, item 8, D-269): only from the server to the computer, into the fixed
 * ClassGuard folder, with the SHA-256 in a signed task. The agent writes the file and never runs it.
 */

/** The translated sentence of a refusal of a file upload. */
export function fileProblem(failure: unknown): string {
  if (failure instanceof ApiError) {
    if (failure.code === 'name_used') return t('A file with this name exists already. Archive it first.');
    if (failure.code === 'validation_failed' && failure.field === 'fileName') {
      return t('The file name may not contain a folder or the characters \\ / : * ? " < > |, and may not start or end with a dot.');
    }
  }
  return softwareProblem(failure);
}

export function FilesPage() {
  const { can } = useAuth();
  const manage = can('device.manage');
  const list = useLoad((signal) => softwareApi.packages(signal), []);
  const deployments = useLoad((signal) => softwareApi.deployments(undefined, signal), []);
  const [adding, setAdding] = useState(false);
  const [sending, setSending] = useState<SoftwarePackage | null>(null);
  const [archiving, setArchiving] = useState<SoftwarePackage | null>(null);
  const toast = useToast();
  const data = list.data;
  const files = data?.items.filter((p) => p.fileType === 'file') ?? [];
  const byId = new Map(files.map((p) => [p.id, p]));

  async function archive(p: SoftwarePackage) {
    try {
      await softwareApi.archive(p.id);
      toast('success', t('File {name} archived.', { name: p.name }));
      setArchiving(null);
      list.reload();
    } catch (failure) {
      toast('error', fileProblem(failure));
    }
  }

  return (
    <section aria-labelledby="files-title">
      <PageHeader>
        <div>
          <h1 id="files-title">{t('Files')}</h1>
          <p className="text-muted-foreground">
            {t('Send files such as lesson materials to computers, rooms or branches. They are saved in the ClassGuard folder; the agent checks the signed checksum and never runs a file.')}
          </p>
        </div>
        <PageActions>
          <Button variant="outline" onClick={() => { list.reload(); deployments.reload(); }}>{t('Refresh')}</Button>
          {manage && data && <Button onClick={() => setAdding(true)}>{t('Upload file')}</Button>}
        </PageActions>
      </PageHeader>
      {list.loading && !data ? (
        <Loading label={t('Loading files')} />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : data ? (
        <>
          <Card className="mb-5" role="region" aria-labelledby="file-list-title">
            <h2 id="file-list-title">{t('Uploaded files')}</h2>
            {files.length === 0 ? (
              <EmptyState title={t('No files')}>{t('Upload a file to send it to computers.')}</EmptyState>
            ) : (
              <ul className="divide-y">
                {files.map((p) => (
                  <li key={p.id} className="flex flex-wrap items-center justify-between gap-2 py-3" aria-label={p.name}>
                    <div>
                      <div className="font-semibold">{p.name}</div>
                      <div className="text-muted-foreground text-sm">
                        {mib(p.size)} · {dateTime(p.createdAt)}{p.createdByName ? ` · ${p.createdByName}` : ''}
                      </div>
                      {p.sha256 && <div className="text-muted-foreground font-mono text-xs break-all">SHA-256 {p.sha256}</div>}
                    </div>
                    <div className="flex flex-wrap items-center gap-2">
                      {p.archivedAt ? <Badge variant="outline">{t('Archived')}</Badge>
                        : p.state === 'ready' ? <Badge variant="success">{t('Ready')}</Badge>
                          : <Badge variant="neutral">{t('Uploading')}</Badge>}
                      {manage && p.state === 'ready' && !p.archivedAt && (
                        <Button size="sm" onClick={() => setSending(p)}>{t('Send')}</Button>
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
          <DeploymentsCard deployments={(deployments.data?.items ?? []).filter((d) => d.kind === 'file')} byId={byId}
            error={deployments.error} onRetry={deployments.reload} />
        </>
      ) : null}
      {adding && data && (
        <UploadFileDialog partSize={data.partSize} maxSize={data.maxSize} onClose={() => setAdding(false)}
          onDone={() => { setAdding(false); list.reload(); }} />
      )}
      {sending && (
        <DeployDialog kind="file" pkg={sending} packages={[]} onClose={() => setSending(null)}
          onDone={() => { setSending(null); deployments.reload(); }} />
      )}
      {archiving && (
        <Dialog title={t('Archive file')} onClose={() => setArchiving(null)}>
          <p>{t('{name} can no longer be sent after this. Files already on computers stay there.', { name: archiving.name })}</p>
          <div className="mt-6 flex justify-end gap-2">
            <Button variant="outline" onClick={() => setArchiving(null)}>{t('Cancel')}</Button>
            <Button variant="destructive" onClick={() => archive(archiving)}>{t('Archive')}</Button>
          </div>
        </Dialog>
      )}
    </section>
  );
}

function UploadFileDialog({ partSize, maxSize, onClose, onDone }: {
  partSize: number; maxSize: number; onClose: () => void; onDone: () => void;
}) {
  const [file, setFile] = useState<File | null>(null);
  const [problem, setProblem] = useState<string | null>(null);
  const [progress, setProgress] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const toast = useToast();

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (!file || file.size === 0) { setProblem(t('Choose a file.')); return; }
    if (file.size > maxSize) { setProblem(t('The file is larger than the allowed size.')); return; }
    setBusy(true);
    setProblem(null);
    try {
      const pkg = await softwareApi.startFile(file.name, file.size);
      setProgress(t('Sending part {done} of {all}', { done: 0, all: pkg.partsExpected }));
      await uploadPackage(pkg, file, partSize, (done) => setProgress(t('Sending part {done} of {all}', { done, all: pkg.partsExpected })));
      toast('success', t('File {name} is ready to send.', { name: pkg.name }));
      onDone();
    } catch (failure) {
      setBusy(false);
      setProgress(null);
      setProblem(fileProblem(failure));
    }
  }

  return (
    <Dialog title={t('Upload file')} onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        <Field>
          <span>{t('File')}</span>
          <Input type="file" onChange={(e) => setFile(e.target.files?.[0] ?? null)} />
        </Field>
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
