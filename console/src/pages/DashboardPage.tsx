import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { ChevronDown, ChevronUp, Download, Printer, Settings2 } from 'lucide-react';
import { api } from '../api/endpoints';
import { describeError, download } from '../api/client';
import type { Dashboard, DashboardDay, DashboardReport, DashboardWidget, NamedCount } from '../api/types';
import { useLoad } from '../components/useLoad';
import { useEvery } from '../components/useEvery';
import { ErrorState, Loading } from '../components/States';
import { Card } from '../components/ui/card';
import { Button } from '../components/ui/button';
import { NativeSelect } from '../components/ui/native-select';
import { PageHeader } from '../components/ui/page-header';
import { useToast } from '../components/Toasts';
import { LineChart } from '../components/LineChart';
import { alertText } from './alertKinds';
import { L, locale, t } from '../i18n';

export const WIDGET_LABEL: Record<DashboardWidget, string> = {
  devices: L('Devices'),
  connections: L('Online and offline'),
  security: L('Security'),
  compliance: L('Rules compliance'),
  applications: L('Applications'),
  web_filtering: L('Web filtering'),
  organization: L('Organization'),
  history: L('History'),
};

const REPORT: Partial<Record<DashboardWidget, DashboardReport>> = {
  devices: 'devices',
  connections: 'connections',
  security: 'security',
  compliance: 'compliance',
  applications: 'applications',
  web_filtering: 'web_filtering',
  organization: 'devices',
  history: 'history',
};

const LABEL: Record<string, string> = {
  pending: L('Pending'), active: L('Active'), revoked: L('Revoked'), windows: 'Windows', linux: 'Linux', macos: 'macOS',
  corporate: L('Corporate'), byod: 'BYOD', shared: L('Shared'), kiosk: L('Kiosk'), block: L('Block listed sites'),
  allow_only: L('Allow only listed sites'), organization: L('Organization'), branch: L('Branches'), room: L('Rooms'),
  group: L('Groups'), device: L('Computer exceptions'), current: L('Current rules'), outdated: L('Older rules'),
  waiting: L('Not reported yet'), unsigned: L('Not delivered'), not_reported: L('Not reported'), tpm: 'TPM', file: L('File'),
};
const label = (k: string) => (LABEL[k] ? t(LABEL[k]) : k);

/**
 * The dashboard (map section 14, D-209 to D-212): ready widgets the user switches on and orders (saved per user),
 * numbers by permission and scope, daily history charts, a CSV per widget and a print view for PDF. Refreshed every
 * 60 s while visible.
 */
