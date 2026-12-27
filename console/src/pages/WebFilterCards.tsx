import { useState } from 'react';
import { ApiError, describeError } from '../api/client';
import { changeWebFilterSettings, webBlocks, webFilterSettings, type BlockRange } from '../api/webFilter';
import { useLoad } from '../components/useLoad';
import { ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { FormError } from '../components/ui/alert';
import { Card } from '../components/ui/card';
import { Checkbox } from '../components/ui/checkbox';
import { NativeSelect } from '../components/ui/native-select';
import { dateTime } from '../format';
import { locale, t } from '../i18n';

/**
 * The organization's DNS filter switch (map 8.13, D-261): when on, every computer also blocks the domains of its
 * active "block" rule set at DNS level, so programs and browsers without managed policies are covered too.
 */
export function DnsFilterCard({ manage }: { manage: boolean }) {
  const toast = useToast();
  const settings = useLoad((signal) => webFilterSettings(signal), []);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const s = settings.data;
  if (!s) return null;

  async function onToggle(on: boolean) {
    setBusy(true);
    setError(null);
    try {
      settings.replace(await changeWebFilterSettings(on, s!.revision));
      toast('success', on ? t('DNS filter turned on. Computers take it with their next rules.') : t('DNS filter turned off. Computers give back their own DNS settings.'));
    } catch (failure) {
      setError(failure instanceof ApiError && failure.code === 'old_revision'
        ? t('Someone else changed the DNS filter. Reload the page.')
        : failure instanceof ApiError && failure.status === 403
          ? t('Only an administrator of the whole organization can change the DNS filter.')
          : describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card className="mt-5 flex flex-col gap-2" aria-label={t('DNS filter')}>
      <label className="flex items-center gap-2 text-sm font-medium">
        <Checkbox checked={s.dnsFilter} disabled={!manage || busy} onChange={(e) => onToggle(e.target.checked)} />
        {t('Also block at DNS level')}
      </label>
      <p className="text-muted-foreground text-sm">
        {t('The computers answer "no such site" for the sites of a "block" rule set, for every program and browser. Pages and "allow only" rule sets stay with the browsers. The computers count blocked sites per rule set and day; which site was blocked is never collected.')}
      </p>
      {s.changedAt && (
        <p className="text-muted-foreground text-xs">
          {t('Changed {time} by {name}', { time: dateTime(s.changedAt), name: s.changedByName ?? '—' })}
        </p>
      )}
      {error && <FormError>{error}</FormError>}
    </Card>
  );
}

const RANGES: BlockRange[] = [7, 30, 90];

function shortDay(day: string): string {
  const d = new Date(`${day}T00:00:00Z`);
  return d.toLocaleDateString(locale(), { day: 'numeric', month: 'short', timeZone: 'UTC' });
}

/** Blocked sites per day, rule set and room (map 8.14, 8.15, D-262): counts only. */
export function BlockStatsCard() {
  const [days, setDays] = useState<BlockRange>(7);
  const stats = useLoad((signal) => webBlocks(days, signal), [days]);
  const s = stats.data;
  const highest = Math.max(1, ...(s?.byDay.map((d) => d.count) ?? [1]));

  return (
    <Card className="mt-5 flex flex-col gap-3" aria-label={t('Blocked sites')}>
      <div className="flex flex-wrap items-end justify-between gap-2">
        <div>
          <h2 className="font-semibold">{t('Blocked sites')}</h2>
          <p className="text-muted-foreground text-sm">{t('How often the DNS filter blocked a site. Only counts are kept, never the sites.')}</p>
        </div>
        <label className="flex flex-col gap-1.5 text-sm font-medium">
          {t('Period')}
          <NativeSelect value={String(days)} onChange={(e) => setDays(Number(e.target.value) as BlockRange)}>
            {RANGES.map((r) => <option key={r} value={r}>{t('Last {count} days', { count: r })}</option>)}
          </NativeSelect>
        </label>
      </div>
      {stats.loading && !s ? (
        <Loading label={t('Loading blocked sites')} />
      ) : stats.error ? (
        <ErrorState message={describeError(stats.error)} onRetry={stats.reload} />
      ) : s && (
        <>
          <p className="text-sm" aria-label={t('Total blocked')}>
            {t('{total} blocked on {devices} computers', { total: s.total.toLocaleString(locale()), devices: s.devices })}
          </p>
          {!s.dnsFilter && s.total === 0 && (
            <p className="text-muted-foreground text-sm">{t('Turn the DNS filter on to count blocked sites.')}</p>
          )}
          {s.total > 0 && (
            <>
              <ol className="flex h-24 items-end gap-px" aria-label={t('Blocked per day')}>
                {s.byDay.map((d) => (
                  <li key={d.day} className="flex h-full flex-1 flex-col justify-end" title={`${shortDay(d.day)}: ${d.count}`}>
                    <span className="sr-only">{`${shortDay(d.day)}: ${d.count}`}</span>
                    <span className="block rounded-t-sm bg-primary" style={{ height: `${(d.count / highest) * 100}%`, minHeight: d.count > 0 ? 2 : 0 }} />
                  </li>
                ))}
              </ol>
              <div className="grid gap-4 sm:grid-cols-2">
                <Totals title={t('By rule set')} rows={s.byRuleSet.map((r) => ({ key: r.id, name: r.name, count: r.count }))} />
                <Totals title={t('By room')} rows={s.byRoom.map((r) => ({ key: r.id ?? '-', name: r.name ?? t('No room'), count: r.count }))} />
              </div>
            </>
          )}
        </>
      )}
    </Card>
  );
}

function Totals({ title, rows }: { title: string; rows: { key: string; name: string; count: number }[] }) {
  const top = rows.slice(0, 8);
  const highest = Math.max(1, ...top.map((r) => r.count));
  return (
    <div>
      <h3 className="mb-1 text-sm font-medium">{title}</h3>
      <ul className="flex flex-col gap-1" aria-label={title}>
        {top.map((r) => (
          <li key={r.key} className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-x-2 text-sm">
            <span className="truncate">{r.name}</span>
            <span className="tabular-nums">{r.count.toLocaleString(locale())}</span>
            <span className="col-span-2 h-1 rounded bg-muted">
              <span className="block h-1 rounded bg-primary" style={{ width: `${(r.count / highest) * 100}%` }} />
            </span>
          </li>
        ))}
      </ul>
    </div>
  );
}
