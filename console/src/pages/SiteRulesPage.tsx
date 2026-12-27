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
import { L, t } from '../i18n';
import { BlockStatsCard, DnsFilterCard } from './WebFilterCards';

export const MODE_LABEL: Record<SiteRuleMode, string> = {
  block: L('Block listed sites'),
  allow_only: L('Allow only listed sites'),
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
          <h1 id="site-rules-title">{t('Website rules')}</h1>
          <p className="text-muted-foreground">{t('Block distracting sites in a classroom, or allow only the sites of the lesson.')}</p>
        </div>
      </PageHeader>
      <TimeZoneCard manage={manage} />
      <DnsFilterCard manage={manage} />
      <BlockStatsCard />
      {manage && <CreateForm />}
      {list.loading && !list.data ? (
        <Loading label={t('Loading website rules')} />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : (list.data?.items.length ?? 0) === 0 ? (
        <EmptyState title={t('No website rules yet')}>
          {manage ? t('Create a rule set, add sites, publish it and choose its rooms.') : null}
        </EmptyState>
      ) : (
        <Table wrapClassName="mt-5">
          <TableHeader>
            <TableRow>
              <TableHead scope="col">{t('Name')}</TableHead>
              <TableHead scope="col">{t('Mode')}</TableHead>
              <TableHead scope="col">{t('Sites')}</TableHead>
              <TableHead scope="col">{t('Published')}</TableHead>
              <TableHead scope="col">{t('Rooms')}</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {list.data?.items.map((s) => (
              <TableRow key={s.id}>
                <TableCell><Link to={`/site-rules/${s.id}`}>{s.name}</Link></TableCell>
                <TableCell>{t(MODE_LABEL[s.mode])}</TableCell>
                <TableCell>{s.entries}</TableCell>
                <TableCell>{s.currentVersion ? t('Version {version}', { version: s.currentVersion }) : t('Not published')}</TableCell>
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
      toast('success', t('Time zone set to {zone}.', { zone: shown }));
    } catch (failure) {
      setError(failure instanceof ApiError && failure.code === 'old_revision'
        ? t('Someone else changed the time zone. Reload the page.')
        : describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card as="form" className="mt-5 flex flex-wrap items-end gap-2" onSubmit={onSave} aria-label={t('Time zone')}>
      <label className="flex flex-col gap-1.5 text-sm font-medium">
        {t('Time zone of lesson timetables')}
        <NativeSelect wrapClassName="min-w-64" value={shown} onChange={(e) => setZone(e.target.value)} disabled={!manage || busy}>
          {options.map((z) => <option key={z} value={z}>{z}</option>)}
        </NativeSelect>
      </label>
      {manage && (
        <Button variant="outline" type="submit" disabled={busy || shown === s.timeZone}>{t('Save time zone')}</Button>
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
  const chosen = templates.data?.items.find((x) => x.id === template);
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
      toast('success', t('Rule set {name} created.', { name: created.name }));
      navigate(`/site-rules/${created.id}`);
    } catch (failure) {
      setError(failure instanceof ApiError && failure.code === 'already_exists'
        ? t('A rule set with this name already exists.')
        : describeError(failure));
      setBusy(false);
    }
  }

  return (
    <Card as="form" className="mt-5 flex flex-wrap items-end gap-2" onSubmit={onSubmit} aria-label={t('New rule set')} noValidate>
      <label className="flex flex-col gap-1.5 text-sm font-medium">
        {t('Name')}
        <Input className="w-64" value={name} onChange={(e) => setName(e.target.value)} maxLength={100} disabled={busy} />
      </label>
      <label className="flex flex-col gap-1.5 text-sm font-medium">
        {t('Start from')}
        <NativeSelect value={template} onChange={(e) => {
          const id = e.target.value;
          setTemplate(id);
          const found = templates.data?.items.find((x) => x.id === id);
          if (found) {
            setMode('block');
            if (!name.trim()) setName(found.name);
          }
        }} disabled={busy}>
          <option value="">{t('Empty list')}</option>
          {templates.data?.items.map((x) => (
            <option key={x.id} value={x.id}>{t('{name} ({count} sites)', { name: x.name, count: x.domains.length })}</option>
          ))}
        </NativeSelect>
      </label>
      <label className="flex flex-col gap-1.5 text-sm font-medium">
        {t('Mode')}
        <NativeSelect value={chosen ? 'block' : mode} onChange={(e) => setMode(e.target.value as SiteRuleMode)}
          disabled={busy || !!chosen}>
          <option value="block">{t(MODE_LABEL.block)}</option>
          <option value="allow_only">{t(MODE_LABEL.allow_only)}</option>
        </NativeSelect>
      </label>
      <Button type="submit" disabled={busy}>
        {busy ? t('Creating…') : t('Create rule set')}
      </Button>
      {chosen && (
        <p className="basis-full text-muted-foreground text-sm" aria-label={t('Template description')}>
          {chosen.description} {t('The new rule set starts as a draft with these sites; edit it, then publish it and choose its rooms.')}
        </p>
      )}
      {error && <FormError className="basis-full">{error}</FormError>}
    </Card>
  );
}
