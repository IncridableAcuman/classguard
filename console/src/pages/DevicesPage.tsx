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
      <div className="page-head">
        <div>
          <h1 id="devices-title">Devices</h1>
          <p className="muted">Devices of your organization. Connection state is computed by the server.</p>
        </div>
      </div>

      <div className="toolbar" role="search">
        <form onSubmit={onSearch} className="search">
          <label className="sr-only" htmlFor="device-search">
            Search devices by name
          </label>
          <input
            id="device-search"
            type="search"
            placeholder="Search by name"
            maxLength={100}
            value={search}
            onChange={(e) => setSearch(e.target.value)}
          />
          <button type="submit" className="button">
            Search
          </button>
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
        <button type="button" className="button button-quiet" aria-pressed={filter.state === 'pending'}
          onClick={() => update('state', filter.state === 'pending' ? '' : 'pending')}>
          Pending enrollment
        </button>
        {filtered && (
          <button
            type="button"
            className="button button-quiet"
            onClick={() => {
              setSearch('');
              setParams(filter.sort === 'lastSeen' ? { sort: 'lastSeen' } : {});
            }}
          >
            Clear filters
          </button>
        )}
      </div>
      {filter.state === 'pending' && (
        <p className="notice" role="note">
          Pending devices have enrolled with a token and wait for their first contact. A device becomes active with
          its first heartbeat, which the server does not accept yet (D-157): until then every enrolled device stays
          pending.
        </p>
      )}
      {filter.groupId && (
        <p className="muted">Showing members of group <strong>{groupName ?? filter.groupId}</strong>.</p>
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
          <div className="table-wrap" aria-busy={page.loading}>
            <table className="table">
              <thead>
                <tr>
                  <th scope="col">Name</th>
                  <th scope="col">State</th>
                  <th scope="col">Connection</th>
                  <th scope="col">Operating system</th>
                  <th scope="col">Last seen</th>
                  <th scope="col">Agent</th>
                </tr>
              </thead>
              <tbody>
                {page.data.items.map((d) => (
                  <tr key={d.id}>
                    <td>
                      <Link to={`/devices/${d.id}`}>{d.name}</Link>
                    </td>
                    <td><StateBadge state={d.state} /></td>
                    <td><ConnectionBadge connection={d.connection} stale={d.stale} /></td>
                    <td>{osLabel(d.os)}</td>
                    <td title={dateTime(d.lastSeen)}>{ago(d.lastSeen, page.data?.serverTime)}</td>
                    <td>{d.agentVersion ?? <span className="muted">Not reported</span>}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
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
    <label className="inline-field">
      <span className="sr-only">{label}</span>
      <select aria-label={label} value={value} onChange={(e) => onChange(e.target.value)}>
        {options.map(([v, text]) => (
          <option key={v} value={v}>
            {text}
          </option>
        ))}
      </select>
    </label>
  );
}
