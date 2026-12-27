import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { AppMode, SiteRuleMode, SiteRules } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { ErrorState, Loading } from '../components/States';
import { Dialog } from '../components/Dialog';
import { useToast } from '../components/Toasts';
import { MODE_LABEL } from './SiteRulesPage';
import { LEVEL_LABEL } from './RuleLevelsPage';
import { FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Card, CardHeader } from '../components/ui/card';
import { Checkbox } from '../components/ui/checkbox';
import { Breadcrumb, PageActions, PageHeader } from '../components/ui/page-header';
import { Textarea } from '../components/ui/textarea';
import { L, locale, t } from '../i18n';
import { siteCategoryApi } from '../api/siteCategories';

const lines = (text: string) => text.split('\n').map((l) => l.trim()).filter((l) => l !== '');

/** Turns a refused field such as `domains[3]` into a sentence that names the line. */
export function entryProblem(failure: unknown, domains: string[], pages: string[]): string | null {
  if (!(failure instanceof ApiError) || failure.code !== 'invalid_value' || !failure.field) return null;
  const m = /^(domains|pages)\[(\d+)\]$/.exec(failure.field);
  if (m) {
    const list = m[1] === 'domains' ? domains : pages;
    const value = list[Number(m[2]) - 1];
    if (value === undefined) return m[1] === 'domains'
      ? t('Too many domains: at most 1000 sites in one rule set.')
      : t('Too many pages: at most 1000 sites in one rule set.');
    return m[1] === 'domains'
      ? t('Line {line} of domains is not a domain: “{value}”. Write it like youtube.com.', { line: m[2] ?? '', value })
      : t('Line {line} of pages is not a page address: “{value}”. Write it like youtube.com/watch?v=… .', { line: m[2] ?? '', value });
  }
  if (failure.field === 'entries') return t('Add at least one domain or page before publishing.');
  if (failure.field === 'domains' || failure.field === 'pages') return t('At most 1000 sites in one rule set.');
  return null;
}

/** Program modes (map 9.2 to 9.4, D-257). */
export const APP_MODE_LABEL: Record<AppMode, string> = {
  off: L('No program rules'),
  block: L('Block the listed programs'),
  allow_only: L('Allow only the listed programs'),
};

/** Turns a refused program field such as `apps[2]` into a sentence that names the line (D-257). */
export function appProblem(failure: unknown, apps: string[]): string | null {
  if (!(failure instanceof ApiError) || failure.field === undefined || failure.field === null) return null;
  const m = /^apps\[(\d+)\]$/.exec(failure.field);
  if (m) {
    return t('Line {line} of programs is not a program name or folder: “{value}”. Write it like steam.exe or C:\\Games\\.',
      { line: m[1] ?? '', value: apps[Number(m[1]) - 1] ?? '' });
  }
  if (failure.field === 'apps') return t('List at least one program, and at most 200, for this program rule.');
  return null;
}

/** Map 8.6 (D-263): why categories were refused. */
export function categoryProblem(failure: unknown): string | null {
  if (!(failure instanceof ApiError) || failure.field !== 'categories') return null;
  return failure.code === 'invalid_value' && failure.status === 422
    ? t('Site categories work only in a “block” rule set, at most 40, from the list shown.')
    : null;
}

function verificationText(failure: unknown): string | null {
  return failure instanceof ApiError && failure.code === 'verification_required'
    ? t('Publishing needs a sign-in within the last 5 minutes. Sign in again and retry. Nothing was published.')
    : null;
}

