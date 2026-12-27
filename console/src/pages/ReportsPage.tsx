import { useMemo, useState } from 'react';
import { Printer } from 'lucide-react';
import { api, type BuiltReport, type ReportEntry } from '../api/endpoints';
import { describeError, download } from '../api/client';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { dateTime } from '../format';
import { t } from '../i18n';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Input } from '../components/ui/input';
import { NativeSelect } from '../components/ui/native-select';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

const DAY = 24 * 60 * 60 * 1000;

function day(offset: number): string {
  return new Date(Date.now() + offset * DAY).toISOString().slice(0, 10);
}

/** Start of a day (UTC) as the server reads it; the "to" day is included, so it ends at the next midnight. */
function period(from: string, to: string): { from?: string; to?: string } {
  return {
    from: from ? `${from}T00:00:00Z` : undefined,
    to: to ? new Date(Date.parse(`${to}T00:00:00Z`) + DAY).toISOString().replace('.000Z', 'Z') : undefined,
  };
}

const PRESETS = [7, 30, 90] as const;

/**
 * Reports (map section 15): the reports the user may read, shown as tables, exported as CSV with data.export or
 * printed as PDF (the printed page, as for the dashboard, D-212), and scheduled daily or weekly by users who see the
 * whole organization; scheduled runs are kept 90 days.
 */
export function ReportsPage() {
  const catalog = useLoad((signal) => api.reports(signal), []);
  const [chosen, setChosen] = useState<string>('');

  if (catalog.loading && !catalog.data) return <Loading label={t('Loading reports')} />;
  if (catalog.error) return <ErrorState page message={describeError(catalog.error)} onRetry={catalog.reload} />;
  const items = catalog.data?.items ?? [];
  const current = items.find((r) => r.id === chosen) ?? items[0];

  return (
    <section aria-labelledby="reports-title">
      <PageHeader>
        <div>
          <h1 id="reports-title">{t('Reports')}</h1>
          <p className="text-muted-foreground">
            {t('Devices, the organization, user activity, security, rule compliance, applications and web filtering. Each report shows only what your role and rooms allow.')}
          </p>
        </div>
      </PageHeader>
      {items.length === 0 ? (
        <EmptyState title={t('No reports for your role')}>{t('Ask an owner for a role that can read devices, rules or the audit log.')}</EmptyState>
      ) : (
        <>
          <nav className="mt-5 flex flex-wrap gap-2 print:hidden" aria-label={t('Reports')}>
            {items.map((r) => (
              <Button key={r.id} variant={current?.id === r.id ? 'default' : 'outline'}
                aria-pressed={current?.id === r.id} onClick={() => setChosen(r.id)}>{r.title}</Button>
            ))}
          </nav>
          {current && <ReportView key={current.id} entry={current} canExport={!!catalog.data?.canExport} />}
          {catalog.data?.canSchedule && <Schedules items={items} canExport={!!catalog.data?.canExport} />}
        </>
      )}
    </section>
  );
}

