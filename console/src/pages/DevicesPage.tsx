import { useEffect, useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router';
import { api } from '../api/endpoints';
import { describeError } from '../api/client';
import type { Connection, DeviceFilter, DeviceState, Os } from '../api/types';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { ConnectionBadge, StateBadge } from '../components/Badges';
import { Pager } from '../components/Pager';
import { ago, dateTime, osLabel } from '../format';
import { Alert } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Input } from '../components/ui/input';
import { NativeSelect } from '../components/ui/native-select';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

const PAGE_SIZE = 50;

/**
 * Device list (FR-ADM-001, GET /api/v1/devices). Filters and sort live in the address, so a view can be shared and
 * reloaded. Devices come only from enrollment by an agent with a token (FR-DEV-002); the console never creates any.
 * "Pending" devices have enrolled and wait for their first contact.
 */
export function DevicesPage() {
  const [params, setParams] = useSearchParams();
  const filter: DeviceFilter = {
    search: params.get('search') ?? undefined,
    state: (params.get('state') as DeviceState | null) ?? undefined,
    connection: (params.get('connection') as Connection | null) ?? undefined,
    os: (params.get('os') as Os | null) ?? undefined,
    groupId: params.get('groupId') ?? undefined,
    sort: params.get('sort') === 'lastSeen' ? 'lastSeen' : 'name',
  };
  const key = JSON.stringify(filter);
  const [cursors, setCursors] = useState<(string | undefined)[]>([undefined]);
  const cursor = cursors[cursors.length - 1];
  const [search, setSearch] = useState(filter.search ?? '');

  useEffect(() => setCursors([undefined]), [key]);

  const groups = useLoad((signal) => api.groups(undefined, signal), []);
  const page = useLoad((signal) => api.devices({ ...filter, cursor, limit: PAGE_SIZE }, signal), [key, cursor]);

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

  const filtered = !!(filter.search || filter.state || filter.connection || filter.os || filter.groupId);
  const groupName = groups.data?.items.find((g) => g.id === filter.groupId)?.name;

  return (
    <section aria-labelledby="devices-title">
      <PageHeader>
        <div>
          <h1 id="devices-title">Devices</h1>
          <p className="text-muted-foreground">Devices of your organization. Connection state is computed by the server.</p>
        </div>
      </PageHeader>

      <div className="mb-4 flex flex-wrap items-center gap-2 rounded-xl border bg-card/60 p-2 shadow-xs [&>label]:mb-0" role="search">
        <form onSubmit={onSearch} className="flex gap-1.5">
          <label className="sr-only" htmlFor="device-search">
            Search devices by name
          </label>
          <Input
            className="w-60"
            id="device-search"
            type="search"
            placeholder="Search by name"
            maxLength={100}
            value={search}
            onChange={(e) => setSearch(e.target.value)}
          />
          <Button variant="outline" type="submit">
            Search
          </Button>
        </form>
        <Select label="State" value={filter.state ?? ''} onChange={(v) => update('state', v)}
          options={[['', 'All states'], ['pending', 'Pending'], ['active', 'Active'], ['revoked', 'Revoked'], ['retired', 'Retired']]} />
        <Select label="Connection" value={filter.connection ?? ''} onChange={(v) => update('connection', v)}
          options={[['', 'Any connection'], ['online', 'Online'], ['offline', 'Offline'], ['never_connected', 'Never connected']]} />
        <Select label="Operating system" value={filter.os ?? ''} onChange={(v) => update('os', v)}
          options={[['', 'Any system'], ['linux', 'Linux'], ['windows', 'Windows'], ['macos', 'macOS']]} />
        <Select label="Group" value={filter.groupId ?? ''} onChange={(v) => update('groupId', v)}
          options={[['', 'Any group'], ...(groups.data?.items ?? []).map((g) => [g.id, g.name] as [string, string])]} />
        <Select label="Sort" value={filter.sort ?? 'name'} onChange={(v) => update('sort', v === 'name' ? '' : v)}
          options={[['name', 'Name (A–Z)'], ['lastSeen', 'Last seen (newest)']]} />
        <Button variant="ghost" aria-pressed={filter.state === 'pending'}
          onClick={() => update('state', filter.state === 'pending' ? '' : 'pending')}>
          Pending enrollment
        </Button>
        {filtered && (
          <Button variant="ghost"
           
           
            onClick={() => {
              setSearch('');
              setParams(filter.sort === 'lastSeen' ? { sort: 'lastSeen' } : {});
            }}>
            Clear filters
          </Button>
        )}
      </div>
      {filter.state === 'pending' && (
        <Alert as="p" role="note">
          Pending devices have enrolled with a token and wait for their first contact. A device becomes active with
          its first heartbeat, which the server does not accept yet (D-157): until then every enrolled device stays
          pending.
        </Alert>
      )}
      {filter.groupId && (
        <p className="text-muted-foreground">Showing members of group <strong>{groupName ?? filter.groupId}</strong>.</p>
      )}

      {page.loading && !page.data ? (
        <Loading label="Loading devices" />
      ) : page.error ? (
        <ErrorState message={describeError(page.error)} onRetry={page.reload} />
      ) : page.data && page.data.items.length === 0 ? (
        filter.state === 'pending' && !filter.search && !filter.connection && !filter.os && !filter.groupId ? (
          <EmptyState title="No pending devices">
            A device appears here as pending when an agent enrolls it with one of your enrollment tokens.
          </EmptyState>
        ) : filtered ? (
          <EmptyState title="No device matches these filters">Change or clear the filters.</EmptyState>
        ) : (
          <EmptyState title="No devices yet">
            Devices appear here after an agent enrolls them with an enrollment token. Create tokens on the
            Enrollment tokens page.
          </EmptyState>
        )
      ) : page.data ? (
        <>
          <Table aria-busy={page.loading}>
            <TableHeader>
              <TableRow>
                <TableHead scope="col">Name</TableHead>
                <TableHead scope="col">State</TableHead>
                <TableHead scope="col">Connection</TableHead>
                <TableHead scope="col">Operating system</TableHead>
                <TableHead scope="col">Last seen</TableHead>
                <TableHead scope="col">Agent</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {page.data.items.map((d) => (
                <TableRow key={d.id}>
                  <TableCell>
                    <Link to={`/devices/${d.id}`}>{d.name}</Link>
                  </TableCell>
                  <TableCell><StateBadge state={d.state} /></TableCell>
                  <TableCell><ConnectionBadge connection={d.connection} stale={d.stale} /></TableCell>
                  <TableCell>{osLabel(d.os)}</TableCell>
                  <TableCell title={dateTime(d.lastSeen)}>{ago(d.lastSeen, page.data?.serverTime)}</TableCell>
                  <TableCell>{d.agentVersion ?? <span className="text-muted-foreground">Not reported</span>}</TableCell>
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
