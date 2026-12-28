import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { renderAt } from '../test/render';
import { details, fakeServer, IT_ADMIN, me } from '../test/server';

function serve(metrics: object, history: object = { disks: [] }) {
  return fakeServer({
    'GET /api/v1/devices/d-1/disk-history': { status: 200, body: history },
    'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
    'GET /api/v1/devices/d-1': { status: 200, body: details({ state: 'active' }) },
    'GET /api/v1/devices/d-1/events': { status: 200, body: { items: [], nextCursor: null, serverTime: '2026-12-24T10:00:00Z' } },
    'GET /api/v1/audit-events': { status: 200, body: { items: [], nextCursor: null, serverTime: '2026-12-24T10:00:00Z' } },
    'GET /api/v1/groups': { status: 200, body: { items: [], nextCursor: null, serverTime: '2026-12-24T10:00:00Z' } },
    'GET /api/v1/devices/d-1/inventory': { status: 200, body: { inventory: null } },
    'GET /api/v1/devices/d-1/software': { status: 200, body: { software: null } },
    'GET /api/v1/unwanted-software': { status: 200, body: { items: [] } },
    'GET /api/v1/devices/d-1/effective-rules': { status: 200, body: { checksum: 'c'.repeat(64), keyId: null, signed: false, content: { room: null, timeZone: 'Asia/Tashkent', outsideLessons: null, lessons: [], ruleSets: {} } } },
    'GET /api/v1/devices/d-1/metrics': { status: 200, body: metrics },
  });
}

describe('disk and battery health (map 10.9, D-271)', () => {
  it('shows each disk and the battery with the problems they raise', async () => {
    serve({
      range: '24h', latest: null, points: [],
      issues: [{ kind: 'disk_health', level: 'critical' }, { kind: 'battery_worn', level: 'warning' }],
      health: {
        readAt: '2026-12-24T09:00:00Z',
        battery: { chargePercent: 81, healthPercent: 42, cycles: 512, onPower: true },
        disks: [
          { name: 'disk 0', model: 'KINGSTON SA400', status: 'ok', temperatureC: 38, wearPercent: 7, powerOnHours: 5120 },
          { name: 'disk 1', model: null, status: 'failing', temperatureC: null, wearPercent: null, powerOnHours: null },
        ],
      },
    });
    renderAt('/devices/d-1');
    const block = await screen.findByTestId('device-hardware-health');
    expect(block).toHaveTextContent('KINGSTON SA400: Healthy · 38 °C · 7 % of rated life used');
    expect(block).toHaveTextContent('disk 1: Failing');
    expect(screen.getByTestId('battery-health')).toHaveTextContent(
      'Battery: 81 % charged · on mains power · holds 42 % of its design capacity · 512 charge cycles');
    expect(screen.getByTestId('device-issues')).toHaveTextContent('A disk reports a problem (SMART)');
    expect(screen.getByTestId('device-issues')).toHaveTextContent('Battery below half of its design capacity');
  });

  it('draws the wear and temperature history of each disk (map 23.2)', async () => {
    const server = serve({
      range: '24h', latest: null, points: [], issues: [],
      health: { readAt: '2026-12-24T09:00:00Z', battery: null,
        disks: [{ name: 'disk 0', model: null, status: 'ok', temperatureC: 38, wearPercent: 61, powerOnHours: 9000 }] },
    }, { disks: [{ name: 'disk 0', days: [
      { day: '2026-11-24', status: 'ok', temperatureC: 36, wearPercent: 51, powerOnHours: 8300 },
      { day: '2026-12-24', status: 'ok', temperatureC: 38, wearPercent: 61, powerOnHours: 9000 },
    ] }] });
    renderAt('/devices/d-1');
    expect(await screen.findByRole('img', { name: 'Disk disk 0: wear and temperature' })).toBeInTheDocument();
    expect(server.callsTo('GET /api/v1/devices/d-1/disk-history').at(0)?.query.get('days')).toBe('90');
  });

  it('shows nothing extra before the first reading', async () => {
    serve({ range: '24h', latest: null, issues: [], points: [], health: null });
    renderAt('/devices/d-1');
    await screen.findByTestId('metrics-none');
    expect(screen.queryByTestId('device-hardware-health')).toBeNull();
  });
});
