import { useId, useMemo, useState } from 'react';
import { api } from '../api/endpoints';
import { describeError } from '../api/client';
import type { DeviceHealthReading, DiskHealth, DiskHistory, HealthIssue, HealthKind, MetricLatest, MetricPoint, MetricRange } from '../api/types';
import { LineChart } from '../components/LineChart';
import { useLoad } from '../components/useLoad';
import { useEvery } from '../components/useEvery';
import { ErrorState, Loading } from '../components/States';
import { Card } from '../components/ui/card';
import { Button } from '../components/ui/button';
import { dateTime } from '../format';
import { L, locale, t } from '../i18n';

export const ISSUE_LABEL: Record<HealthKind, string> = {
  disk_low: L('System disk almost full'),
  memory_high: L('Memory above 90% for 15 minutes'),
  cpu_high: L('Processor above 90% for 15 minutes'),
  rules_failing: L('Website rules cannot be applied'),
  agent_restarts: L('Agent restarted 3 or more times in 24 hours'),
  metrics_missing: L('Online but no metrics for 15 minutes'),
  offline_long: L('Offline for more than 24 hours'),
  disk_health: L('A disk reports a problem (SMART)'),
  battery_worn: L('Battery below half of its design capacity'),
};

const DISK_STATUS: Record<DiskHealth['status'], string> = {
  ok: L('Healthy'),
  warning: L('Warning'),
  failing: L('Failing'),
  unknown: L('Unknown'),
};

const RANGE_LABEL: Record<MetricRange, string> = { '24h': L('24 hours'), '7d': L('7 days'), '90d': L('90 days') };

export function bytes(n: number | null | undefined): string {
  if (n === null || n === undefined) return '—';
  const units = ['B', 'KB', 'MB', 'GB', 'TB', 'PB'];
  let v = n;
  let i = 0;
  while (v >= 1024 && i < units.length - 1) {
    v /= 1024;
    i++;
  }
  return `${v >= 100 || i === 0 ? Math.round(v) : v.toFixed(1)} ${units[i]}`;
}

export function share(used: number | null | undefined, total: number | null | undefined): number | null {
  return used == null || total == null || total <= 0 ? null : (used * 100) / total;
}

export function duration(seconds: number | null | undefined): string {
  if (seconds == null) return '—';
  const d = Math.floor(seconds / 86400);
  const h = Math.floor((seconds % 86400) / 3600);
  const m = Math.floor((seconds % 3600) / 60);
  return d > 0 ? t('{d} d {h} h', { d, h }) : h > 0 ? t('{h} h {m} min', { h, m }) : t('{m} min', { m });
}

const pct = (v: number | null) => (v === null ? '—' : `${Math.round(v)}%`);

/** Health findings with an icon-free text label and level; never colour alone. */
export function IssueList({ issues }: { issues: HealthIssue[] }) {
  if (issues.length === 0) return <span className="text-muted-foreground">{t('No problems')}</span>;
  return (
    <ul className="flex flex-col gap-1">
      {issues.map((i) => (
        <li key={i.kind} className={i.level === 'critical' ? 'text-destructive' : 'text-warning'}>
          <span className="font-medium">{i.level === 'critical' ? t('Critical') : t('Warning')}:</span> {t(ISSUE_LABEL[i.kind])}
        </li>
      ))}
    </ul>
  );
}

/**
 * Technical metrics of a device (map 10.2 to 10.12, D-205 to D-208): the latest values, the health findings and
 * charts of processor, memory, system disk and network for 24 hours (5-minute samples), 7 or 90 days (hours).
 */