export function DashboardPage() {
  const toast = useToast();
  // Map 20.2 (D-250): one branch or room, kept in the address so the view can be shared and reloaded.
  const [params, setParams] = useSearchParams();
  const place: Place = { branchId: params.get('branchId') ?? undefined, roomId: params.get('roomId') ?? undefined };
  const data = useLoad((signal) => api.dashboard(place, signal), [place.branchId, place.roomId]);
  const prefs = useLoad((signal) => api.dashboardWidgets(signal), []);
  useEvery(60_000, data.reload);
  const [editing, setEditing] = useState(false);
  // The period of the History widget; the CSV export uses the same one (D-211, D-212).
  const [historyDays, setHistoryDays] = useState(30);
  const d = data.data;
  const shown = (prefs.data?.widgets ?? []).filter((w) => d && available(d, w));

  async function exportCsv(report: DashboardReport) {
    try {
      await download('/api/v1/dashboard/export', { report, days: historyDays, ...place });
    } catch (e) {
      toast('error', describeError(e));
    }
  }

  return (
    <section aria-labelledby="dashboard-title">
      <PageHeader>
        <div>
          <h1 id="dashboard-title">{t('Dashboard')}</h1>
          <p className="text-muted-foreground">{t('The state of your computers, rules and applications at a glance.')}</p>
        </div>
        <div className="flex flex-wrap gap-2 print:hidden">
          <Button variant="outline" onClick={() => setEditing((v) => !v)} aria-expanded={editing}>
            <Settings2 aria-hidden="true" /> {t('Customize')}
          </Button>
          <Button variant="outline" onClick={() => window.print()}>
            <Printer aria-hidden="true" /> {t('Print or save as PDF')}
          </Button>
        </div>
      </PageHeader>
      {editing && prefs.data && d && (
        <WidgetEditor widgets={prefs.data.widgets} revision={prefs.data.revision}
          canUse={(w) => available(d, w)}
          onSaved={() => {
            setEditing(false);
            prefs.reload();
            toast('success', t('Dashboard saved.'));
          }} />
      )}
      {d && d.devices !== null && (
        <PlacePicker place={place} onChange={(next) => {
          const p = new URLSearchParams();
          if (next.branchId) p.set('branchId', next.branchId);
          if (next.roomId) p.set('roomId', next.roomId);
          setParams(p);
        }} />
      )}
      {(data.loading && !d) || (prefs.loading && !prefs.data) ? (
        <Loading label={t('Loading dashboard')} />
      ) : data.error ? (
        <ErrorState message={describeError(data.error)} onRetry={data.reload} />
      ) : d ? (
        shown.length === 0 ? (
          <Card className="mt-5"><p className="text-muted-foreground" data-testid="dashboard-empty">{t('No widgets chosen. Use Customize to add some.')}</p></Card>
        ) : (
          <div className="mt-5 grid gap-4 lg:grid-cols-2 print:block">
            {shown.map((w) => (
              <Card as="section" key={w} aria-labelledby={`w-${w}`} data-testid={`widget-${w}`}
                className={`${w === 'history' ? 'lg:col-span-2' : ''} print:mb-4 print:break-inside-avoid`}>
                <div className="flex items-center justify-between gap-2">
                  <h2 id={`w-${w}`}>{t(WIDGET_LABEL[w])}</h2>
                  {REPORT[w] && (
                    <Button size="sm" variant="ghost" className="print:hidden" onClick={() => void exportCsv(REPORT[w]!)}
                      aria-label={t('Download {widget} as CSV', { widget: t(WIDGET_LABEL[w]) })}>
                      <Download aria-hidden="true" /> CSV
                    </Button>
                  )}
                </div>
                <Widget kind={w} d={d} days={historyDays} onDays={setHistoryDays} place={place} />
              </Card>
            ))}
          </div>
        )
      ) : null}
    </section>
  );
}

function available(d: Dashboard, w: DashboardWidget): boolean {
  switch (w) {
    case 'devices': return d.devices !== null;
    case 'connections': return d.connections !== null;
    case 'security': return d.security !== null;
    case 'applications': return d.applications !== null;
    case 'organization': return d.organization !== null;
    case 'compliance': return d.compliance !== null;
    case 'web_filtering': return d.webFiltering !== null;
    case 'history': return d.history;
  }
}

type Place = { branchId?: string; roomId?: string };

/** A link into a list with the dashboard's place and the filter of the number (map 20.2, D-250). */
function listLink(path: string, place: Place, filter: Record<string, string> = {}): string {
  const q = new URLSearchParams();
  if (place.roomId) q.set('roomId', place.roomId);
  else if (place.branchId) q.set('branchId', place.branchId);
  Object.entries(filter).forEach(([k, v]) => q.set(k, v));
  const s = q.toString();
  return s ? `${path}?${s}` : path;
}

