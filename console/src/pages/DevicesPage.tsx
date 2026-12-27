import { useEffect, useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router';
import { api } from '../api/endpoints';
import { describeError, download } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import type { Connection, DeviceFilter, DeviceState, Os } from '../api/types';
import { useLoad } from '../components/useLoad';
import { useEvery } from '../components/useEvery';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { ConnectionBadge, StateBadge } from '../components/Badges';
import { Pager } from '../components/Pager';
import { ago, dateTime, osLabel } from '../format';
import { Alert } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Input } from '../components/ui/input';
import { NativeSelect } from '../components/ui/native-select';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { t } from '../i18n';

const PAGE_SIZE = 50;
/** FR-ADM-001 criterion 3: the list is read again every 30 seconds while it is visible. */
export const REFRESH_MS = 30_000;

/**
 * Device list (FR-ADM-001, GET /api/v1/devices). Filters and sort live in the address, so a view can be shared and
 * reloaded. Devices come only from enrollment by an agent with a token (FR-DEV-002); the console never creates any.
 * "Pending" devices have enrolled and wait for their first contact.
 */
export function DevicesPage() {
  const [params, setParams] = useSearchParams();
  const { can } = useAuth();
  const [exporting, setExporting] = useState(false);
  const [exportProblem, setExportProblem] = useState<string | null>(null);
  const filter: DeviceFilter = {
    search: params.get('search') ?? undefined,
    state: (params.get('state') as DeviceState | null) ?? undefined,
    connection: (params.get('connection') as Connection | null) ?? undefined,
    os: (params.get('os') as Os | null) ?? undefined,
    groupId: params.get('groupId') ?? undefined,
    branchId: params.get('branchId') ?? undefined,
    roomId: params.get('roomId') ?? undefined,
    tag: params.get('tag') ?? undefined,
    sort: params.get('sort') === 'lastSeen' ? 'lastSeen' : 'name',
  };
  const key = JSON.stringify(filter);
  const [cursors, setCursors] = useState<(string | undefined)[]>([undefined]);
  const cursor = cursors[cursors.length - 1];
  const [search, setSearch] = useState(filter.search ?? '');

  useEffect(() => setCursors([undefined]), [key]);

  const groups = useLoad((signal) => api.groups(undefined, signal), []);
  // Map 20.2 (D-250): branch and room, also from the links of the dashboard.
  const branches = useLoad((signal) => api.branches(signal), []);
  const branchList = branches.data?.items ?? [];
  const roomList = branchList.filter((b) => !filter.branchId || b.id === filter.branchId).flatMap((b) => b.rooms);
  // Map 5.16 (D-248): the tags of the reached devices are the choices of the tag filter.
  const tags = useLoad((signal) => api.deviceTags(signal), []);
  const page = useLoad((signal) => api.devices({ ...filter, cursor, limit: PAGE_SIZE }, signal), [key, cursor]);
  // FR-ADM-001/3: the connection state shown is at most 30 seconds old while the page is open.
  useEvery(REFRESH_MS, page.reload);

  function update(name: string, value: string) {
    const next = new URLSearchParams(params);
    if (value) next.set(name, value);
    else next.delete(name);
    setParams(next);
  }

  function onSearch(event: FormEvent) {
    event.preventDefault();
    update('search', search.trim());
  }

  // FR-ADM-003: the same filters as the list, every page; the server records the export.
  async function exportCsv() {
    setExporting(true);
    setExportProblem(null);
    try {
      await download('/api/v1/device-export', { search: filter.search, state: filter.state, connection: filter.connection,
        os: filter.os, groupId: filter.groupId, branchId: filter.branchId, roomId: filter.roomId, tag: filter.tag,
        sort: filter.sort });
    } catch (failure) {
      setExportProblem(describeError(failure));
    } finally {
      setExporting(false);
    }
  }
  const filtered = !!(filter.search || filter.state || filter.connection || filter.os || filter.groupId || filter.tag
    || filter.branchId || filter.roomId);
  const tagChoices = tags.data?.items ?? [];
  // A tag from the address that no reached device carries any more stays selectable, so the filter can be seen.
  const tagOptions: [string, string][] = [['', t('Any tag')], ...tagChoices.map((x) => [x.tag, `${x.tag} (${x.devices})`] as [string, string])];
  if (filter.tag && !tagChoices.some((x) => x.tag.toLowerCase() === filter.tag?.toLowerCase())) {
    tagOptions.push([filter.tag, filter.tag]);
  }
  const tagValue = tagChoices.find((x) => x.tag.toLowerCase() === filter.tag?.toLowerCase())?.tag ?? filter.tag ?? '';
  const groupName = groups.data?.items.find((g) => g.id === filter.groupId)?.name;

  return (
    <section aria-labelledby="devices-title">
      <PageHeader>
        <div>
          <h1 id="devices-title">{t('Devices')}</h1>
          <p className="text-muted-foreground">{t('Devices of your organization. Connection state is computed by the server.')}</p>
        </div>
        {can('data.export') && (
          <Button variant="outline" onClick={() => void exportCsv()} disabled={exporting}>
            {exporting ? t('Exporting…') : t('Export CSV')}
          </Button>
        )}
      </PageHeader>
      {exportProblem && <Alert variant="destructive" role="alert" className="mb-4">{exportProblem}</Alert>}

      <div className="mb-4 flex flex-wrap items-center gap-2 rounded-xl border bg-card/60 p-2 shadow-xs [&>label]:mb-0" role="search">
        <form onSubmit={onSearch} className="flex gap-1.5">
          <label className="sr-only" htmlFor="device-search">
            {t('Search devices by name')}
          </label>
          <Input
            className="w-60"
            id="device-search"
            type="search"
            placeholder={t('Search by name')}
            maxLength={100}
            value={search}
            onChange={(e) => setSearch(e.target.value)}
          />
          <Button variant="outline" type="submit">
            {t('Search')}
          </Button>
        </form>
        <Select label={t('State')} value={filter.state ?? ''} onChange={(v) => update('state', v)}
          options={[['', t('All states')], ['pending', t('Pending')], ['active', t('Active')], ['revoked', t('Revoked')], ['retired', t('Retired')]]} />
        <Select label={t('Connection')} value={filter.connection ?? ''} onChange={(v) => update('connection', v)}
          options={[['', t('Any connection')], ['online', t('Online')], ['offline', t('Offline')], ['never_connected', t('Never connected')]]} />
        <Select label={t('Operating system')} value={filter.os ?? ''} onChange={(v) => update('os', v)}
          options={[['', t('Any system')], ['linux', 'Linux'], ['windows', 'Windows'], ['macos', 'macOS']]} />
        <Select label={t('Group')} value={filter.groupId ?? ''} onChange={(v) => update('groupId', v)}
          options={[['', t('Any group')], ...(groups.data?.items ?? []).map((g) => [g.id, g.name] as [string, string])]} />
        {(branchList.length > 0 || filter.branchId) && (
          <Select label={t('Branch')} value={filter.branchId ?? ''}
            onChange={(v) => {
              const next = new URLSearchParams(params);
              if (v) next.set('branchId', v);
              else next.delete('branchId');
              next.delete('roomId');
              setParams(next);
            }}
            options={[['', t('All branches')], ...branchList.map((b) => [b.id, b.name] as [string, string])]} />
        )}
        {(roomList.length > 0 || filter.roomId) && (
          <Select label={t('Room')} value={filter.roomId ?? ''} onChange={(v) => update('roomId', v)}
            options={[['', t('All rooms')], ...roomList.map((r) => [r.id, r.name] as [string, string])]} />
        )}
        {(tagChoices.length > 0 || filter.tag) && (
          <Select label={t('Tag')} value={tagValue} onChange={(v) => update('tag', v)} options={tagOptions} />
        )}
        <Select label={t('Sort')} value={filter.sort ?? 'name'} onChange={(v) => update('sort', v === 'name' ? '' : v)}
          options={[['name', t('Name (A–Z)')], ['lastSeen', t('Last seen (newest)')]]} />
        <Button variant="ghost" aria-pressed={filter.state === 'pending'}
          onClick={() => update('state', filter.state === 'pending' ? '' : 'pending')}>
          {t('Pending enrollment')}
        </Button>
        {filtered && (
          <Button variant="ghost"
           
           
            onClick={() => {
              setSearch('');
              setParams(filter.sort === 'lastSeen' ? { sort: 'lastSeen' } : {});
            }}>
            {t('Clear filters')}
          </Button>
        )}
      </div>
      {filter.state === 'pending' && (
        <Alert as="p" role="note">
          {t('Pending devices have enrolled with a token and wait for their first contact. A device becomes active with its first heartbeat, which the server does not accept yet (D-157): until then every enrolled device stays pending.')}
        </Alert>
      )}
      {filter.groupId && (
        <p className="text-muted-foreground">{t('Showing members of group')} <strong>{groupName ?? filter.groupId}</strong>.</p>
      )}

      {page.loading && !page.data ? (
        <Loading label={t('Loading devices')} />
      ) : page.error ? (
        <ErrorState message={describeError(page.error)} onRetry={page.reload} />
      ) : page.data && page.data.items.length === 0 ? (
        filter.state === 'pending' && !filter.search && !filter.connection && !filter.os && !filter.groupId && !filter.tag && !filter.branchId && !filter.roomId ? (
          <EmptyState title={t('No pending devices')}>
            {t('A device appears here as pending when an agent enrolls it with one of your enrollment tokens.')}
          </EmptyState>
        ) : filtered ? (
          <EmptyState title={t('No device matches these filters')}>{t('Change or clear the filters.')}</EmptyState>
        ) : (
          <EmptyState title={t('No devices yet')}>
            {t('Devices appear here after an agent enrolls them with an enrollment token. Create tokens on the Enrollment tokens page.')}
          </EmptyState>
        )
      ) : page.data ? (
        <>
          <Table aria-busy={page.loading}>
            <TableHeader>
              <TableRow>
                <TableHead scope="col">{t('Name')}</TableHead>
                <TableHead scope="col">{t('State')}</TableHead>
                <TableHead scope="col">{t('Connection')}</TableHead>
                <TableHead scope="col">{t('Operating system')}</TableHead>
                <TableHead scope="col">{t('Last seen')}</TableHead>
                <TableHead scope="col">{t('Agent')}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {page.data.items.map((d) => (
                <TableRow key={d.id}>
                  <TableCell>
                    <Link to={`/devices/${d.id}`}>{d.name}</Link>
                    {d.tags && d.tags.length > 0 && (
                      <ul className="mt-1 flex flex-wrap gap-1" aria-label={t('Tags')}>
                        {d.tags.map((tag) => (
                          <li key={tag}>
                            <button type="button" className="cursor-pointer" title={t('Show devices with this tag')}
                              onClick={() => update('tag', tag)}>
                              <Badge variant="outline">{tag}</Badge>
                            </button>
                          </li>
                        ))}
                      </ul>
                    )}
                  </TableCell>
                  <TableCell><StateBadge state={d.state} /></TableCell>
                  <TableCell><ConnectionBadge connection={d.connection} stale={d.stale} /></TableCell>
                  <TableCell>{osLabel(d.os)}</TableCell>
                  <TableCell title={dateTime(d.lastSeen)}>{ago(d.lastSeen, page.data?.serverTime)}</TableCell>
                  <TableCell>{d.agentVersion ?? <span className="text-muted-foreground">{t('Not reported')}</span>}</TableCell>
                </TableRow>
              ))}
            </TableBody>
        </Table>
          <Pager
            page={cursors.length}
            hasPrevious={cursors.length > 1}
            hasNext={!!page.data.nextCursor}
            disabled={page.loading}
            onPrevious={() => setCursors((c) => c.slice(0, -1))}
            onNext={() => setCursors((c) => [...c, page.data?.nextCursor ?? undefined])}
          />
        </>
      ) : null}
    </section>
  );
}

function Select({
  label,
  value,
  options,
  onChange,
}: {
  label: string;
  value: string;
  options: [string, string][];
  onChange: (value: string) => void;
}) {
  return (
    <label className="inline-flex">
      <span className="sr-only">{label}</span>
      <NativeSelect aria-label={label} value={value} onChange={(e) => onChange(e.target.value)}>
        {options.map(([v, text]) => (
          <option key={v} value={v}>
            {text}
          </option>
        ))}
      </NativeSelect>
    </label>
  );
}