export function MetricsSection({ deviceId }: { deviceId: string }) {
  const [range, setRange] = useState<MetricRange>('24h');
  const load = useLoad((signal) => api.deviceMetrics(deviceId, range, signal), [deviceId, range]);
  useEvery(60_000, load.reload);
  const m = load.data;

  return (
    <Card as="section" aria-labelledby="metrics-title">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 id="metrics-title">{t('Health and performance')}</h2>
        <div role="group" aria-label={t('Period')} className="flex gap-1">
          {(Object.keys(RANGE_LABEL) as MetricRange[]).map((r) => (
            <Button key={r} size="sm" variant={r === range ? 'default' : 'outline'} aria-pressed={r === range}
              onClick={() => setRange(r)}>
              {t(RANGE_LABEL[r])}
            </Button>
          ))}
        </div>
      </div>
      {load.loading && !m ? (
        <Loading label={t('Loading metrics')} />
      ) : load.error ? (
        <ErrorState message={describeError(load.error)} onRetry={load.reload} />
      ) : m ? (
        <>
          <div className="mt-3" data-testid="device-issues"><IssueList issues={m.issues} /></div>
          {m.health && <HealthFacts health={m.health} />}
          {m.health && m.health.disks.length > 0 && <DiskHistorySection deviceId={deviceId} />}
          {m.latest ? <LatestFacts latest={m.latest} /> : (
            <p className="mt-3 text-muted-foreground" data-testid="metrics-none">
              {t('No metrics yet. The ClassGuard agent sends them every 5 minutes once the computer is active.')}
            </p>
          )}
          {m.points.length > 0 && (
            <div className="mt-4 grid gap-4 lg:grid-cols-2">
              <MetricChart title={t('Processor')} unit="percent" range={range} points={m.points}
                series={[{ name: t('Average use'), color: 'var(--series-1)', value: (p) => p.cpuAvg }]} />
              <MetricChart title={t('Memory used')} unit="percent" range={range} points={m.points}
                series={[{ name: t('Memory used'), color: 'var(--series-1)',
                  value: (p) => share(p.memoryUsedBytes, p.memoryTotalBytes) }]} />
              <MetricChart title={t('System disk used')} unit="percent" range={range} points={m.points}
                series={[{ name: t('Disk used'), color: 'var(--series-1)',
                  value: (p) => share(p.diskUsedBytes, p.diskTotalBytes) }]} />
              <MetricChart title={range === '24h' ? t('Network per 5 minutes') : t('Network per hour')} unit="bytes"
                range={range} points={m.points}
                series={[
                  { name: t('Received'), color: 'var(--series-1)', value: (p) => p.netReceivedBytes },
                  { name: t('Sent'), color: 'var(--series-2)', value: (p) => p.netSentBytes },
                ]} />
            </div>
          )}
        </>
      ) : null}
    </Card>
  );
}

type DiskDay = DiskHistory['days'][number];

/** Map 23.2: how each disk's wear and temperature moved, from the day's last reading; kept a year. */
function DiskHistorySection({ deviceId }: { deviceId: string }) {
  const [days, setDays] = useState<30 | 90 | 365>(90);
  const load = useLoad((signal) => api.deviceDiskHistory(deviceId, days, signal), [deviceId, days]);
  const at = (p: DiskDay) => Date.parse(`${p.day}T00:00:00Z`);
  const label = (p: DiskDay) => new Date(at(p)).toLocaleDateString(locale(), { day: 'numeric', month: 'short', timeZone: 'UTC' });
  const disks = (load.data?.disks ?? []).filter((d) => d.days.length > 1);
  return (
    <div className="mt-4" data-testid="disk-history">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h3 className="text-sm font-medium">{t('Disk history')}</h3>
        <div role="group" aria-label={t('Disk history period')} className="flex gap-1">
          {([30, 90, 365] as const).map((n) => (
            <Button key={n} size="sm" variant={n === days ? 'default' : 'outline'} aria-pressed={n === days} onClick={() => setDays(n)}>
              {t('{count} days', { count: n })}
            </Button>
          ))}
        </div>
      </div>
      {load.loading && !load.data ? (
        <Loading label={t('Loading disk history')} />
      ) : load.error ? (
        <ErrorState message={describeError(load.error)} onRetry={load.reload} />
      ) : disks.length === 0 ? (
        <p className="text-muted-foreground mt-1 text-sm" data-testid="disk-history-none">{t('Not enough days yet: a line is kept for each day the computer reports its disks.')}</p>
      ) : (
        <div className="mt-2 grid gap-4 lg:grid-cols-2">
          {disks.map((d) => (
            <LineChart key={d.name} title={t('Disk {disk}: wear and temperature', { disk: d.name })} points={d.days} at={at} label={label}
              format={(v) => String(Math.round(v))}
              series={[
                { name: t('Rated life used (%)'), color: 'var(--series-1)', value: (p) => p.wearPercent },
                { name: t('Temperature (°C)'), color: 'var(--series-2)', value: (p) => p.temperatureC },
              ]} />
          ))}
        </div>
      )}
    </div>
  );
}

