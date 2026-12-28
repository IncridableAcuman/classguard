import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { renderAt } from '../test/render';
import { fakeServer, me, READ_ONLY } from '../test/server';

const LIMITS = { co2Warning: 1000, co2Critical: 1500, temperatureMin: 18, temperatureMax: 26, humidityMin: 30, humidityMax: 60, revision: 0, changedAt: null, changedByName: null };
const ROOM = {
  roomId: 'r-203', roomName: '203', branchId: 'b-1', branchName: 'Main', capacity: 30, people: 24, occupancy: 80,
  peopleAt: '2026-12-27T08:30:00Z', entriesToday: 25, exitsToday: 3, temperature: 23, humidity: 45.5, co2: 1650, light: 320,
  environmentAt: '2026-12-27T08:30:00Z', warnings: [{ kind: 'co2_high', level: 'critical' }], events: [], sensors: 2,
  lastSeenAt: '2026-12-27T08:30:00Z',
};

describe('Smart classroom (D-277, D-276)', () => {
  it('shows each room with people, occupancy, environment and warnings, and sets the capacity', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/room-conditions': { status: 200, body: { items: [ROOM], limits: LIMITS } },
      'PUT /api/v1/room-conditions/r-203/capacity': { status: 204, body: undefined },
    });
    renderAt('/smart-classroom');
    const card = await screen.findByTestId('room-r-203');
    expect(within(card).getByTestId('room-values')).toHaveTextContent('24 of 30 (80 %)');
    expect(within(card).getByTestId('room-values')).toHaveTextContent('25 in, 3 out');
    expect(within(card).getByTestId('room-values')).toHaveTextContent('23 °C');
    expect(within(card).getByTestId('room-values')).toHaveTextContent('1,650 ppm (limit 1,000)');
    expect(within(card).getByTestId('room-warnings')).toHaveTextContent('CO2 above the limit, air the room');
    await userEvent.click(within(card).getByRole('button', { name: 'Set the capacity of 203' }));
    const input = within(card).getByRole('textbox', { name: 'People the room is meant for' });
    await userEvent.clear(input);
    await userEvent.type(input, '32');
    await userEvent.click(within(card).getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(server.callsTo('PUT /api/v1/room-conditions/r-203/capacity').at(0)?.body).toEqual({ capacity: 32 }));
  });

  it('lists room alerts and lets an administrator change the limits (D-283)', async () => {
    const alert = { id: 'a-1', roomId: 'r-203', roomName: '203', branchName: 'Main', kind: 'co2_high', level: 'critical',
      openedAt: '2026-12-28T08:00:00Z', seenAt: '2026-12-28T08:30:00Z', closedAt: null };
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/room-conditions': { status: 200, body: { items: [ROOM], limits: LIMITS } },
      'GET /api/v1/room-alerts': (call) => ({ status: 200, body: { items: call.query.get('state') === 'open' ? [alert] : [] } }),
      'PUT /api/v1/room-alert-limits': { status: 200, body: { ...LIMITS, co2Warning: 1200, revision: 1 } },
    });
    renderAt('/smart-classroom');
    const alerts = await screen.findByTestId('room-alerts');
    expect(await within(alerts).findByText('203')).toBeInTheDocument();
    expect(alerts).toHaveTextContent('CO2 above the limit, air the room');
    await userEvent.click(within(alerts).getByRole('button', { name: 'Closed in 7 days' }));
    expect(await within(alerts).findByTestId('room-alerts-none')).toHaveTextContent('No room alert closed in the last 7 days.');

    const input = screen.getByRole('textbox', { name: 'CO2 warning above (ppm)' });
    await userEvent.clear(input);
    await userEvent.type(input, '1200');
    await userEvent.click(screen.getByRole('button', { name: 'Save limits' }));
    await waitFor(() => expect(server.callsTo('PUT /api/v1/room-alert-limits').at(0)?.body).toEqual({
      co2Warning: 1200, co2Critical: 1500, temperatureMin: 18, temperatureMax: 26, humidityMin: 30, humidityMax: 60, revision: 0,
    }));
  });

  it('draws entries and exits per day and filters by room (map 22.4)', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/room-conditions': { status: 200, body: { items: [ROOM, { ...ROOM, roomId: 'r-204', roomName: '204' }], limits: LIMITS } },
      'GET /api/v1/room-counts': (call) => ({ status: 200, body: {
        from: '2026-12-27', to: '2026-12-28',
        byDay: [{ day: '2026-12-27', entries: 4, exits: 3 }, { day: '2026-12-28', entries: call.query.get('roomId') ? 7 : 12, exits: 2 }],
        byRoom: [{ roomId: 'r-203', roomName: '203', branchName: 'Main', entries: 9, exits: 3 }, { roomId: 'r-204', roomName: '204', branchName: 'Main', entries: 7, exits: 2 }],
      } }),
    });
    renderAt('/smart-classroom');
    const section = await screen.findByTestId('room-counts');
    expect(await within(section).findByTestId('room-counts-rooms')).toHaveTextContent('203: 9 in, 3 out');
    expect(within(section).getByRole('img', { name: 'Entries and exits per day' })).toBeInTheDocument();
    await userEvent.click(within(section).getByRole('button', { name: '7 days' }));
    await userEvent.selectOptions(within(section).getByRole('combobox', { name: 'Room' }), 'r-204');
    await waitFor(() => {
      const last = server.callsTo('GET /api/v1/room-counts').at(-1);
      expect(last?.query.get('days')).toBe('7');
      expect(last?.query.get('roomId')).toBe('r-204');
    });
  });

  it('says honestly when no room has a device and hides capacity for readers', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me(READ_ONLY, 'auditor') },
      'GET /api/v1/room-conditions': { status: 200, body: { items: [], limits: LIMITS } },
    });
    renderAt('/smart-classroom');
    expect(await screen.findByTestId('rooms-none')).toBeInTheDocument();
    expect(screen.getByRole('textbox', { name: 'CO2 warning above (ppm)' })).toBeDisabled();
    expect(screen.queryByRole('button', { name: 'Save limits' })).not.toBeInTheDocument();
  });

  it('adds a device and shows its key once, then revokes it', async () => {
    const created = { id: 's-1', roomId: 'r-203', roomName: '203', name: 'Door counter', kind: 'people_counter', prefix: 'cgr_abcdef',
      createdAt: '2026-12-27T08:00:00Z', createdByName: 'Admin', lastSeenAt: null, revokedAt: null };
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/room-sensors': { status: 200, body: { items: [created] } },
      'GET /api/v1/branches': { status: 200, body: { items: [{ id: 'b-1', name: 'Main', revision: 1, rooms: [{ id: 'r-203', branchId: 'b-1', name: '203', deviceCount: 0, revision: 1 }] }] } },
      'POST /api/v1/room-sensors': { status: 201, body: { ...created, key: 'cgr_' + 'k'.repeat(43) } },
      'DELETE /api/v1/room-sensors/s-1': { status: 204, body: undefined },
    });
    renderAt('/room-sensors');
    await screen.findByText('Door counter');
    await userEvent.click(screen.getByRole('button', { name: 'Add device' }));
    await userEvent.selectOptions(await screen.findByRole('combobox', { name: 'Room' }), 'r-203');
    await userEvent.type(screen.getByRole('textbox', { name: 'Name' }), 'Door counter');
    expect(screen.getByText('This kind sends: people now, entries and exits.')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Add' }));
    expect(await screen.findByTestId('sensor-key')).toHaveTextContent('cgr_kkkk');
    expect(server.callsTo('POST /api/v1/room-sensors').at(0)?.body).toEqual({ roomId: 'r-203', name: 'Door counter', kind: 'people_counter' });
    await userEvent.click(screen.getByRole('button', { name: 'Done' }));
    await userEvent.click(screen.getByRole('button', { name: 'Revoke the key of Door counter' }));
    await waitFor(() => expect(server.callsTo('DELETE /api/v1/room-sensors/s-1')).toHaveLength(1));
  });
});
