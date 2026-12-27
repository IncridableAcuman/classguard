import { useState, type FormEvent } from 'react';
import { ApiError, describeError } from '../api/client';
import { partBase64 } from '../api/agentReleases';
import { siteCategoryApi, type SiteCategoryEntry } from '../api/siteCategories';
import { Dialog } from '../components/Dialog';
import { ErrorState, Loading } from '../components/States';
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
import { PageHeader } from '../components/ui/page-header';

/** Why an upload or removal was refused, in words. */
export function categoryUploadProblem(failure: unknown): string {
  if (failure instanceof ApiError) {
    if (failure.code === 'parts_missing') return t('Not every part arrived. Upload the file again.');
    if (failure.field === 'file') return t('No domain could be read from this file. Choose the category’s “domains” file or its .tar.gz archive.');
    if (failure.field === 'size') return t('The file is too large: at most 256 MB and 10 million domains.');
    if (failure.status === 404) return t('This upload no longer exists. Reload the page.');
  }
  return describeError(failure);
}

/**
 * Map 8.6 (D-263): the Platform Operator loads the open UT1 lists behind site categories. Schools only choose
 * categories; their computers download the lists and block them in their DNS filter.
 */
export function SiteCategoryListsPage() {
  const lists = useLoad((signal) => siteCategoryApi.lists(signal), []);
  const [uploading, setUploading] = useState<SiteCategoryEntry | null>(null);
  const [busy, setBusy] = useState<string | null>(null);
  const [problem, setProblem] = useState<string | null>(null);
  const toast = useToast();

  async function remove(c: SiteCategoryEntry) {
    setBusy(c.id);
    setProblem(null);
    try {
      await siteCategoryApi.remove(c.id);
      toast('success', t('The list of {name} was removed.', { name: t(c.name) }));
      lists.reload();
    } catch (failure) {
      setProblem(categoryUploadProblem(failure));
    } finally {
      setBusy(null);
    }
  }

  return (
    <section aria-labelledby="category-lists-title">
      <PageHeader>
        <div>
          <h1 id="category-lists-title">{t('Site categories')}</h1>
          <p className="text-muted-foreground">
            {t('Upload each category’s “domains” file from the UT1 blacklists (dsi.ut-capitole.fr/blacklists), or the category’s .tar.gz archive as published there. Only a short fingerprint of each domain is kept; computers download the list and block it in their DNS filter.')}
          </p>
        </div>
      </PageHeader>
      {problem && <FormError>{problem}</FormError>}
      {lists.loading && !lists.data ? (
        <Loading label={t('Loading site categories')} />
      ) : lists.error ? (
        <ErrorState message={describeError(lists.error)} onRetry={lists.reload} />
      ) : lists.data && (
        <>
          <Card>
            <table className="w-full text-sm">
              <thead>
                <tr className="text-left">
                  <th>{t('Category')}</th>
                  <th>{t('UT1 folder')}</th>
                  <th>{t('List')}</th>
                  <th><span className="sr-only">{t('Actions')}</span></th>
                </tr>
              </thead>
              <tbody>
                {lists.data.items.map((c) => (
                  <tr key={c.id} data-testid={`category-${c.id}`} className="border-t">
                    <td className="py-2">{t(c.name)}</td>
                    <td><code>{c.source}</code></td>
                    <td>
                      {c.list ? (
                        <span>
                          {t('{count} domains, loaded by {name} {time}', {
                            count: c.list.domains.toLocaleString(), name: c.list.importedByName, time: dateTime(c.list.importedAt),
                          })}
                        </span>
                      ) : (
                        <span className="text-muted-foreground">{t('Not loaded')}</span>
                      )}
                      {c.upload && (
                        <div>
                          <Badge variant="neutral">{t('Uploading')}</Badge>{' '}
                          {t('{stored} of {all} parts stored.', { stored: c.upload.partsStored, all: c.upload.partsExpected })}
                        </div>
                      )}
                    </td>
                    <td className="text-right whitespace-nowrap">
                      <Button size="sm" variant="outline" onClick={() => setUploading(c)}>
                        {c.list ? t('Replace') : t('Upload')}
                      </Button>{' '}
                      {(c.list || c.upload) && (
                        <Button size="sm" variant="outline" disabled={busy === c.id} onClick={() => void remove(c)}>
                          {t('Remove')}
                        </Button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Card>
          <p className="text-muted-foreground mt-3 text-xs" data-testid="category-attribution">{lists.data.attribution}</p>
          {uploading && (
            <UploadDialog category={uploading} partSize={lists.data.partSize} maxSize={lists.data.maxSize}
              onClose={() => setUploading(null)} onDone={() => { setUploading(null); lists.reload(); }} />
          )}
        </>
      )}
    </section>
  );
}

function UploadDialog({ category, partSize, maxSize, onClose, onDone }: {
  category: SiteCategoryEntry; partSize: number; maxSize: number; onClose: () => void; onDone: () => void;
}) {
  const [file, setFile] = useState<File | null>(null);
  const [problem, setProblem] = useState<string | null>(null);
  const [progress, setProgress] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const toast = useToast();

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (!file || file.size === 0) {
      setProblem(t('Choose the file of the category.'));
      return;
    }
    if (file.size > maxSize) {
      setProblem(t('The file is too large: at most 256 MB and 10 million domains.'));
      return;
    }
    setBusy(true);
    setProblem(null);
    try {
      const started = await siteCategoryApi.start(category.id, file.size);
      for (let i = 0; i < started.partsExpected; i++) {
        setProgress(t('Sending part {done} of {all}', { done: i + 1, all: started.partsExpected }));
        await siteCategoryApi.part(started.id, i, await partBase64(file, i, partSize));
      }
      setProgress(t('Reading the domains…'));
      const list = await siteCategoryApi.complete(started.id);
      toast('success', t('{name}: {count} domains loaded.', { name: t(category.name), count: list.domains.toLocaleString() }));
      onDone();
    } catch (failure) {
      setBusy(false);
      setProgress(null);
      setProblem(categoryUploadProblem(failure));
    }
  }

  return (
    <Dialog title={t('Upload the list of {name}', { name: t(category.name) })} onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        <p className="text-muted-foreground text-sm">
          {t('The UT1 folder of this category is {folder}.', { folder: category.source })}
        </p>
        <Field>
          <span>{t('File (domains, domains.gz or {folder}.tar.gz)', { folder: category.source })}</span>
          <Input type="file" onChange={(e) => setFile(e.target.files?.[0] ?? null)} />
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
