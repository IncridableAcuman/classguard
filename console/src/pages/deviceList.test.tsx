import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { renderAt } from '../test/render';
import { device, error, fakeServer, IT_ADMIN, me, page, READ_ONLY } from '../test/server';

const monitoring = {
  status: 200,
  body: {
    serverTime: '2026-12-27T10:00:00Z',
    summary: { total: 11, connections: { online: 7, offline: 3, never_connected: 1 }, withIssues: 0, critical: 0, issues: {} },
    items: [],
  },
};

const pc1 = device({
  id: 'd-1', name: 'Lab-PC-01', addresses: ['192.168.1.21'],
  room: { id: 'r-1', name: 'IT2 - Dasturlash', branchId: 'b-1', branchName: 'Markaz' },
  session: { account: 'LAB-PC-01\\student', administrator: false },
});
const pc2 = device({
  id: 'd-2', name: 'Lab-PC-02', room: null, session: { account: 'LAB-PC-02\\admin', administrator: true },
});
const pending = device({ id: 'd-3', name: 'Lab-PC-03', state: 'pending', connection: 'never_connected', lastSeen: null });

function serve(permissions = IT_ADMIN, extra: Parameters<typeof fakeServer>[0] = {}) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(permissions) },
    'GET /api/v1/groups': page([]),
    'GET /api/v1/devices': page([pc1, pc2, pending]),
    'GET /api/v1/monitoring': monitoring,
    ...extra,
  });
}

describe('device list compared with Guardo (map 5.17, D-273)', () => {
  it('shows room, signed-in account, IP addresses and how many computers are online', async () => {
    serve();
    renderAt('/devices');
    const rows = await screen.findAllByRole('row');
    const first = within(rows[1]!);
    expect(first.getByRole('link', { name: 'IT2 - Dasturlash' })).toHaveAttribute('href', '/rooms/r-1');
    expect(first.getByText('· Markaz')).toBeInTheDocument();
    expect(first.getByText('LAB-PC-01\\student')).toBeInTheDocument();
    expect(first.getByTestId('device-addresses')).toHaveTextContent('192.168.1.21');
    const second = within(rows[2]!);
    expect(second.getByText('Administrator')).toBeInTheDocument();
    expect(await screen.findByTestId('device-counts')).toHaveTextContent('11 computers, 7 online now');
    expect(screen.getByPlaceholderText('Name, signed-in account or IP address')).toBeInTheDocument();
  });

  it('sends lock to the selected active computers only, one task each', async () => {
    const server = serve(IT_ADMIN, {
      'POST /api/v1/devices/d-1/tasks': { status: 201, body: { id: 't-1' } },
      'POST /api/v1/devices/d-2/tasks': { status: 201, body: { id: 't-2' } },
    });
    renderAt('/devices');
    const user = userEvent.setup();
    const bar = await screen.findByTestId('bulk-actions');
    expect(within(bar).getByRole('button', { name: 'Lock' })).toBeDisabled();
    expect(screen.getByRole('checkbox', { name: 'Select Lab-PC-03' })).toBeDisabled();
    await user.click(screen.getByRole('checkbox', { name: 'Select all active computers on this page' }));
    expect(within(bar).getByText('2 selected')).toBeInTheDocument();
    await user.click(within(bar).getByRole('button', { name: 'Lock' }));
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: 'Lock' }));
    expect(await screen.findByText('Lock sent to 2 computers.')).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/devices/d-1/tasks')[0]?.body).toEqual({ kind: 'lock' });
    expect(server.callsTo('POST /api/v1/devices/d-2/tasks')).toHaveLength(1);
    expect(server.callsTo('POST /api/v1/devices/d-3/tasks')).toHaveLength(0);
  });

  it('names the computers that refused and still reports the others', async () => {
    serve(IT_ADMIN, {
      'POST /api/v1/devices/d-1/tasks': { status: 201, body: { id: 't-1' } },
      'POST /api/v1/devices/d-2/tasks': error(409, 'state_conflict'),
    });
    renderAt('/devices');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('checkbox', { name: 'Select Lab-PC-01' }));
    await user.click(screen.getByRole('checkbox', { name: 'Select Lab-PC-02' }));
    await user.click(within(screen.getByTestId('bulk-actions')).getByRole('button', { name: 'Restart' }));
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: 'Restart' }));
    expect(await screen.findByText('Restart sent to 1 computers; not sent to Lab-PC-02 (The current state does not permit this action.).')).toBeInTheDocument();
  });

  it('offers no selection to a reader without device.manage', async () => {
    serve(READ_ONLY);
    renderAt('/devices');
    await screen.findAllByRole('row');
    await waitFor(() => expect(screen.queryByTestId('bulk-actions')).not.toBeInTheDocument());
    expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
  });
});