/** Map 10.9 (D-271): disks and battery as the computer's system reports them, read about once an hour. */
function HealthFacts({ health }: { health: DeviceHealthReading }) {
  const b = health.battery;
  return (
    <div className="mt-3" data-testid="device-hardware-health">
      <h3 className="text-sm font-medium">{t('Disks and battery')}</h3>
      {health.disks.length > 0 && (
        <ul className="mt-1 text-sm">
          {health.disks.map((d) => (
            <li key={d.name}>
              <strong>{d.model ?? d.name}</strong>{': '}
              <span className={d.status === 'failing' ? 'text-destructive font-medium' : undefined}>{t(DISK_STATUS[d.status])}</span>
              {d.temperatureC !== null && <> · {t('{value} °C', { value: d.temperatureC })}</>}
              {d.wearPercent !== null && <> · {t('{value} % of rated life used', { value: d.wearPercent })}</>}
              {d.powerOnHours !== null && <> · {t('{value} hours powered on', { value: d.powerOnHours.toLocaleString(locale()) })}</>}
            </li>
          ))}
        </ul>
      )}
      {b && (
        <p className="mt-1 text-sm" data-testid="battery-health">
          {t('Battery')}{': '}
          {[
            b.chargePercent !== null ? t('{value} % charged', { value: b.chargePercent }) : null,
            b.onPower === null ? null : b.onPower ? t('on mains power') : t('on battery'),
            b.healthPercent !== null ? t('holds {value} % of its design capacity', { value: b.healthPercent }) : null,
            b.cycles !== null ? t('{value} charge cycles', { value: b.cycles }) : null,
          ].filter((x) => x !== null).join(' · ')}
        </p>
      )}
      {health.disks.length === 0 && !b && <p className="text-muted-foreground text-sm">{t('The computer reported no disk or battery details.')}</p>}
      <p className="text-muted-foreground text-xs">{t('Read {time}', { time: dateTime(health.readAt) })}</p>
    </div>
  );
}

function LatestFacts({ latest }: { latest: MetricLatest }) {
  return (
    <dl className="details mt-3" data-testid="metrics-latest">
      <dt>{t('Last sample')}</dt>
      <dd>{dateTime(latest.receivedAt)}</dd>
      <dt>{t('Processor')}</dt>
      <dd>{pct(latest.cpuAvg)}</dd>
      <dt>{t('Memory')}</dt>
      <dd>{t('{used} of {total}', { used: bytes(latest.memoryUsedBytes), total: bytes(latest.memoryTotalBytes) })}</dd>
      <dt>{t('System disk')}</dt>
      <dd>
        {t('{used} of {total}', { used: bytes(latest.diskUsedBytes), total: bytes(latest.diskTotalBytes) })}
        {latest.diskUsedBytes !== null && latest.diskTotalBytes !== null && (
          <> · {t('{size} free', { size: bytes(latest.diskTotalBytes - latest.diskUsedBytes) })}</>
        )}
      </dd>
      <dt>{t('Running for')}</dt>
      <dd>{duration(latest.uptimeSeconds)}</dd>
      <dt>{t('Agent running for')}</dt>
      <dd>{duration(latest.agentUptimeSeconds)}</dd>
      <dt>{t('Website rules')}</dt>
      <dd>{latest.rulesFailing === null ? t('Not applied on this computer') : latest.rulesFailing ? t('Cannot be applied') : t('Applied')}</dd>
    </dl>
  );
}

interface Series {
  name: string;
  color: string;
  value: (p: MetricPoint) => number | null;
}

const W = 560;
const H = 180;
const PAD = { left: 52, right: 12, top: 10, bottom: 24 };

/**
 * A line chart of one measure (one axis), a 2px line per series, a gap where samples are missing, a crosshair with
 * one tooltip for every series, a legend for two series and a table view. Values are numbers only.
 */
