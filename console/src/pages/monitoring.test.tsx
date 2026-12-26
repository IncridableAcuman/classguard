import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { renderAt } from '../test/render';
import { details, error, fakeServer, IT_ADMIN, me } from '../test/server';
import type { Monitoring, WatchedDevice } from '../api/types';

const latest = {
  receivedAt: '2026-12-24T09:55:00Z', uptimeSeconds: 7200, agentUptimeSeconds: 3600, rulesFailing: false, cpuAvg: 12,
  memoryUsedBytes: 4 * 1024 ** 3, memoryTotalBytes: 8 * 1024 ** 3, diskUsedBytes: 96, diskTotalBytes: 100,
};

function watched(overrides: Partial<WatchedDevice>): WatchedDevice {
  return {
    id: 'd-1', name: 'Lab-PC-01', os: 'windows', state: 'active', connection: 'online', lastSeen: '2026-12-24T09:59:00Z',
    agentVersion: '1.0', room: { id: 'r-1', name: 'Room 101' }, branch: { id: 'b-1', name: 'Main' }, latest,
    issues: [], ...overrides,
  };
}

function monitoring(items: WatchedDevice[]): { status: number; body: Monitoring } {
  return {
    status: 200,
    body: {
      serverTime: '2026-12-24T10:00:00Z',
      summary: {
        total: items.length,
        connections: {
          online: items.filter((d) => d.connection === 'online').length,
          offline: items.filter((d) => d.connection === 'offline').length,
          never_connected: items.filter((d) => d.connection === 'never_connected').length,
        },
        withIssues: items.filter((d) => d.issues.length > 0).length,
        critical: items.filter((d) => d.issues.some((i) => i.level === 'critical')).length,
        issues: {},
      },
      items,
    },
  };
}

const ITEMS = [
  watched({ id: 'd-1', issues: [{ kind: 'disk_low', level: 'critical' }] }),
  watched({ id: 'd-2', name: 'Lab-PC-02', connection: 'offline', lastSeen: '2026-12-22T10:00:00Z', latest: null,
    room: { id: 'r-2', name: 'Room 202' }, issues: [{ kind: 'offline_long', level: 'warning' }] }),
  watched({ id: 'd-3', name: 'Lab-PC-03' }),
];