/** Branch and room of the dashboard (map 20.2, D-250); the rooms follow the chosen branch. */
function PlacePicker({ place, onChange }: { place: Place; onChange: (p: Place) => void }) {
  const branches = useLoad((signal) => api.branches(signal), []);
  const list = branches.data?.items ?? [];
  if (list.length === 0) return null;
  const branchOfRoom = list.find((b) => b.rooms.some((r) => r.id === place.roomId))?.id;
  const branchId = place.branchId ?? branchOfRoom ?? '';
  const rooms = list.filter((b) => !branchId || b.id === branchId).flatMap((b) => b.rooms);
  return (
    <Card className="mt-5 flex flex-wrap items-end gap-3 print:hidden" data-testid="dashboard-place">
      <label className="flex flex-col gap-1.5 text-sm font-medium">
        {t('Branch')}
        <NativeSelect wrapClassName="min-w-56" value={branchId}
          onChange={(e) => onChange({ branchId: e.target.value || undefined })}>
          <option value="">{t('All branches')}</option>
          {list.map((b) => <option key={b.id} value={b.id}>{b.name}</option>)}
        </NativeSelect>
      </label>
      <label className="flex flex-col gap-1.5 text-sm font-medium">
        {t('Room')}
        <NativeSelect wrapClassName="min-w-56" value={place.roomId ?? ''}
          onChange={(e) => onChange(e.target.value ? { roomId: e.target.value } : { branchId: branchId || undefined })}>
          <option value="">{t('All rooms')}</option>
          {rooms.map((r) => <option key={r.id} value={r.id}>{r.name}</option>)}
        </NativeSelect>
      </label>
      {(place.branchId || place.roomId) && (
        <p className="text-xs text-muted-foreground">
          {t('Counted for the chosen place: computers, compliance and computers following rule sets. Rule sets, assignments and the history are those of the whole organization.')}
        </p>
      )}
    </Card>
  );
}

