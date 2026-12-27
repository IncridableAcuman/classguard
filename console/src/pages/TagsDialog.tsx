import { useState, type FormEvent, type KeyboardEvent } from 'react';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { DeviceDetails } from '../api/types';
import { Dialog } from '../components/Dialog';
import { useToast } from '../components/Toasts';
import { FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Input } from '../components/ui/input';
import { t } from '../i18n';

/** D-248: at most 10 tags per computer, each 1 to 30 characters. */
export const MAX_TAGS = 10;
export const MAX_TAG_LENGTH = 30;
const TAG = /^[\p{L}\p{N}][\p{L}\p{N} ._-]{0,29}$/u;

/** The tag as the server stores it: trimmed, inner runs of spaces made one. */
export function cleanTag(value: string): string {
  return value.trim().replace(/ {2,}/g, ' ');
}

/** Why a new tag cannot be added to the list, or null. */
export function tagProblem(tag: string, tags: string[]): string | null {
  if (!tag) return t('Type a tag first.');
  if (!TAG.test(tag)) return t('A tag has 1 to 30 letters, digits, spaces, "-", "_" or ".", and starts with a letter or digit.');
  if (tags.some((x) => x.toLowerCase() === tag.toLowerCase())) return t('This computer already has this tag.');
  if (tags.length >= MAX_TAGS) return t('A computer has at most 10 tags.');
  return null;
}

/**
 * Tags of a computer (map 5.16, D-248, PATCH /api/v1/devices/{id} with tags): free labels for finding computers,
 * changed by a holder of device.manage. They give no access and no rules. The revision protects against a change made
 * by someone else in the meantime (409).
 */
export function TagsDialog({
  device,
  suggestions,
  onClose,
  onDone,
  onStale,
}: {
  device: DeviceDetails;
  suggestions: string[];
  onClose: () => void;
  onDone: () => void;
  onStale: () => void;
}) {
  const toast = useToast();
  const [tags, setTags] = useState<string[]>(device.tags ?? []);
  const [draft, setDraft] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const before = device.tags ?? [];
  const unchanged = tags.length === before.length && tags.every((x, i) => x === before[i]);
  const offered = suggestions.filter((s) => !tags.some((x) => x.toLowerCase() === s.toLowerCase()));

  function add(value: string) {
    const tag = cleanTag(value);
    const why = tagProblem(tag, tags);
    setProblem(why);
    if (why) return;
    setTags([...tags, tag]);
    setDraft('');
  }

  function onKey(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === 'Enter') {
      event.preventDefault();
      add(draft);
    }
  }

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    setBusy(true);
    try {
      await api.changeDeviceTags(device.id, tags, device.revision);
      toast('success', t('Tags of {name} saved.', { name: device.name }));
      onDone();
      onClose();
    } catch (failure) {
      setError(describeError(failure));
      if (failure instanceof ApiError && failure.code === 'old_revision') onStale();
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog title={t('Tags')} onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        <p className="text-muted-foreground text-sm">
          {t('Tags help you find computers, for example "Projector" or "Teacher". They give no access and no rules.')}
        </p>
        {tags.length === 0 ? (
          <p className="text-sm">{t('No tags.')}</p>
        ) : (
          <ul className="m-0 mb-3 flex list-none flex-wrap gap-1.5 p-0" aria-label={t('Tags of {name}', { name: device.name })}>
            {tags.map((tag) => (
              <li key={tag} className="inline-flex items-center gap-1">
                <Badge>{tag}</Badge>
                <Button type="button" variant="ghost" size="sm" aria-label={t('Remove tag {tag}', { tag })}
                  onClick={() => setTags(tags.filter((x) => x !== tag))}>
                  ×
                </Button>
              </li>
            ))}
          </ul>
        )}
        <div className="mb-2 flex gap-1.5">
          <label className="sr-only" htmlFor="new-tag">{t('New tag')}</label>
          <Input id="new-tag" value={draft} maxLength={MAX_TAG_LENGTH} placeholder={t('New tag')}
            list="known-tags" onChange={(e) => setDraft(e.target.value)} onKeyDown={onKey}
            aria-invalid={problem ? true : undefined} aria-describedby={problem ? 'new-tag-problem' : undefined} />
          <datalist id="known-tags">
            {offered.map((s) => <option key={s} value={s} />)}
          </datalist>
          <Button type="button" variant="outline" onClick={() => add(draft)} disabled={tags.length >= MAX_TAGS}>
            {t('Add tag')}
          </Button>
        </div>
        {problem && <p id="new-tag-problem" className="text-destructive text-sm" role="alert">{problem}</p>}
        <p className="text-muted-foreground text-xs">{t('{count} of 10 tags', { count: tags.length })}</p>
        {error && <FormError>{error}</FormError>}
        <div className="mt-4 flex justify-end gap-2">
          <Button type="button" variant="outline" onClick={onClose} disabled={busy}>{t('Cancel')}</Button>
          <Button type="submit" disabled={busy || unchanged}>{busy ? t('Saving…') : t('Save tags')}</Button>
        </div>
      </form>
    </Dialog>
  );
}