describe('monitoring', () => {
  it('counts connections, lists computers with problems first and can show all', async () => {
    fakeServer({ 'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) }, 'GET /api/v1/monitoring': monitoring(ITEMS) });
    renderAt('/monitoring');
    expect(await screen.findByRole('heading', { name: 'Monitoring', level: 1 })).toBeInTheDocument();
    expect(await screen.findByTestId('summary-online')).toHaveTextContent('2');
    expect(screen.getByTestId('summary-offline')).toHaveTextContent('1');
    expect(screen.getByTestId('summary-problems')).toHaveTextContent('2');
    expect(screen.getByTestId('summary-critical')).toHaveTextContent('1');
    const rows = screen.getAllByTestId(/^watched-/);
    expect(rows.map((r) => r.dataset.testid)).toEqual(['watched-d-1', 'watched-d-2']);
    expect(rows[0]).toHaveTextContent('Critical: System disk almost full');
    expect(rows[0]).toHaveTextContent('96%');
    expect(rows[1]).toHaveTextContent('Warning: Offline for more than 24 hours');
    await userEvent.click(screen.getByLabelText('Only computers with problems'));
    expect(screen.getAllByTestId(/^watched-/)).toHaveLength(3);
  });

  it('filters by branch and room on the server', async () => {
    const server = fakeServer({ 'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) }, 'GET /api/v1/monitoring': monitoring(ITEMS) });
    renderAt('/monitoring');
    const room = await screen.findByLabelText('Room');
    await within(room).findByRole('option', { name: 'Room 202' });
    await userEvent.selectOptions(screen.getByLabelText('Branch'), 'b-1');
    await userEvent.selectOptions(room, 'r-2');
    await waitFor(() => expect(server.callsTo('GET /api/v1/monitoring').at(-1)?.query.get('roomId')).toBe('r-2'));
    expect(server.callsTo('GET /api/v1/monitoring').at(-1)?.query.get('branchId')).toBe('b-1');
  });

  it('shows an error with retry', async () => {
    fakeServer({ 'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) }, 'GET /api/v1/monitoring': error(503, 'unavailable') });
    renderAt('/monitoring');
    expect(await screen.findByRole('alert')).toHaveTextContent('Could not load');
  });
});

describe('device metrics', () => {
  function serve(metrics: Parameters<typeof fakeServer>[0][string]) {
    return fakeServer({
      'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
      'GET /api/v1/devices/d-1': { status: 200, body: details({ state: 'active' }) },
      'GET /api/v1/devices/d-1/events': { status: 200, body: { items: [], nextCursor: null, serverTime: '2026-12-24T10:00:00Z' } },
      'GET /api/v1/audit-events': { status: 200, body: { items: [], nextCursor: null, serverTime: '2026-12-24T10:00:00Z' } },
      'GET /api/v1/groups': { status: 200, body: { items: [], nextCursor: null, serverTime: '2026-12-24T10:00:00Z' } },
      'GET /api/v1/devices/d-1/inventory': { status: 200, body: { inventory: null } },
      'GET /api/v1/devices/d-1/software': { status: 200, body: { software: null } },
      'GET /api/v1/unwanted-software': { status: 200, body: { items: [] } },
      'GET /api/v1/devices/d-1/effective-rules': { status: 200, body: { checksum: 'c'.repeat(64), keyId: null, signed: false, content: { room: null, timeZone: 'Asia/Tashkent', outsideLessons: null, lessons: [], ruleSets: {} } } },
      'GET /api/v1/devices/d-1/metrics': metrics,
    });
  }

  const point = (at: string, cpu: number) => ({
    at, cpuAvg: cpu, cpuMax: cpu + 5, memoryUsedBytes: 4, memoryTotalBytes: 8, diskUsedBytes: 50, diskTotalBytes: 100,
    netSentBytes: 1024, netReceivedBytes: 2048,
  });

  it('shows the latest values, problems, charts with a table view and switches the period', async () => {
    const server = serve((call) => ({
      status: 200,
      body: {
        range: call.query.get('range'), latest, issues: [{ kind: 'cpu_high', level: 'warning' }],
        points: [point('2026-12-24T09:50:00Z', 40), point('2026-12-24T09:55:00Z', 95)],
      },
    }));
    renderAt('/devices/d-1');
    const facts = await screen.findByTestId('metrics-latest');
    expect(facts).toHaveTextContent('4.0 GB of 8.0 GB');
    expect(facts).toHaveTextContent('2 h 0 min');
    expect(screen.getByTestId('device-issues')).toHaveTextContent('Warning: Processor above 90% for 15 minutes');
    expect(screen.getByRole('img', { name: 'Processor, 24 hours' })).toBeInTheDocument();
    const network = screen.getByRole('img', { name: 'Network per 5 minutes, 24 hours' }).closest('figure')!;
    expect(within(network).getByLabelText('Legend')).toHaveTextContent('ReceivedSent');
    expect(within(network).getAllByText('2.0 KB').length).toBeGreaterThan(0);
    expect(server.callsTo('GET /api/v1/devices/d-1/metrics').at(0)?.query.get('range')).toBe('24h');
    await userEvent.click(screen.getByRole('button', { name: '90 days' }));
    await waitFor(() => expect(server.callsTo('GET /api/v1/devices/d-1/metrics').at(-1)?.query.get('range')).toBe('90d'));
    expect(await screen.findByRole('img', { name: 'Processor, 90 days' })).toBeInTheDocument();
  });

  it('says honestly when no metrics arrived yet', async () => {
    serve({ status: 200, body: { range: '24h', latest: null, issues: [], points: [] } });
    renderAt('/devices/d-1');
    expect(await screen.findByTestId('metrics-none')).toHaveTextContent(/every 5 minutes/);
    expect(screen.getByTestId('device-issues')).toHaveTextContent('No problems');
  });
});