function Widget({ kind, d, days, onDays, place }: { kind: DashboardWidget; d: Dashboard; days: number; onDays: (n: number) => void; place: Place }) {
  const dev = (filter: Record<string, string> = {}) => listLink('/devices', place, filter);
  switch (kind) {
    case 'devices': {
      const x = d.devices!;
      return (
        <>
          <Tiles items={[[L('Computers'), x.total, dev()], [L('Active'), x.byState.active ?? 0, dev({ state: 'active' })],
            [L('Pending'), x.byState.pending ?? 0, dev({ state: 'pending' })], [L('Revoked'), x.byState.revoked ?? 0, dev({ state: 'revoked' })]]} />
          <Bars title={t('By system')} items={entries(x.byOs)} link={(name) => dev({ os: name })} />
          <Bars title={t('By ownership')} items={entries(x.byOwnership)} />
          <Bars title={t('Agent versions')} items={x.agentVersions} />
        </>
      );
    }
    case 'connections': {
      const x = d.connections!;
      return (
        <>
          <Tiles items={[[L('Online'), x.online, dev({ connection: 'online' })], [L('Offline'), x.offline, dev({ connection: 'offline' })],
            [L('Never connected'), x.neverConnected, dev({ connection: 'never_connected' })]]} />
          <p className="mt-3 text-sm text-muted-foreground">
            {t('Seen in the last 24 hours:')} <strong className="text-foreground">{x.seenLast24Hours}</strong> · {t('in the last 7 days:')}{' '}
            <strong className="text-foreground">{x.seenLast7Days}</strong>. <Link to="/monitoring" className="print:hidden">{t('Open monitoring')}</Link>
          </p>
        </>
      );
    }
    case 'security': {
      const x = d.security!;
      return (
        <>
          <Tiles items={[[L('Critical alerts'), x.openCritical, '/alerts'], [L('Warnings'), x.openWarning, '/alerts'],
            [L('Suspected copies'), x.suspectedCopies], [L('With unwanted software'), x.devicesWithUnwanted, '/unwanted-software']]} />
          <Bars title={t('Open alerts by kind')} items={Object.entries(x.openAlertsByKind).map(([k, n]) => ({ name: alertText(k as never), devices: n }))} raw />
          <Bars title={t('Device key protection (active computers)')} items={entries(x.keyProtection)} />
          <p className="mt-3 text-sm text-muted-foreground">{t('Revoked in the last 30 days:')} <strong className="text-foreground">{x.revokedLast30Days}</strong></p>
        </>
      );
    }
    case 'applications': {
      const x = d.applications!;
      return (
        <>
          <Tiles items={[[L('Computers with inventory'), x.devicesWithInventory], [L('Different programs'), x.distinctPrograms], [L('Unwanted patterns'), x.unwantedPatterns, '/unwanted-software'], [L('With unwanted software'), x.devicesWithUnwanted, '/unwanted-software']]} />
          <Bars title={t('Most installed programs')} items={x.topPrograms} raw />
          <Bars title={t('Unwanted software found')} items={x.topUnwanted} raw />
        </>
      );
    }
    case 'organization': {
      const x = d.organization!;
      return <Tiles items={[[L('Branches'), x.branches], [L('Rooms'), x.rooms], [L('Departments'), x.departments], [L('Groups'), x.groups], [L('Computers without room'), x.devicesWithoutRoom]]} />;
    }
    case 'compliance': {
      const x = d.compliance!;
      const rate = x.total === 0 ? null : Math.round((x.states.current * 100) / x.total);
      const compliance = place.branchId ? `/site-rule-compliance?branchId=${encodeURIComponent(place.branchId)}` : '/site-rule-compliance';
      return (
        <>
          <Tiles items={[[L('Apply current rules'), rate === null ? '—' : `${rate}%`], [L('Computers'), x.total, compliance],
            [L('Older rules'), x.states.outdated, compliance], [L('Not reported'), x.states.waiting, compliance]]} />
          <Bars title={t('Current rules by branch')} items={x.branches.map((b) => ({ name: b.name, devices: b.current, of: b.total }))} raw
            link={(name) => {
              const b = x.branches.find((y) => y.name === name);
              return b ? `/site-rule-compliance?branchId=${encodeURIComponent(b.id)}` : undefined;
            }} />
          <p className="mt-3 text-sm print:hidden"><Link to="/site-rule-compliance">{t('Open compliance')}</Link></p>
        </>
      );
    }
    case 'web_filtering': {
      const x = d.webFiltering!;
      return (
        <>
          <Tiles items={[[L('Rule sets'), x.ruleSets], [L('Published'), x.published], [L('Computers with rules'), x.devicesWithRules], [L('Without rules'), x.devicesWithoutRules]]} />
          <p className="mt-3 text-sm text-muted-foreground">
            {t('Published lists hold')} <strong className="text-foreground">{x.domains}</strong> {t('sites and')}{' '}
            <strong className="text-foreground">{x.pages}</strong> {t('pages;')}{' '}
            <strong className="text-foreground">{x.lessons}</strong> {t('lessons in')}{' '}
            <strong className="text-foreground">{x.roomsWithTimetable}</strong>{' '}
            {t('rooms with a timetable. Counted from the settings: visited sites are not collected.')}
          </p>
          <Bars title={t('Rule sets by mode')} items={entries(x.modes)} />
          <Bars title={t('Assigned at level')} items={entries(x.assignments)} />
          <Bars title={t('Computers following a rule set')} items={x.topSets.map((s) => ({ name: s.name, devices: s.devices }))} raw />
          <h3 className="mt-4 text-sm font-medium">{t('Blocked sites')}</h3>
          <Tiles items={[[L('Blocked in 7 days'), x.blockedLast7Days, '/site-rules'], [L('Blocked in 30 days'), x.blockedLast30Days, '/site-rules']]} />
          <p className="mt-2 text-sm text-muted-foreground">{t('Counted by the DNS filter of the computers; which site was blocked is never collected.')}</p>
        </>
      );
    }
    case 'history':
      return <History days={days} setDays={onDays} />;
  }
}

