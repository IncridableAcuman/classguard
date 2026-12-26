import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { SiteRuleMode } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { groupNameProblem } from '../groupName';
import { FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { Input } from '../components/ui/input';
import { NativeSelect } from '../components/ui/native-select';
import { PageHeader } from '../components/ui/page-header';

export const MODE_LABEL: Record<SiteRuleMode, string> = {
  block: 'Block listed sites',
  allow_only: 'Allow only listed sites',
};

/**
 * Website rule sets (classroom track C-2, GET /api/v1/site-rules). A set is edited as a draft, published as a
 * version that never changes, and given to rooms; each room follows at most one set.
 */
export function SiteRulesPage() {
  const { can } = useAuth();
  const manage = can('policy.manage');
  const list = useLoad((signal) => api.siteRules(signal), []);

  return (
    <section aria-labelledby="site-rules-title">
      <PageHeader>
        <div>
          <h1 id="site-rules-title">Website rules</h1>
          <p className="text-muted-foreground">Block distracting sites in a classroom, or allow only the sites of the lesson.</p>
        </div>
      </PageHeader>
      <TimeZoneCard manage={manage} />
      {manage && <CreateForm />}
      {list.loading && !list.data ? (
        <Loading label="Loading website rules" />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : (list.data?.items.length ?? 0) === 0 ? (
        <EmptyState title="No website rules yet">
          {manage ? 'Create a rule set, add sites, publish it and choose its rooms.' : null}
        </EmptyState>
      ) : (
        <Table wrapClassName="mt-5">
          <TableHeader>
            <TableRow>
              <TableHead scope="col">Name</TableHead>
              <TableHead scope="col">Mode</TableHead>
              <TableHead scope="col">Sites</TableHead>
              <TableHead scope="col">Published</TableHead>
              <TableHead scope="col">Rooms</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {list.data?.items.map((s) => (
              <TableRow key={s.id}>
                <TableCell><Link to={`/site-rules/${s.id}`}>{s.name}</Link></TableCell>
                <TableCell>{MODE_LABEL[s.mode]}</TableCell>
                <TableCell>{s.entries}</TableCell>
                <TableCell>{s.currentVersion ? `Version ${s.currentVersion}` : 'Not published'}</TableCell>
                <TableCell>{s.rooms.length === 0 ? '—' : s.rooms.map((r) => r.name).join(', ')}</TableCell>
              </TableRow>
            ))}
          </TableBody>
      </Table>
      )}
    </section>
  );
}

/** All IANA time zones the browser knows, else the ones of Uzbekistan. */
function zones(): string[] {
  const intl = Intl as unknown as { supportedValuesOf?: (key: string) => string[] };
  return intl.supportedValuesOf ? intl.supportedValuesOf('timeZone') : ['Asia/Tashkent', 'Asia/Samarkand', 'UTC'];
}

/** The organization's time zone of every lesson timetable (classroom track C-3). */
function TimeZoneCard({ manage }: { manage: boolean }) {
  const toast = useToast();
  const settings = useLoad((signal) => api.timetableSettings(signal), []);
  const [zone, setZone] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const s = settings.data;
  if (!s) return null;
  const shown = zone ?? s.timeZone;
  const options = zones().includes(s.timeZone) ? zones() : [s.timeZone, ...zones()];

  async function onSave(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      settings.replace(await api.changeTimetableSettings(shown, s!.revision));
      setZone(null);
      toast('success', `Time zone set to ${shown}.`);
    } catch (failure) {
      setError(failure instanceof ApiError && failure.code === 'old_revision'
        ? 'Someone else changed the time zone. Reload the page.'
        : describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card as="form" className="mt-5 flex flex-wrap items-end gap-2" onSubmit={onSave} aria-label="Time zone">
      <label className="flex flex-col gap-1.5 text-sm font-medium">
        Time zone of lesson timetables
        <NativeSelect wrapClassName="min-w-64" value={shown} onChange={(e) => setZone(e.target.value)} disabled={!manage || busy}>
          {options.map((z) => <option key={z} value={z}>{z}</option>)}
        </NativeSelect>
      </label>
      {manage && (
        <Button variant="outline" type="submit" disabled={busy || shown === s.timeZone}>Save time zone</Button>
      )}
      {error && <FormError className="basis-full">{error}</FormError>}
    </Card>
  );
}

function CreateForm() {
  const toast = useToast();
  const navigate = useNavigate();
  const [name, setName] = useState('');
  const [mode, setMode] = useState<SiteRuleMode>('block');
  const [template, setTemplate] = useState('');
  const templates = useLoad((signal) => api.siteRuleTemplates(signal).catch(() => ({ items: [] })), []);
  const chosen = templates.data?.items.find((t) => t.id === template);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const problem = groupNameProblem(name);
    if (problem) {
      setError(problem);
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const created = await api.createSiteRules(name, chosen ? 'block' : mode, chosen?.id);
      toast('success', `Rule set ${created.name} created.`);
      navigate(`/site-rules/${created.id}`);
    } catch (failure) {
      setError(failure instanceof ApiError && failure.code === 'already_exists'
        ? 'A rule set with this name already exists.'
        : describeError(failure));
      setBusy(false);
    }
  }

  return (
    <Card as="form" className="mt-5 flex flex-wrap items-end gap-2" onSubmit={onSubmit} aria-label="New rule set" noValidate>
      <label className="flex flex-col gap-1.5 text-sm font-medium">
        Name
        <Input className="w-64" value={name} onChange={(e) => setName(e.target.value)} maxLength={100} disabled={busy} />
      </label>
      <label className="flex flex-col gap-1.5 text-sm font-medium">
        Start from
        <NativeSelect value={template} onChange={(e) => {
          const id = e.target.value;
          setTemplate(id);
          const t = templates.data?.items.find((x) => x.id === id);
          if (t) {
            setMode('block');
            if (!name.trim()) setName(t.name);
          }
        }} disabled={busy}>
          <option value="">Empty list</option>
          {templates.data?.items.map((t) => (
            <option key={t.id} value={t.id}>{t.name} ({t.domains.length} sites)</option>
          ))}
        </NativeSelect>
      </label>
      <label className="flex flex-col gap-1.5 text-sm font-medium">
        Mode
        <NativeSelect value={chosen ? 'block' : mode} onChange={(e) => setMode(e.target.value as SiteRuleMode)}
          disabled={busy || !!chosen}>
          <option value="block">{MODE_LABEL.block}</option>
          <option value="allow_only">{MODE_LABEL.allow_only}</option>
        </NativeSelect>
      </label>
      <Button type="submit" disabled={busy}>
        {busy ? 'Creating…' : 'Create rule set'}
      </Button>
      {chosen && (
        <p className="basis-full text-muted-foreground text-sm" aria-label="Template description">
          {chosen.description} The new rule set starts as a draft with these sites; edit it, then publish it and
          choose its rooms.
        </p>
      )}
      {error && <FormError className="basis-full">{error}</FormError>}
    </Card>
  );
}
