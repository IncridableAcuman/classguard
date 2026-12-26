import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { SiteRuleMode, SiteRules } from '../api/types';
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

const lines = (text: string) => text.split('\n').map((l) => l.trim()).filter((l) => l !== '');

/** Turns a refused field such as `domains[3]` into a sentence that names the line. */
export function entryProblem(failure: unknown, domains: string[], pages: string[]): string | null {
  if (!(failure instanceof ApiError) || failure.code !== 'invalid_value' || !failure.field) return null;
  const m = /^(domains|pages)\[(\d+)\]$/.exec(failure.field);
  if (m) {
    const list = m[1] === 'domains' ? domains : pages;
    const value = list[Number(m[2]) - 1];
    if (value === undefined) return `Too many ${m[1]}: at most 1000 sites in one rule set.`;
    return m[1] === 'domains'
      ? `Line ${m[2]} of domains is not a domain: “${value}”. Write it like youtube.com.`
      : `Line ${m[2]} of pages is not a page address: “${value}”. Write it like youtube.com/watch?v=… .`;
  }
  if (failure.field === 'entries') return 'Add at least one domain or page before publishing.';
  if (failure.field === 'domains' || failure.field === 'pages') return 'At most 1000 sites in one rule set.';
  return null;
}

function verificationText(failure: unknown): string | null {
  return failure instanceof ApiError && failure.code === 'verification_required'
    ? 'Publishing needs a sign-in within the last 5 minutes. Sign in again and retry. Nothing was published.'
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
  }

  if (set.loading && !s) return <Loading label="Loading rule set" />;
  if (set.error) return <ErrorState message={describeError(set.error)} onRetry={set.reload} />;
  if (!s) return <ErrorState title="Rule set not found" message="This rule set does not exist." />;

  const archived = s.archivedAt !== null;
  const editable = manage && !archived;
  const dirty = mode !== s.draft.mode || lines(domains).join('\n') !== s.draft.domains.join('\n')
    || lines(pages).join('\n') !== s.draft.pages.join('\n');

  async function save(rules: SiteRules) {
    setBusy(true);
    setError(null);
    const d = lines(domains);
    const p = lines(pages);
    try {
      // The answer holds the draft in the form the server saved (lower case, no scheme, repeats once).
      set.replace(await api.changeSiteRules(rules.id, { mode, domains: d, pages: p, revision: rules.revision }));
      toast('success', 'Draft saved.');
    } catch (failure) {
      setError(failure instanceof ApiError && failure.code === 'old_revision'
        ? 'Someone else changed this rule set. Reload the page to see their change.'
        : entryProblem(failure, d, p) ?? describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  async function publish(rules: SiteRules) {
    setBusy(true);
    setError(null);
    try {
      const done = await api.publishSiteRules(rules.id, rules.revision);
      toast('success', `Version ${done.version} published.`);
      set.reload();
    } catch (failure) {
      setError(verificationText(failure) ?? entryProblem(failure, rules.draft.domains, rules.draft.pages)
        ?? describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  async function archive(rules: SiteRules) {
    setBusy(true);
    setError(null);
    try {
      await api.archiveSiteRules(rules.id);
      toast('success', `Rule set ${rules.name} archived.`);
      navigate('/site-rules', { replace: true });
    } catch (failure) {
      setError(failure instanceof ApiError && failure.field === 'rooms'
        ? 'Rooms use this rule set. Take them off first.'
        : failure instanceof ApiError && failure.field === 'lessons'
          ? 'Lessons use this rule set. Change the timetables of their rooms first.'
          : describeError(failure));
      setBusy(false);
    }
  }

  return (
    <section aria-labelledby="site-rule-title">
      <Breadcrumb><Link to="/site-rules">Website rules</Link> / {s.name}</Breadcrumb>
      <PageHeader>
        <div>
          <h1 id="site-rule-title">{s.name}</h1>
          <p className="text-muted-foreground">
            {archived ? 'Archived · ' : ''}
            {s.currentVersion ? `Version ${s.currentVersion} published` : 'Not published yet'}
            {!archived && s.currentVersion && !s.draft.published ? ' · the draft has unpublished changes' : ''}
          </p>
        </div>
        {editable && (
          <PageActions>
            <Button disabled={busy || dirty || s.draft.published}
              onClick={() => publish(s)}>Publish draft</Button>
            <Button variant="destructive" disabled={busy} onClick={() => archive(s)}>
              Archive
            </Button>
          </PageActions>
        )}
      </PageHeader>
      {error && <FormError>{error}</FormError>}

      <Card as="section" className="mt-5" aria-labelledby="draft-title">
        <h2 id="draft-title">Draft</h2>
        <fieldset disabled={!editable || busy}>
          <legend>Mode</legend>
          {(['block', 'allow_only'] as const).map((m) => (
            <label key={m} className="inline-flex items-center gap-2 text-sm">
              <Checkbox type="radio" name="mode" value={m} checked={mode === m} onChange={() => setMode(m)} />
              {MODE_LABEL[m]}
            </label>
          ))}
        </fieldset>
        <p className="text-muted-foreground">
          {mode === 'block'
            ? 'Every site opens except the ones listed.'
            : 'Only the listed sites open; everything else is closed. The list cannot be published empty.'}
        </p>
        <label className="my-3 flex flex-col gap-1.5 text-sm font-medium">
          Domains, one per line (a domain also covers its subdomains)
          <Textarea rows={8} value={domains} onChange={(e) => setDomains(e.target.value)} disabled={!editable || busy}
            placeholder="youtube.com" spellCheck={false} />
        </label>
        <label className="my-3 flex flex-col gap-1.5 text-sm font-medium">
          Pages, one address per line
          <Textarea rows={4} value={pages} onChange={(e) => setPages(e.target.value)} disabled={!editable || busy}
            placeholder="youtube.com/watch?v=…" spellCheck={false} />
        </label>
        {editable && (
          <PageActions>
            <Button variant="outline" disabled={busy || !dirty} onClick={() => save(s)}>
              {busy ? 'Saving…' : 'Save draft'}
            </Button>
          </PageActions>
        )}
        <p className="text-muted-foreground">Last changed by {s.draft.changedBy}, {new Date(s.draft.changedAt).toLocaleString()}.</p>
      </Card>

      <Card as="section" className="mt-5" aria-labelledby="rooms-title">
        <CardHeader>
          <h2 id="rooms-title">Rooms</h2>
          {editable && (
            <Button variant="outline" disabled={!s.currentVersion} onClick={() => setRooms(true)}
              title={s.currentVersion ? undefined : 'Publish a version first'}>Choose rooms…</Button>
          )}
        </CardHeader>
        {s.rooms.length === 0 ? (
          <p className="text-muted-foreground">No room uses this rule set.</p>
        ) : (
          <ul>{s.rooms.map((r) => <li key={r.id}><Link to={`/rooms/${r.id}`}>{r.name}</Link></li>)}</ul>
        )}
        <p className="text-muted-foreground">The computers of these rooms follow the published version once the agent applies it.</p>
        {(s.levels?.length ?? 0) > 0 && (
          <div className="mt-3" data-testid="rule-set-levels">
            <p className="font-medium">Also used on</p>
            <ul>
              {s.levels!.map((l, i) => (
                <li key={i}>
                  {LEVEL_LABEL[l.level]}{l.level === 'organization' ? '' : ` ${l.name}`}
                  {l.priority !== null ? ` (priority ${l.priority})` : ''}
                </li>
              ))}
            </ul>
            <Link to="/site-rule-levels">Where website rules apply</Link>
          </div>
        )}
      </Card>

      <Card as="section" className="mt-5" aria-labelledby="versions-title">
        <h2 id="versions-title">Versions</h2>
        {s.versions.length === 0 ? (
          <p className="text-muted-foreground">Nothing published yet.</p>
        ) : (
          <ul>
            {s.versions.map((v) => (
              <li key={v.version}>
                Version {v.version}: {MODE_LABEL[v.mode]}, {v.domains.length} domain(s), {v.pages.length} page(s) —
                {' '}{v.publishedBy.name}, {new Date(v.publishedAt).toLocaleString()}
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
        ? `Rooms saved. Moved from another rule set: ${done.movedFromOtherSets.map((r) => r.name).join(', ')}.`
        : 'Rooms saved.');
      onDone();
      onClose();
    } catch (failure) {
      setError(describeError(failure));
      setBusy(false);
    }
  }

  return (
    <Dialog title="Choose rooms" onClose={onClose} busy={busy}>
      {branches.loading && !branches.data ? (
        <Loading label="Loading rooms" />
      ) : branches.error ? (
        <ErrorState message={describeError(branches.error)} onRetry={branches.reload} />
      ) : (branches.data?.items.flatMap((b) => b.rooms).length ?? 0) === 0 ? (
        <p>No rooms yet. Create rooms first.</p>
      ) : (
        branches.data?.items.filter((b) => b.rooms.length > 0).map((b) => (
          <fieldset key={b.id}>
            <legend>{b.name}</legend>
            {b.rooms.map((r) => {
              const other = otherSet(r.id);
              return (
                <label key={r.id} className="inline-flex items-center gap-2 text-sm">
                  <Checkbox type="checkbox" checked={chosen.has(r.id)} onChange={(e) => toggle(r.id, e.target.checked)} />
                  {r.name}{other && !chosen.has(r.id) ? ` (uses ${other})` : ''}
                  {other && chosen.has(r.id) ? ` (moves from ${other})` : ''}
                </label>
              );
            })}
          </fieldset>
        ))
      )}
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy} data-autofocus>Cancel</Button>
        <Button onClick={onSave} disabled={busy}>
          {busy ? 'Saving…' : 'Save rooms'}
        </Button>
      </div>
    </Dialog>
  );
}
