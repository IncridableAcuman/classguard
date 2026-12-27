import { useState } from 'react';
import { Link } from 'react-router';
import { api } from '../api/endpoints';
import { describeError } from '../api/client';
import type { WatchedConnection, WatchedDevice } from '../api/types';
import { useLoad } from '../components/useLoad';
import { useEvery } from '../components/useEvery';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { Card } from '../components/ui/card';
import { NativeSelect } from '../components/ui/native-select';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { ago, connectionLabel } from '../format';
import { IssueList, share } from './MetricsSection';
import { t } from '../i18n';

const CONNECTIONS: WatchedConnection[] = ['online', 'offline', 'never_connected'];

/**
 * Monitoring (map 10.1, 10.6, 10.7, 10.13; D-207, D-208): online and offline counts, computers with problems by the
 * fixed rules and every computer with its latest processor, memory and disk, filtered by branch and room. Refreshed
 * every 30 s while visible. Problems are shown in the console only.
 */
export function MonitoringPage() {
  const [branchId, setBranchId] = useState('');
  const [roomId, setRoomId] = useState('');
  const [onlyProblems, setOnlyProblems] = useState(true);
  const places = useLoad((signal) => api.monitoring({}, signal), []);
  const list = useLoad((signal) => api.monitoring({ branchId: branchId || undefined, roomId: roomId || undefined }, signal),
    [branchId, roomId]);
  useEvery(30_000, list.reload);
  const m = list.data;

  const branches = unique((places.data?.items ?? []).map((d) => d.branch));
  const rooms = unique((places.data?.items ?? []).filter((d) => !branchId || d.branch?.id === branchId).map((d) => d.room));
  const shown = (m?.items ?? []).filter((d) => !onlyProblems || d.issues.length > 0)
    .sort((a, b) => rank(b) - rank(a) || a.name.localeCompare(b.name));

  return (
    <section aria-labelledby="monitoring-title">
      <PageHeader>
        <div>
          <h1 id="monitoring-title">{t('Monitoring')}</h1>
          <p className="text-muted-foreground">{t('Which computers are online and which need attention.')}</p>
        </div>
      </PageHeader>
      <Card className="mt-5 flex flex-wrap items-end gap-3">
        <label className="flex flex-col gap-1.5 text-sm font-medium">
          {t('Branch')}
          <NativeSelect wrapClassName="min-w-56" value={branchId} onChange={(e) => { setBranchId(e.target.value); setRoomId(''); }}>
            <option value="">{t('All branches')}</option>
            {branches.map((b) => <option key={b.id} value={b.id}>{b.name}</option>)}
          </NativeSelect>
        </label>
        <label className="flex flex-col gap-1.5 text-sm font-medium">
          {t('Room')}
          <NativeSelect wrapClassName="min-w-56" value={roomId} onChange={(e) => setRoomId(e.target.value)}>
            <option value="">{t('All rooms')}</option>
            {rooms.map((r) => <option key={r.id} value={r.id}>{r.name}</option>)}
          </NativeSelect>
        </label>
        <label className="flex items-center gap-2 text-sm">
          <input type="checkbox" checked={onlyProblems} onChange={(e) => setOnlyProblems(e.target.checked)} />
          {t('Only computers with problems')}
        </label>
      </Card>
      {list.loading && !m ? (
        <Loading label={t('Loading monitoring')} />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : m ? (
        <>
          <ul className="mt-5 grid grid-cols-2 gap-3 md:grid-cols-5" aria-label={t('Summary')}>
            {CONNECTIONS.map((c) => (
              <li key={c}>
                <Card data-testid={`summary-${c}`}>
                  <div className="text-2xl font-semibold">{m.summary.connections[c]}</div>
                  <div className="text-muted-foreground text-sm">{connectionLabel(c)}</div>
                </Card>
              </li>
            ))}
            <li>
              <Card data-testid="summary-problems">
                <div className="text-2xl font-semibold">{m.summary.withIssues}</div>
                <div className="text-muted-foreground text-sm">{t('With problems')}</div>
              </Card>
            </li>
            <li>
              <Card data-testid="summary-critical">
                <div className="text-2xl font-semibold">{m.summary.critical}</div>
                <div className="text-muted-foreground text-sm">{t('Critical')}</div>
              </Card>
            </li>
          </ul>
          {shown.length === 0 ? (
            <EmptyState title={onlyProblems ? t('No computers with problems') : t('No computers here')} />
          ) : (
            <Table wrapClassName="mt-5">
              <TableHeader>
                <TableRow>
                  <TableHead scope="col">{t('Computer')}</TableHead>
                  <TableHead scope="col">{t('Place')}</TableHead>
                  <TableHead scope="col">{t('Connection')}</TableHead>
                  <TableHead scope="col">{t('Processor')}</TableHead>
                  <TableHead scope="col">{t('Memory')}</TableHead>
                  <TableHead scope="col">{t('Disk used')}</TableHead>
                  <TableHead scope="col">{t('Problems')}</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {shown.map((d) => (
                  <TableRow key={d.id} data-testid={`watched-${d.id}`}>
                    <TableCell><Link to={`/devices/${d.id}`}>{d.name}</Link></TableCell>
                    <TableCell>{d.room ? `${d.branch?.name ?? ''} · ${d.room.name ?? ''}` : t('No room')}</TableCell>
                    <TableCell>
                      {connectionLabel(d.connection)}
                      {d.connection === 'offline' && d.lastSeen && <span className="text-muted-foreground"> · {ago(d.lastSeen, m.serverTime)}</span>}
                    </TableCell>
                    <TableCell>{percent(d.latest?.cpuAvg ?? null)}</TableCell>
                    <TableCell>{percent(share(d.latest?.memoryUsedBytes, d.latest?.memoryTotalBytes))}</TableCell>
                    <TableCell>{percent(share(d.latest?.diskUsedBytes, d.latest?.diskTotalBytes))}</TableCell>
                    <TableCell><IssueList issues={d.issues} /></TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          )}
        </>
      ) : null}
    </section>
  );
}

function percent(v: number | null): string {
  return v === null ? '—' : `${Math.round(v)}%`;
}

function rank(d: WatchedDevice): number {
  return d.issues.reduce((n, i) => n + (i.level === 'critical' ? 10 : 1), 0);
}

function unique(refs: ({ id: string; name: string | null } | null)[]): { id: string; name: string }[] {
  const seen = new Map<string, string>();
  for (const r of refs) if (r && !seen.has(r.id)) seen.set(r.id, r.name ?? '');
  return [...seen].map(([id, name]) => ({ id, name })).sort((a, b) => a.name.localeCompare(b.name));
}