function History({ days, setDays }: { days: number; setDays: (n: number) => void }) {
  const load = useLoad((signal) => api.dashboardHistory(days, signal), [days]);
  const items = load.data?.items ?? [];
  const at = (p: DashboardDay) => Date.parse(`${p.day}T00:00:00Z`);
  const dayLabel = (p: DashboardDay) => new Date(at(p)).toLocaleDateString(locale(), { day: 'numeric', month: 'short', timeZone: 'UTC' });
  const whole = (v: number) => String(Math.round(v));
  return (
    <>
      <div role="group" aria-label={t('Period')} className="mt-2 flex gap-1 print:hidden">
        {[30, 90, 365].map((n) => (
          <Button key={n} size="sm" variant={n === days ? 'default' : 'outline'} aria-pressed={n === days} onClick={() => setDays(n)}>
            {t('{count} days', { count: n })}
          </Button>
        ))}
      </div>
      {load.loading && !load.data ? (
        <Loading label={t('Loading history')} />
      ) : load.error ? (
        <ErrorState message={describeError(load.error)} onRetry={load.reload} />
      ) : items.length === 0 ? (
        <p className="mt-3 text-muted-foreground" data-testid="history-none">{t('No history yet. A line is written every hour for the current day.')}</p>
      ) : (
        <div className="mt-3 grid gap-6 lg:grid-cols-2">
          <LineChart title={t('Computers')} points={items} at={at} label={dayLabel} format={whole}
            series={[
              { name: t('Computers'), color: 'var(--series-1)', value: (p) => p.devices },
              { name: t('Seen in 24 hours'), color: 'var(--series-2)', value: (p) => p.seenLastDay },
            ]} />
          <LineChart title={t('Active and online')} points={items} at={at} label={dayLabel} format={whole}
            series={[
              { name: t('Active'), color: 'var(--series-1)', value: (p) => p.active },
              { name: t('Online'), color: 'var(--series-2)', value: (p) => p.online },
            ]} />
          <LineChart title={t('Computers with unwanted software')} points={items} at={at} label={dayLabel} format={whole}
            series={[{ name: t('With unwanted software'), color: 'var(--series-1)', value: (p) => p.devicesUnwanted }]} />
          <LineChart title={t('Open alerts')} points={items} at={at} label={dayLabel} format={whole}
            series={[
              { name: t('Critical'), color: 'var(--series-1)', value: (p) => p.openCritical },
              { name: t('Warnings'), color: 'var(--series-2)', value: (p) => p.openWarning },
            ]} />
          <LineChart title={t('Apply current rules')} points={items} at={at} label={dayLabel} max={100}
            format={(v) => `${Math.round(v)}%`}
            series={[{ name: t('Current rules'), color: 'var(--series-1)', value: (p) => (p.rulesTotal === 0 ? null : (p.rulesCurrent * 100) / p.rulesTotal) }]} />
        </div>
      )}
    </>
  );
}

function entries(m: Record<string, number>): NamedCount[] {
  return Object.entries(m).map(([name, devices]) => ({ name, devices }));
}

/** Numbers in boxes; a number with a link opens the list it counts (map 20.2, D-250). */
function Tiles({ items }: { items: ([string, number | string] | [string, number | string, string | undefined])[] }) {
  return (
    <ul className="mt-3 grid grid-cols-2 gap-3 sm:grid-cols-4" aria-label={t('Numbers')}>
      {items.map(([name, value, to]) => (
        <li key={name} className="rounded-lg border">
          {to ? (
            <Link to={to} className="block rounded-lg px-3 py-2 no-underline hover:bg-muted focus-visible:outline-2"
              aria-label={`${t(name)}: ${value}`}>
              <div className="text-xl font-semibold tabular-nums text-foreground">{value}</div>
              <div className="text-xs text-muted-foreground">{t(name)}</div>
            </Link>
          ) : (
            <div className="px-3 py-2">
              <div className="text-xl font-semibold tabular-nums">{value}</div>
              <div className="text-xs text-muted-foreground">{t(name)}</div>
            </div>
          )}
        </li>
      ))}
    </ul>
  );
}