function ReportView({ entry, canExport }: { entry: ReportEntry; canExport: boolean }) {
  const toast = useToast();
  const [from, setFrom] = useState(day(-30));
  const [to, setTo] = useState(day(0));
  const [shown, setShown] = useState(() => period(day(-30), day(0)));
  const report = useLoad((signal) => api.report(entry.id, entry.periodic ? shown : {}, signal), [entry.id, shown]);
  const [busy, setBusy] = useState(false);
  const [filter, setFilter] = useState('');

  function preset(days: number) {
    const f = day(-days);
    const until = day(0);
    setFrom(f);
    setTo(until);
    setShown(period(f, until));
  }

  async function exportCsv() {
    setBusy(true);
    try {
      await download(`/api/v1/reports/${encodeURIComponent(entry.id)}/export`, entry.periodic ? shown : undefined);
    } catch (failure) {
      toast('error', describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card as="section" className="mt-5" aria-label={entry.title}>
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h2 className="text-lg font-semibold">{entry.title}</h2>
          <p className="text-muted-foreground text-sm">{entry.description}</p>
        </div>
        <div className="flex flex-wrap items-end gap-2 print:hidden">
          {entry.periodic && (
            <div role="group" aria-label={t('Quick period')} className="flex gap-1">
              {PRESETS.map((n) => (
                <Button key={n} type="button" size="sm" variant="ghost" onClick={() => preset(n)}>{t('{count} days', { count: n })}</Button>
              ))}
            </div>
          )}
          {entry.periodic && (
            <form className="flex flex-wrap items-end gap-2" aria-label={t('Period')} onSubmit={(e) => {
              e.preventDefault();
              setShown(period(from, to));
            }}>
              <label className="flex flex-col gap-1.5 text-sm font-medium">
                {t('From')}
                <Input type="date" value={from} onChange={(e) => setFrom(e.target.value)} />
              </label>
              <label className="flex flex-col gap-1.5 text-sm font-medium">
                {t('To')}
                <Input type="date" value={to} onChange={(e) => setTo(e.target.value)} />
              </label>
              <Button type="submit" variant="outline">{t('Show')}</Button>
            </form>
          )}
          {canExport && (
            <Button onClick={exportCsv} disabled={busy}>{t('Export CSV')}</Button>
          )}
          <Button variant="outline" onClick={() => window.print()}>
            <Printer aria-hidden="true" /> {t('Print or save as PDF')}
          </Button>
        </div>
      </div>
      {report.loading && !report.data ? (
        <Loading label={t('Building {report}', { report: entry.title })} />
      ) : report.error ? (
        <ErrorState message={describeError(report.error)} onRetry={report.reload} />
      ) : report.data ? (
        <>
          <label className="mt-4 flex max-w-sm flex-col gap-1.5 text-sm font-medium print:hidden">
            {t('Find in this report')}
            <Input type="search" value={filter} onChange={(e) => setFilter(e.target.value)}
              placeholder={t('Name, room, program…')} />
          </label>
          <ReportTables report={report.data} filter={filter} />
        </>
      ) : null}
    </Card>
  );
}

/** Rows that contain the filter text in any cell (case ignored); the whole report when the filter is empty. */
function matching(rows: (string | null)[][], filter: string): (string | null)[][] {
  const needle = filter.trim().toLocaleLowerCase();
  if (!needle) return rows;
  return rows.filter((row) => row.some((v) => v != null && v.toLocaleLowerCase().includes(needle)));
}

function ReportTables({ report, filter }: { report: BuiltReport; filter: string }) {
  const sections = useMemo(() => report.sections.map((s) => ({ ...s, shown: matching(s.rows, filter) })),
    [report, filter]);
  return (
    <div>
      <p className="text-muted-foreground mt-3 text-sm">
        {report.from ? `${dateTime(report.from)} – ${dateTime(report.to)}` : t('State now')} · {t('built {time}', { time: dateTime(report.generatedAt) })}
      </p>
      {sections.map((s) => (
        <div key={s.title} className="mt-4 print:break-inside-avoid">
          <h3 className="font-medium">
            {s.title}{' '}
            <span className="text-muted-foreground text-sm font-normal">
              {s.shown.length === s.rows.length
                ? t('{count} rows', { count: s.rows.length })
                : t('{shown} of {count} rows', { shown: s.shown.length, count: s.rows.length })}
            </span>
          </h3>
          {s.rows.length === 0 ? (
            <p className="text-muted-foreground text-sm">{t('Nothing to show.')}</p>
          ) : s.shown.length === 0 ? (
            <p className="text-muted-foreground text-sm">{t('No row contains “{text}”.', { text: filter.trim() })}</p>
          ) : (
            <Table wrapClassName="mt-2" aria-label={s.title}>
              <TableHeader>
                <TableRow>
                  {s.columns.map((c) => <TableHead key={c} scope="col">{c}</TableHead>)}
                </TableRow>
              </TableHeader>
              <TableBody>
                {s.shown.map((row, i) => (
                  <TableRow key={i}>
                    {row.map((v, j) => <TableCell key={j}>{v ?? '—'}</TableCell>)}
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          )}
        </div>
      ))}
    </div>
  );
}

function Schedules({ items, canExport }: { items: ReportEntry[]; canExport: boolean }) {
  const toast = useToast();
  const schedules = useLoad((signal) => api.reportSchedules(signal), []);
  const runs = useLoad((signal) => api.reportRuns(signal), []);
  const [reportId, setReportId] = useState(items[0]?.id ?? '');
  const [frequency, setFrequency] = useState<'daily' | 'weekly'>('weekly');
  const [busy, setBusy] = useState(false);
  const title = (id: string) => items.find((r) => r.id === id)?.title ?? id;

  async function create(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    try {
      await api.createReportSchedule(reportId, frequency);
      toast('success', frequency === 'daily'
        ? t('{report} will be built every day.', { report: title(reportId) })
        : t('{report} will be built every week.', { report: title(reportId) }));
      schedules.reload();
    } catch (failure) {
      toast('error', describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  async function remove(id: string, reportTitle: string) {
    setBusy(true);
    try {
      await api.removeReportSchedule(id);
      toast('success', t('Schedule of {report} removed.', { report: reportTitle }));
      schedules.reload();
    } catch (failure) {
      toast('error', describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  async function open(id: string) {
    try {
      await download(`/api/v1/report-runs/${encodeURIComponent(id)}/content`);
    } catch (failure) {
      toast('error', describeError(failure));
    }
  }

  return (
    <div className="mt-5 grid gap-5 lg:grid-cols-2 print:hidden">
      <Card as="section" aria-label={t('Scheduled reports')}>
        <h2 className="text-lg font-semibold">{t('Scheduled reports')}</h2>
        <p className="text-muted-foreground text-sm">
          {t('Built automatically and kept here for 90 days. Nothing is sent by e-mail.')}
        </p>
        <form className="mt-3 flex flex-wrap items-end gap-2" onSubmit={create} aria-label={t('New schedule')}>
          <label className="flex flex-col gap-1.5 text-sm font-medium">
            {t('Report')}
            <NativeSelect value={reportId} onChange={(e) => setReportId(e.target.value)} disabled={busy}>
              {items.map((r) => <option key={r.id} value={r.id}>{r.title}</option>)}
            </NativeSelect>
          </label>
          <label className="flex flex-col gap-1.5 text-sm font-medium">
            {t('Every')}
            <NativeSelect value={frequency} onChange={(e) => setFrequency(e.target.value as 'daily' | 'weekly')}
              disabled={busy}>
              <option value="daily">{t('Day (last day)')}</option>
              <option value="weekly">{t('Week (last 7 days)')}</option>
            </NativeSelect>
          </label>
          <Button type="submit" disabled={busy || !reportId}>{t('Add schedule')}</Button>
        </form>
        {schedules.error ? (
          <ErrorState message={describeError(schedules.error)} onRetry={schedules.reload} />
        ) : (schedules.data?.items.length ?? 0) === 0 ? (
          <p className="text-muted-foreground mt-3 text-sm">{t('No schedules yet.')}</p>
        ) : (
          <Table wrapClassName="mt-3" aria-label={t('Schedules')}>
            <TableHeader>
              <TableRow>
                <TableHead scope="col">{t('Report')}</TableHead>
                <TableHead scope="col">{t('Every')}</TableHead>
                <TableHead scope="col">{t('Next')}</TableHead>
                <TableHead scope="col">{t('Added by')}</TableHead>
                <TableHead scope="col"><span className="sr-only">{t('Actions')}</span></TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {schedules.data!.items.map((s) => (
                <TableRow key={s.id}>
                  <TableCell>{title(s.reportId)}</TableCell>
                  <TableCell>{s.frequency === 'daily' ? t('Day') : t('Week')}</TableCell>
                  <TableCell>{dateTime(s.nextRunAt)}</TableCell>
                  <TableCell>{s.createdByName}</TableCell>
                  <TableCell>
                    <Button variant="outline" size="sm" disabled={busy} onClick={() => remove(s.id, title(s.reportId))}
                      aria-label={t('Remove schedule of {report}', { report: title(s.reportId) })}>{t('Remove')}</Button>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        )}
      </Card>
      <Card as="section" aria-label={t('Built reports')}>
        <h2 className="text-lg font-semibold">{t('Built reports')}</h2>
        {runs.error ? (
          <ErrorState message={describeError(runs.error)} onRetry={runs.reload} />
        ) : (runs.data?.items.length ?? 0) === 0 ? (
          <p className="text-muted-foreground mt-3 text-sm">{t('No scheduled report has been built yet.')}</p>
        ) : (
          <Table wrapClassName="mt-3" aria-label={t('Runs')}>
            <TableHeader>
              <TableRow>
                <TableHead scope="col">{t('Report')}</TableHead>
                <TableHead scope="col">{t('Built')}</TableHead>
                <TableHead scope="col">{t('Rows')}</TableHead>
                <TableHead scope="col"><span className="sr-only">{t('Download')}</span></TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {runs.data!.items.map((r) => (
                <TableRow key={r.id}>
                  <TableCell>{r.title}</TableCell>
                  <TableCell>{dateTime(r.generatedAt)}</TableCell>
                  <TableCell>{r.rows}</TableCell>
                  <TableCell>
                    {canExport ? (
                      <Button variant="outline" size="sm" onClick={() => open(r.id)}
                        aria-label={t('Download {report} of {time}', { report: r.title, time: dateTime(r.generatedAt) })}>CSV</Button>
                    ) : '—'}
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        )}
      </Card>
    </div>
  );
}