/** One website rule set (classroom track C-2): draft, publishing, versions and rooms. */
export function SiteRuleDetailsPage() {
  const { id = '' } = useParams();
  const { can } = useAuth();
  const manage = can('policy.manage');
  const toast = useToast();
  const navigate = useNavigate();
  const set = useLoad((signal) => api.siteRuleSet(id, signal).catch((e: unknown) => {
    if (e instanceof ApiError && e.status === 404) return null;
    throw e;
  }), [id]);
  const [mode, setMode] = useState<SiteRuleMode>('block');
  const [domains, setDomains] = useState('');
  const [pages, setPages] = useState('');
  const [appMode, setAppMode] = useState<AppMode>('off');
  const [apps, setApps] = useState('');
  const [categories, setCategories] = useState<string[]>([]);
  const catalog = useLoad((signal) => siteCategoryApi.catalog(signal), []);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [rooms, setRooms] = useState(false);
  const [shown, setShown] = useState<string | null>(null);
  const s = set.data;

  // A newly loaded or saved draft fills the editor during render, before anything is drawn, so typing cannot
  // mix with a late update (React: adjusting state when a prop changes).
  if (s && shown !== `${s.id}:${s.draft.changedAt}`) {
    setShown(`${s.id}:${s.draft.changedAt}`);
    setMode(s.draft.mode);
    setDomains(s.draft.domains.join('\n'));
    setPages(s.draft.pages.join('\n'));
    setAppMode(s.draft.appMode ?? 'off');
    setApps((s.draft.apps ?? []).join('\n'));
    setCategories(s.draft.categories ?? []);
  }

  if (set.loading && !s) return <Loading label={t('Loading rule set')} />;
  if (set.error) return <ErrorState page message={describeError(set.error)} onRetry={set.reload} />;
  if (!s) return <ErrorState page title={t('Rule set not found')} message={t('This rule set does not exist.')} />;

  const archived = s.archivedAt !== null;
  const editable = manage && !archived;
  const dirty = mode !== s.draft.mode || lines(domains).join('\n') !== s.draft.domains.join('\n')
    || lines(pages).join('\n') !== s.draft.pages.join('\n')
    || appMode !== (s.draft.appMode ?? 'off') || lines(apps).join('\n') !== (s.draft.apps ?? []).join('\n')
    || [...categories].sort().join(' ') !== [...(s.draft.categories ?? [])].sort().join(' ');

  async function save(rules: SiteRules) {
    setBusy(true);
    setError(null);
    const d = lines(domains);
    const p = lines(pages);
    const a = lines(apps);
    try {
      // The answer holds the draft in the form the server saved (lower case, no scheme, repeats once).
      set.replace(await api.changeSiteRules(rules.id, { mode, domains: d, pages: p, appMode, apps: a, categories, revision: rules.revision }));
      toast('success', t('Draft saved.'));
    } catch (failure) {
      setError(failure instanceof ApiError && failure.code === 'old_revision'
        ? t('Someone else changed this rule set. Reload the page to see their change.')
        : entryProblem(failure, d, p) ?? appProblem(failure, a) ?? categoryProblem(failure) ?? describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  async function publish(rules: SiteRules) {
    setBusy(true);
    setError(null);
    try {
      const done = await api.publishSiteRules(rules.id, rules.revision);
      toast('success', t('Version {version} published.', { version: done.version }));
      set.reload();
    } catch (failure) {
      setError(verificationText(failure) ?? entryProblem(failure, rules.draft.domains, rules.draft.pages)
        ?? appProblem(failure, rules.draft.apps ?? []) ?? categoryProblem(failure) ?? describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  async function archive(rules: SiteRules) {
    setBusy(true);
    setError(null);
    try {
      await api.archiveSiteRules(rules.id);
      toast('success', t('Rule set {name} archived.', { name: rules.name }));
      navigate('/site-rules', { replace: true });
    } catch (failure) {
      setError(failure instanceof ApiError && failure.field === 'rooms'
        ? t('Rooms use this rule set. Take them off first.')
        : failure instanceof ApiError && failure.field === 'lessons'
          ? t('Lessons use this rule set. Change the timetables of their rooms first.')
          : describeError(failure));
      setBusy(false);
    }
  }

  return (
    <section aria-labelledby="site-rule-title">
      <Breadcrumb><Link to="/site-rules">{t('Website rules')}</Link> / {s.name}</Breadcrumb>
      <PageHeader>
        <div>
          <h1 id="site-rule-title">{s.name}</h1>
          <p className="text-muted-foreground">
            {archived ? t('Archived') + ' · ' : ''}
            {s.currentVersion ? t('Version {version} published', { version: s.currentVersion }) : t('Not published yet')}
            {!archived && s.currentVersion && !s.draft.published ? ' · ' + t('the draft has unpublished changes') : ''}
          </p>
        </div>
        {editable && (
          <PageActions>
            <Button disabled={busy || dirty || s.draft.published}
              onClick={() => publish(s)}>{t('Publish draft')}</Button>
            <Button variant="destructive" disabled={busy} onClick={() => archive(s)}>
              {t('Archive')}
            </Button>
          </PageActions>
        )}
      </PageHeader>
      {error && <FormError>{error}</FormError>}

      <Card as="section" className="mt-5" aria-labelledby="draft-title">
        <h2 id="draft-title">{t('Draft')}</h2>
        <fieldset disabled={!editable || busy}>
          <legend>{t('Mode')}</legend>
          {(['block', 'allow_only'] as const).map((m) => (
            <label key={m} className="inline-flex items-center gap-2 text-sm">
              <Checkbox type="radio" name="mode" value={m} checked={mode === m} onChange={() => setMode(m)} />
              {t(MODE_LABEL[m])}
            </label>
          ))}
        </fieldset>
        <p className="text-muted-foreground">
          {mode === 'block'
            ? t('Every site opens except the ones listed.')
            : t('Only the listed sites open; everything else is closed. The list cannot be published empty.')}
        </p>
        <label className="my-3 flex flex-col gap-1.5 text-sm font-medium">
          {t('Domains, one per line (a domain also covers its subdomains)')}
          <Textarea rows={8} value={domains} onChange={(e) => setDomains(e.target.value)} disabled={!editable || busy}
            placeholder="youtube.com" spellCheck={false} />
        </label>
        <label className="my-3 flex flex-col gap-1.5 text-sm font-medium">
          {t('Pages, one address per line')}
          <Textarea rows={4} value={pages} onChange={(e) => setPages(e.target.value)} disabled={!editable || busy}
            placeholder="youtube.com/watch?v=…" spellCheck={false} />
        </label>
        <fieldset disabled={!editable || busy} className="mt-4" data-testid="site-categories">
          <legend>{t('Site categories')}</legend>
          {catalog.data ? (
            <>
              <div className="grid gap-1 sm:grid-cols-2 lg:grid-cols-3">
                {catalog.data.items.map((c) => (
                  <label key={c.id} className="inline-flex items-center gap-2 text-sm">
                    <Checkbox checked={categories.includes(c.id)} disabled={mode !== 'block' && !categories.includes(c.id)}
                      onChange={(e) => setCategories(e.target.checked
                        ? [...categories, c.id] : categories.filter((x) => x !== c.id))} />
                    {t(c.name)}
                    {c.domains === null && <span className="text-muted-foreground">({t('list not loaded')})</span>}
                  </label>
                ))}
              </div>
              <p className="text-muted-foreground">
                {mode === 'block'
                  ? t('Computers block every site of the chosen categories at DNS level, so the DNS filter must be on. A category whose list is not loaded blocks nothing yet.')
                  : t('Categories work only in a “block” rule set.')}
              </p>
              <p className="text-muted-foreground text-xs" data-testid="category-attribution">{catalog.data.attribution}</p>
            </>
          ) : catalog.error ? (
            <p className="text-muted-foreground">{t('Site categories could not be loaded.')}</p>
          ) : null}
        </fieldset>
        <fieldset disabled={!editable || busy} className="mt-4" data-testid="app-rules">
          <legend>{t('Programs')}</legend>
          {(['off', 'block', 'allow_only'] as const).map((m) => (
            <label key={m} className="mr-4 inline-flex items-center gap-2 text-sm">
              <Checkbox type="radio" name="appMode" value={m} checked={appMode === m} onChange={() => setAppMode(m)} />
              {t(APP_MODE_LABEL[m])}
            </label>
          ))}
        </fieldset>
        <p className="text-muted-foreground">
          {appMode === 'off'
            ? t('Programs are not controlled by this rule set.')
            : appMode === 'block'
              ? t('The listed programs are closed at once when they start on a computer that follows this rule set.')
              : t('Only the listed programs and Windows itself can run in the student’s session; every other program is closed. Linux computers support only blocking.')}
        </p>
        {appMode !== 'off' && (
          <label className="my-3 flex flex-col gap-1.5 text-sm font-medium">
            {t('Programs, one per line: a file name (steam.exe) or a folder (C:\\Games\\)')}
            <Textarea rows={6} value={apps} onChange={(e) => setApps(e.target.value)} disabled={!editable || busy}
              placeholder="steam.exe" spellCheck={false} aria-label={t('Programs')} />
          </label>
        )}
        {editable && (
          <PageActions>
            <Button variant="outline" disabled={busy || !dirty} onClick={() => save(s)}>
              {busy ? t('Saving…') : t('Save draft')}
            </Button>
          </PageActions>
        )}
        <p className="text-muted-foreground">{t('Last changed by {name}, {time}.', { name: s.draft.changedBy, time: new Date(s.draft.changedAt).toLocaleString(locale()) })}</p>
      </Card>

      <Card as="section" className="mt-5" aria-labelledby="rooms-title">
        <CardHeader>
          <h2 id="rooms-title">{t('Rooms')}</h2>
          {editable && (
            <Button variant="outline" disabled={!s.currentVersion} onClick={() => setRooms(true)}
              title={s.currentVersion ? undefined : t('Publish a version first')}>{t('Choose rooms…')}</Button>
          )}
        </CardHeader>
        {s.rooms.length === 0 ? (
          <p className="text-muted-foreground">{t('No room uses this rule set.')}</p>
        ) : (
          <ul>{s.rooms.map((r) => <li key={r.id}><Link to={`/rooms/${r.id}`}>{r.name}</Link></li>)}</ul>
        )}
        <p className="text-muted-foreground">{t('The computers of these rooms follow the published version once the agent applies it.')}</p>
        {(s.levels?.length ?? 0) > 0 && (
          <div className="mt-3" data-testid="rule-set-levels">
            <p className="font-medium">{t('Also used on')}</p>
            <ul>
              {s.levels!.map((l, i) => (
                <li key={i}>
                  {t(LEVEL_LABEL[l.level])}{l.level === 'organization' ? '' : ` ${l.name}`}
                  {l.priority !== null ? ' ' + t('(priority {priority})', { priority: l.priority }) : ''}
                </li>
              ))}
            </ul>
            <Link to="/site-rule-levels">{t('Where website rules apply')}</Link>
          </div>
        )}
      </Card>

      <Card as="section" className="mt-5" aria-labelledby="versions-title">
        <h2 id="versions-title">{t('Versions')}</h2>
        {s.versions.length === 0 ? (
          <p className="text-muted-foreground">{t('Nothing published yet.')}</p>
        ) : (
          <ul>
            {s.versions.map((v) => (
              <li key={v.version}>
                {t('Version {version}: {mode}, {domains} domain(s), {pages} page(s) — {name}, {time}', {
                  version: v.version,
                  mode: t(MODE_LABEL[v.mode]),
                  domains: v.domains.length,
                  pages: v.pages.length,
                  name: v.publishedBy.name,
                  time: new Date(v.publishedAt).toLocaleString(locale()),
                })}
                {v.appMode && v.appMode !== 'off'
                  ? ' · ' + t('{mode}: {count} program(s)', { mode: t(APP_MODE_LABEL[v.appMode]), count: (v.apps ?? []).length })
                  : ''}
                {(v.categories?.length ?? 0) > 0
                  ? ' · ' + t('{count} site categories', { count: v.categories!.length })
                  : ''}
              </li>
            ))}
          </ul>
        )}
      </Card>

      {rooms && <RoomsDialog rules={s} onClose={() => setRooms(false)} onDone={set.reload} />}
    </section>
  );
}

function RoomsDialog({ rules, onClose, onDone }: { rules: SiteRules; onClose: () => void; onDone: () => void }) {
  const toast = useToast();
  const branches = useLoad((signal) => api.branches(signal), []);
  const all = useLoad((signal) => api.siteRules(signal), []);
  const [chosen, setChosen] = useState<Set<string>>(new Set(rules.rooms.map((r) => r.id)));
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const otherSet = (roomId: string) =>
    all.data?.items.find((x) => x.id !== rules.id && x.rooms.some((r) => r.id === roomId))?.name;

  function toggle(roomId: string, on: boolean) {
    const next = new Set(chosen);
    if (on) next.add(roomId);
    else next.delete(roomId);
    setChosen(next);
  }

  async function onSave() {
    setBusy(true);
    setError(null);
    try {
      const done = await api.assignSiteRules(rules.id, [...chosen]);
      toast('success', done.movedFromOtherSets.length > 0
        ? t('Rooms saved. Moved from another rule set: {rooms}.', { rooms: done.movedFromOtherSets.map((r) => r.name).join(', ') })
        : t('Rooms saved.'));
      onDone();
      onClose();
    } catch (failure) {
      setError(describeError(failure));
      setBusy(false);
    }
  }

  return (
    <Dialog title={t('Choose rooms')} onClose={onClose} busy={busy}>
      {branches.loading && !branches.data ? (
        <Loading label={t('Loading rooms')} />
      ) : branches.error ? (
        <ErrorState message={describeError(branches.error)} onRetry={branches.reload} />
      ) : (branches.data?.items.flatMap((b) => b.rooms).length ?? 0) === 0 ? (
        <p>{t('No rooms yet. Create rooms first.')}</p>
      ) : (
        branches.data?.items.filter((b) => b.rooms.length > 0).map((b) => (
          <fieldset key={b.id}>
            <legend>{b.name}</legend>
            {b.rooms.map((r) => {
              const other = otherSet(r.id);
              return (
                <label key={r.id} className="inline-flex items-center gap-2 text-sm">
                  <Checkbox type="checkbox" checked={chosen.has(r.id)} onChange={(e) => toggle(r.id, e.target.checked)} />
                  {r.name}{other && !chosen.has(r.id) ? ' ' + t('(uses {name})', { name: other }) : ''}
                  {other && chosen.has(r.id) ? ' ' + t('(moves from {name})', { name: other }) : ''}
                </label>
              );
            })}
          </fieldset>
        ))
      )}
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy} data-autofocus>{t('Cancel')}</Button>
        <Button onClick={onSave} disabled={busy}>
          {busy ? t('Saving…') : t('Save rooms')}
        </Button>
      </div>
    </Dialog>
  );
}