export function MetricChart({ title, unit, range, points, series }: {
  title: string;
  unit: 'percent' | 'bytes';
  range: MetricRange;
  points: MetricPoint[];
  series: Series[];
}) {
  const id = useId();
  const [hover, setHover] = useState<number | null>(null);
  const times = useMemo(() => points.map((p) => Date.parse(p.at)), [points]);
  const step = range === '24h' ? 5 * 60_000 : 3_600_000;
  const t0 = times[0] ?? 0;
  const t1 = Math.max(times[times.length - 1] ?? 0, t0 + step);
  const top = unit === 'percent' ? 100 : niceTop(Math.max(0, ...points.flatMap((p) => series.map((s) => s.value(p) ?? 0))));
  const x = (t: number) => PAD.left + ((t - t0) / (t1 - t0)) * (W - PAD.left - PAD.right);
  const y = (v: number) => PAD.top + (1 - v / (top || 1)) * (H - PAD.top - PAD.bottom);
  const fmt = (v: number | null) => (v === null ? '—' : unit === 'percent' ? pct(v) : bytes(v));
  const ticks = [0, top / 2, top];

  const paths = series.map((s) => {
    let d = '';
    let prev: number | null = null;
    points.forEach((p, i) => {
      const v = s.value(p);
      const t = times[i]!;
      if (v === null) {
        prev = null;
        return;
      }
      // Break the line where more than two periods are missing.
      d += `${prev === null || t - prev > 2.5 * step ? 'M' : 'L'}${x(t).toFixed(1)},${y(v).toFixed(1)}`;
      prev = t;
    });
    return d;
  });

  function onMove(e: React.PointerEvent<SVGSVGElement>) {
    const box = e.currentTarget.getBoundingClientRect();
    const px = ((e.clientX - box.left) / box.width) * W;
    let best = 0;
    times.forEach((t, i) => {
      if (Math.abs(x(t) - px) < Math.abs(x(times[best]!) - px)) best = i;
    });
    setHover(best);
  }

  const h = hover === null ? null : points[hover];
  return (
    <figure className="m-0" aria-labelledby={`${id}-t`}>
      <figcaption id={`${id}-t`} className="text-sm font-medium">{title}</figcaption>
      {series.length > 1 && (
        <ul className="mt-1 flex gap-4 text-xs text-muted-foreground" aria-label={t('Legend')}>
          {series.map((s) => (
            <li key={s.name} className="flex items-center gap-1.5">
              <svg width="14" height="4" aria-hidden="true"><line x1="0" y1="2" x2="14" y2="2" stroke={s.color} strokeWidth="2" strokeLinecap="round" /></svg>
              {s.name}
            </li>
          ))}
        </ul>
      )}
      <div className="relative">
        <svg viewBox={`0 0 ${W} ${H}`} className="w-full h-auto touch-none" role="img"
          aria-label={`${title}, ${t(RANGE_LABEL[range])}`} onPointerMove={onMove} onPointerLeave={() => setHover(null)}>
          {ticks.map((v) => (
            <g key={v}>
              <line x1={PAD.left} x2={W - PAD.right} y1={y(v)} y2={y(v)} stroke="var(--border)" strokeWidth="1" />
              <text x={PAD.left - 6} y={y(v) + 4} textAnchor="end" fontSize="11" fill="var(--muted-foreground)">{fmt(v)}</text>
            </g>
          ))}
          <text x={PAD.left} y={H - 6} fontSize="11" fill="var(--muted-foreground)">{axisTime(t0, range)}</text>
          <text x={W - PAD.right} y={H - 6} fontSize="11" textAnchor="end" fill="var(--muted-foreground)">{axisTime(t1, range)}</text>
          {paths.map((d, i) => (
            <path key={series[i]!.name} d={d} fill="none" stroke={series[i]!.color} strokeWidth="2"
              strokeLinejoin="round" strokeLinecap="round" />
          ))}
          {hover !== null && (
            <g pointerEvents="none">
              <line x1={x(times[hover]!)} x2={x(times[hover]!)} y1={PAD.top} y2={H - PAD.bottom} stroke="var(--muted-foreground)" strokeWidth="1" />
              {series.map((s) => {
                const v = s.value(points[hover]!);
                return v === null ? null : (
                  <circle key={s.name} cx={x(times[hover]!)} cy={y(v)} r="4" fill={s.color} stroke="var(--card)" strokeWidth="2" />
                );
              })}
            </g>
          )}
        </svg>
        {h && hover !== null && (
          <div role="status" className="pointer-events-none absolute top-1 rounded-md border bg-popover px-2 py-1 text-xs shadow"
            style={{ left: `${Math.min(70, (x(times[hover]!) / W) * 100)}%` }}>
            <div className="text-muted-foreground">{dateTime(h.at)}</div>
            {series.map((s) => (
              <div key={s.name} className="flex items-center gap-1.5">
                <svg width="10" height="4" aria-hidden="true"><line x1="0" y1="2" x2="10" y2="2" stroke={s.color} strokeWidth="2" /></svg>
                <strong>{fmt(s.value(h))}</strong> <span className="text-muted-foreground">{s.name}</span>
              </div>
            ))}
          </div>
        )}
      </div>
      <details className="mt-1 text-xs">
        <summary className="cursor-pointer text-muted-foreground">{t('Show as table')}</summary>
        <table className="mt-1 w-full">
          <thead>
            <tr>
              <th scope="col" className="text-left">{t('Time')}</th>
              {series.map((s) => <th key={s.name} scope="col" className="text-right">{s.name}</th>)}
            </tr>
          </thead>
          <tbody>
            {points.map((p) => (
              <tr key={p.at}>
                <td>{dateTime(p.at)}</td>
                {series.map((s) => <td key={s.name} className="text-right">{fmt(s.value(p))}</td>)}
              </tr>
            ))}
          </tbody>
        </table>
      </details>
    </figure>
  );
}

function niceTop(v: number): number {
  if (v <= 0) return 1024;
  const p = Math.pow(1024, Math.floor(Math.log(v) / Math.log(1024)));
  const m = v / p;
  const nice = [1, 2, 4, 8, 16, 32, 64, 128, 256, 512, 1024].find((n) => n >= m) ?? 1024;
  return nice * p;
}

function axisTime(t: number, range: MetricRange): string {
  const d = new Date(t);
  return range === '24h'
    ? d.toLocaleString(locale(), { weekday: 'short', hour: '2-digit', minute: '2-digit' })
    : d.toLocaleDateString(locale(), { day: 'numeric', month: 'short' });
}