/** A list of horizontal bars, one colour, the value as text beside each bar; empty lists are left out. */
function Bars({ title, items, raw = false, link }: {
  title: string; items: (NamedCount & { of?: number })[]; raw?: boolean; link?: (name: string) => string | undefined;
}) {
  const shown = items.filter((i) => i.devices > 0 || i.of);
  if (shown.length === 0) return null;
  const top = Math.max(...shown.map((i) => i.of ?? i.devices), 1);
  return (
    <div className="mt-4">
      <h3 className="text-sm font-medium">{title}</h3>
      <ul className="mt-1 flex flex-col gap-1.5">
        {shown.map((i) => (
          <li key={i.name} className="grid grid-cols-[minmax(0,10rem)_1fr_auto] items-center gap-2 text-sm">
            {link?.(i.name) ? (
              <Link to={link(i.name)!} className="truncate" title={raw ? i.name : label(i.name)}>{raw ? i.name : label(i.name)}</Link>
            ) : (
              <span className="truncate" title={raw ? i.name : label(i.name)}>{raw ? i.name : label(i.name)}</span>
            )}
            <span className="h-2 rounded-full bg-muted" aria-hidden="true">
              <span className="block h-2 rounded-full" style={{ width: `${(i.devices / top) * 100}%`, background: 'var(--series-1)' }} />
            </span>
            <span className="tabular-nums text-muted-foreground">{i.of !== undefined ? t('{used} of {total}', { used: i.devices, total: i.of }) : i.devices}</span>
          </li>
        ))}
      </ul>
    </div>
  );
}

function WidgetEditor({ widgets, revision, canUse, onSaved }: {
  widgets: DashboardWidget[];
  revision: number;
  canUse: (w: DashboardWidget) => boolean;
  onSaved: () => void;
}) {
  const all = Object.keys(WIDGET_LABEL) as DashboardWidget[];
  const [order, setOrder] = useState<DashboardWidget[]>([...widgets, ...all.filter((w) => !widgets.includes(w))]);
  const [on, setOn] = useState<Set<DashboardWidget>>(new Set(widgets));
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  useEffect(() => setError(null), [order, on]);

  function move(i: number, by: number) {
    const next = [...order];
    const [w] = next.splice(i, 1);
    next.splice(i + by, 0, w!);
    setOrder(next);
  }

  async function save() {
    setBusy(true);
    try {
      await api.saveDashboardWidgets(order.filter((w) => on.has(w)), revision);
      onSaved();
    } catch (e) {
      setError(describeError(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card as="section" aria-labelledby="customize-title" className="mt-5 print:hidden">
      <h2 id="customize-title">{t('Customize the dashboard')}</h2>
      <p className="text-sm text-muted-foreground">{t('Choose the widgets you want to see and their order. Only you see this choice.')}</p>
      <ul className="mt-3 flex flex-col gap-1">
        {order.map((w, i) => (
          <li key={w} className="flex items-center gap-2">
            <label className="flex flex-1 items-center gap-2 text-sm">
              <input type="checkbox" checked={on.has(w)} disabled={!canUse(w)}
                onChange={(e) => {
                  const next = new Set(on);
                  if (e.target.checked) next.add(w); else next.delete(w);
                  setOn(next);
                }} />
              {t(WIDGET_LABEL[w])}
              {!canUse(w) && <span className="text-muted-foreground">{t('(not available with your rights)')}</span>}
            </label>
            <Button size="sm" variant="ghost" disabled={i === 0} onClick={() => move(i, -1)} aria-label={t('Move {widget} up', { widget: t(WIDGET_LABEL[w]) })}><ChevronUp aria-hidden="true" /></Button>
            <Button size="sm" variant="ghost" disabled={i === order.length - 1} onClick={() => move(i, 1)} aria-label={t('Move {widget} down', { widget: t(WIDGET_LABEL[w]) })}><ChevronDown aria-hidden="true" /></Button>
          </li>
        ))}
      </ul>
      {error && <p className="mt-2 text-sm text-destructive" role="alert">{error}</p>}
      <div className="mt-3 flex gap-2">
        <Button onClick={() => void save()} disabled={busy}>{t('Save')}</Button>
      </div>
    </Card>
  );
}
