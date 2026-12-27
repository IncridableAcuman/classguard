import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { renderAt } from '../test/render';
import { fakeServer, me, READ_ONLY } from '../test/server';

const OFF = { enabled: false, atStart: true, atEnd: true, warningMinutes: 0, sound: 'chime', devices: [], revision: 0, changedAt: null, changedByName: null };
const PC = { id: 'd-1', name: 'TEACHER-203', os: 'windows', connection: 'online', stale: false, lastSeen: null, state: 'active', agentVersion: '1.0', room: { id: 'r-1', name: '203', branchId: 'b-1', branchName: 'Main' } };

describe('Smart bell (D-275)', () => {
  it('turns the bell on with a warning, a sound and a chosen computer', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/bell-settings': { status: 200, body: OFF },
      'GET /api/v1/devices': { status: 200, body: { items: [PC], nextCursor: null } },
      'PUT /api/v1/bell-settings': { status: 200, body: { ...OFF, enabled: true, warningMinutes: 5, sound: 'bell', revision: 1,
        devices: [{ id: 'd-1', name: 'TEACHER-203', roomId: 'r-1', roomName: '203' }], changedAt: '2026-12-27T10:00:00Z', changedByName: 'Aziza' } },
    });
    renderAt('/smart-bell');
    expect(await screen.findByTestId('bell-no-devices')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('checkbox', { name: 'Ring the bell by the timetable' }));
    await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Warning before the end' }), '5');
    await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Sound' }), 'bell');
    await userEvent.type(screen.getByRole('textbox', { name: 'Find a computer' }), 'TEACH');
    await userEvent.click(screen.getByRole('button', { name: 'Find' }));
    await userEvent.click(await screen.findByRole('button', { name: 'Add TEACHER-203' }));
    expect(screen.getByTestId('bell-devices')).toHaveTextContent('TEACHER-203 · 203');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(server.callsTo('PUT /api/v1/bell-settings').at(0)?.body).toEqual({
      enabled: true, atStart: true, atEnd: true, warningMinutes: 5, sound: 'bell', deviceIds: ['d-1'], revision: 0 }));
    expect(await screen.findByText(/Changed .* by Aziza/)).toBeInTheDocument();
  });

  it('shows the bell read-only without policy.manage and warns about a computer outside rooms', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me(READ_ONLY, 'auditor') },
      'GET /api/v1/bell-settings': { status: 200, body: { ...OFF, enabled: true, devices: [{ id: 'd-2', name: 'HALL', roomId: null, roomName: null }] } },
    });
    renderAt('/smart-bell');
    expect(await screen.findByTestId('bell-devices')).toHaveTextContent('HALL · not in a room, so it has no timetable');
    expect(screen.getByRole('checkbox', { name: 'Ring the bell by the timetable' })).toBeDisabled();
    expect(screen.queryByRole('button', { name: 'Save' })).toBeNull();
    expect(screen.queryByRole('textbox', { name: 'Find a computer' })).toBeNull();
  });
});
