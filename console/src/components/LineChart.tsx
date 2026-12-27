import { useId, useState } from 'react';
import { t } from '../i18n';

export interface LineSeries<P> {
  name: string;
  color: string;
  value: (p: P) => number | null;
}

const W = 560;
const H = 180;
const PAD = { left: 48, right: 12, top: 10, bottom: 24 };

/**
 * A line chart of one measure over days (one axis; map 14.9): a 2px line per series, a crosshair with one tooltip for
 * every series, a legend for two or more series and a table view. Labels are plain text.
 */
export function LineChart<P>({ title, points, at, label, series, format, max }: {
  title: string;
  points: P[];
  at: (p: P) => number;
  label: (p: P) => string;
  series: LineSeries<P>[];
  format: (v: number) => string;
  max?: number;
}) {
  const id = useId();
  const [hover, setHover] = useState<number | null>(null);
  const times = points.map(at);
  const t0 = times[0] ?? 0;
  const t1 = Math.max(times[times.length - 1] ?? 0, t0 + 86_400_000);
  const top = max ?? niceTop(Math.max(0, ...points.flatMap((p) => series.map((s) => s.value(p) ?? 0))));
  const x = (t: number) => PAD.left + ((t - t0) / (t1 - t0)) * (W - PAD.left - PAD.right);
  const y = (v: number) => PAD.top + (1 - v / (top || 1)) * (H - PAD.top - PAD.bottom);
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
      d += `${prev === null || t - prev > 1.5 * 86_400_000 ? 'M' : 'L'}${x(t).toFixed(1)},${y(v).toFixed(1)}`;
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
    setHover(points.length ? best : null);
  }

  const h = hover === null ? undefined : points[hover];
  return (
    <figure className="m-0" aria-labelledby={`${id}-t`}>
      <figcaption id={`${id}-t`} className="text-sm font-medium">{title}</figcaption>
      {series.length > 1 && (
        <ul className="mt-1 flex flex-wrap gap-4 text-xs text-muted-foreground" aria-label={t('Legend')}>
          {series.map((s) => (
            <li key={s.name} className="flex items-center gap-1.5">
              <svg width="14" height="4" aria-hidden="true"><line x1="0" y1="2" x2="14" y2="2" stroke={s.color} strokeWidth="2" strokeLinecap="round" /></svg>
              {s.name}
            </li>
          ))}
        </ul>
      )}
      <div className="relative">
        <svg viewBox={`0 0 ${W} ${H}`} className="h-auto w-full touch-none" role="img" aria-label={title}
          onPointerMove={onMove} onPointerLeave={() => setHover(null)}>
          {ticks.map((v) => (
            <g key={v}>
              <line x1={PAD.left} x2={W - PAD.right} y1={y(v)} y2={y(v)} stroke="var(--border)" strokeWidth="1" />
              <text x={PAD.left - 6} y={y(v) + 4} textAnchor="end" fontSize="11" fill="var(--muted-foreground)">{format(v)}</text>
            </g>
          ))}
          {points.length > 0 && (
            <>
              <text x={PAD.left} y={H - 6} fontSize="11" fill="var(--muted-foreground)">{label(points[0]!)}</text>
              <text x={W - PAD.right} y={H - 6} fontSize="11" textAnchor="end" fill="var(--muted-foreground)">{label(points[points.length - 1]!)}</text>
            </>
          )}
          {paths.map((d, i) => (
            <path key={series[i]!.name} d={d} fill="none" stroke={series[i]!.color} strokeWidth="2" strokeLinejoin="round" strokeLinecap="round" />
          ))}
          {hover !== null && h !== undefined && (
            <g pointerEvents="none">
              <line x1={x(times[hover]!)} x2={x(times[hover]!)} y1={PAD.top} y2={H - PAD.bottom} stroke="var(--muted-foreground)" strokeWidth="1" />
              {series.map((s) => {
                const v = s.value(h);
                return v === null ? null : <circle key={s.name} cx={x(times[hover]!)} cy={y(v)} r="4" fill={s.color} stroke="var(--card)" strokeWidth="2" />;
              })}
            </g>
          )}
        </svg>
        {hover !== null && h !== undefined && (
          <div role="status" className="pointer-events-none absolute top-1 rounded-md border bg-popover px-2 py-1 text-xs shadow"
            style={{ left: `${Math.min(70, (x(times[hover]!) / W) * 100)}%` }}>
            <div className="text-muted-foreground">{label(h)}</div>
            {series.map((s) => {
              const v = s.value(h);
              return (
                <div key={s.name} className="flex items-center gap-1.5">
                  <svg width="10" height="4" aria-hidden="true"><line x1="0" y1="2" x2="10" y2="2" stroke={s.color} strokeWidth="2" /></svg>
                  <strong>{v === null ? '—' : format(v)}</strong> <span className="text-muted-foreground">{s.name}</span>
                </div>
              );
            })}
          </div>
        )}
      </div>
      <details className="mt-1 text-xs">
        <summary className="cursor-pointer text-muted-foreground">{t('Show as table')}</summary>
        <table className="mt-1 w-full">
          <thead>
            <tr>
              <th scope="col" className="text-left">{t('Day')}</th>
              {series.map((s) => <th key={s.name} scope="col" className="text-right">{s.name}</th>)}
            </tr>
          </thead>
          <tbody>
            {points.map((p, i) => (
              <tr key={i}>
                <td>{label(p)}</td>
                {series.map((s) => {
                  const v = s.value(p);
                  return <td key={s.name} className="text-right">{v === null ? '—' : format(v)}</td>;
                })}
              </tr>
            ))}
          </tbody>
        </table>
      </details>
    </figure>
  );
}

function niceTop(v: number): number {
  if (v <= 0) return 4;
  const p = Math.pow(10, Math.floor(Math.log10(v)));
  const m = v / p;
  return ([1, 2, 2.5, 5, 10].find((n) => n >= m) ?? 10) * p;
}
