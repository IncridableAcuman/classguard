import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { DeviceTask } from '../api/deviceTasks';
import { renderAt } from '../test/render';
import { details, device, error, fakeServer, IT_ADMIN, me, page, READ_ONLY } from '../test/server';

const CATALOG = ['network_config', 'route_table', 'server_connection', 'disk_space', 'running_services', 'flush_dns', 'agent_log'];

function task(overrides: Partial<DeviceTask> = {}): DeviceTask {
  return {
    id: 't-1', deviceId: 'd-1', batchId: null, kind: 'lock', command: null, state: 'waiting',
    createdAt: '2026-12-26T10:00:00Z', createdBy: 'Aziza Admin', expiresAt: '2026-12-26T10:15:00Z',
    deliveredAt: null, finishedAt: null, message: null, output: null, ...overrides,
  };
}

function serve(items: DeviceTask[], permissions = IT_ADMIN, device = details(), extra: Parameters<typeof fakeServer>[0] = {}) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(permissions) },
    'GET /api/v1/devices/d-1': { status: 200, body: device },
    'GET /api/v1/devices/d-1/events': page([]),
    'GET /api/v1/audit-events': page([]),
    'GET /api/v1/groups': page([]),
    'GET /api/v1/devices/d-1/inventory': { status: 200, body: { inventory: null } },
    'GET /api/v1/devices/d-1/software': { status: 200, body: { software: null } },
    'GET /api/v1/unwanted-software': { status: 200, body: { items: [] } },
    'GET /api/v1/devices/d-1/effective-rules': { status: 200, body: { checksum: 'c'.repeat(64), keyId: null, signed: false, content: { room: null, timeZone: 'Asia/Tashkent', outsideLessons: null, lessons: [], ruleSets: {} } } },
    'GET /api/v1/devices/d-1/tasks': () => ({ status: 200, body: { items, catalog: CATALOG } }),
    ...extra,
  });
}

function section() {
  return screen.getByRole('heading', { name: 'Remote actions' }).closest('section')!;
}

describe('remote actions', () => {
  it('says that actions are signed, or that computers refuse them without a signing key (D-256)', async () => {
    serve([], IT_ADMIN, details(), {
      'GET /api/v1/devices/d-1/tasks': { status: 200, body: { items: [], catalog: CATALOG, signingKeyId: '0123456789abcdef' } },
    });
    renderAt('/devices/d-1');
    expect(await screen.findByTestId('remote-signed')).toHaveTextContent('signed by the server (key 0123456789abcdef)');
    expect(screen.queryByTestId('remote-unsigned')).not.toBeInTheDocument();
  });

  it('warns when the server signs no actions', async () => {
    serve([], READ_ONLY, details(), {
      'GET /api/v1/devices/d-1/tasks': { status: 200, body: { items: [], catalog: CATALOG, signingKeyId: null } },
    });
    renderAt('/devices/d-1');
    expect(await screen.findByTestId('remote-unsigned')).toHaveTextContent('computers refuse remote actions');
    expect(screen.queryByTestId('remote-signed')).not.toBeInTheDocument();
  });

  it('sends a restart after a confirmation that warns about unsaved work', async () => {
    const items: DeviceTask[] = [];
    const s = serve(items, IT_ADMIN, details(), {
      'POST /api/v1/devices/d-1/tasks': ({ body }) => {
        items.unshift(task({ id: 't-9', kind: (body as { kind: 'restart' }).kind }));
        return { status: 201, body: items[0] };
      },
    });
    renderAt('/devices/d-1');
    await screen.findByTestId('remote-empty');
    const user = userEvent.setup();
    await user.click(within(section()).getByRole('button', { name: 'Restart…' }));
    const dialog = await screen.findByRole('dialog');
    expect(dialog).toHaveTextContent('60 seconds');
    expect(dialog).toHaveTextContent('Unsaved work may be lost');
    await user.click(within(dialog).getByRole('button', { name: 'Restart' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(s.callsTo('POST /api/v1/devices/d-1/tasks')[0]?.body).toEqual({ kind: 'restart' });
    expect(await screen.findByTestId('task-t-9')).toHaveTextContent('Waiting for the agent');
  });

  it('runs only commands of the catalog and shows their output as text', async () => {
    const s = serve([
      task({ id: 't-2', kind: 'command', command: 'disk_space', state: 'succeeded', output: 'C:\\ 12 GB free <b>x</b>', finishedAt: '2026-12-26T10:01:00Z' }),
    ], IT_ADMIN, details(), {
      'POST /api/v1/devices/d-1/tasks': { status: 201, body: task({ kind: 'command', command: 'flush_dns' }) },
    });
    renderAt('/devices/d-1');
    const row = await screen.findByTestId('task-t-2');
    expect(row).toHaveTextContent('Disk space');
    expect(row).toHaveTextContent('Done');
    const user = userEvent.setup();
    await user.click(within(row).getByRole('button', { name: 'Show output' }));
    expect(screen.getByTestId('task-output').textContent).toBe('C:\\ 12 GB free <b>x</b>');

    const run = within(section()).getByRole('button', { name: 'Run…' });
    expect(run).toBeDisabled();
    // Map 6.14 (D-251): the agent's own log is one more read-only command.
    expect(within(within(section()).getByLabelText('Read-only command')).getByRole('option', { name: 'Agent log (last lines)' }))
      .toBeInTheDocument();
    await user.selectOptions(within(section()).getByLabelText('Read-only command'), 'flush_dns');
    await user.click(run);
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Clear the DNS cache' }));
    await waitFor(() => expect(s.callsTo('POST /api/v1/devices/d-1/tasks')).toHaveLength(1));
    expect(s.callsTo('POST /api/v1/devices/d-1/tasks')[0]?.body).toEqual({ kind: 'command', command: 'flush_dns' });
  });

  it('cancels a waiting action and shows a refusal without closing the dialog', async () => {
    const s = serve([task()], IT_ADMIN, details(), {
      'POST /api/v1/device-tasks/t-1/cancel': { status: 200, body: task({ state: 'cancelled' }) },
      'POST /api/v1/devices/d-1/tasks': error(409, 'device_not_active'),
    });
    renderAt('/devices/d-1');
    const row = await screen.findByTestId('task-t-1');
    const user = userEvent.setup();
    await user.click(within(row).getByRole('button', { name: 'Cancel' }));
    await waitFor(() => expect(s.callsTo('POST /api/v1/device-tasks/t-1/cancel')).toHaveLength(1));

    await user.click(within(section()).getByRole('button', { name: 'Lock…' }));
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Lock' }));
    expect(await within(screen.getByRole('dialog')).findByRole('alert')).toBeInTheDocument();
  });

  it('shows the history without buttons to a read-only user and no buttons for an inactive device', async () => {
    serve([task({ state: 'expired' })], READ_ONLY);
    renderAt('/devices/d-1');
    expect(await screen.findByTestId('task-t-1')).toHaveTextContent('Expired');
    expect(screen.queryByTestId('remote-buttons')).not.toBeInTheDocument();
    expect(within(screen.getByTestId('task-t-1')).queryByRole('button', { name: 'Cancel' })).not.toBeInTheDocument();
  });

  it('offers no actions for a device marked as a copy', async () => {
    serve([], IT_ADMIN, details({ suspectedCopy: true }));
    renderAt('/devices/d-1');
    expect(await screen.findByTestId('remote-inactive')).toBeInTheDocument();
    expect(screen.queryByTestId('remote-buttons')).not.toBeInTheDocument();
  });

  it('sends one power action to the whole room and reports skipped computers', async () => {
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
      'GET /api/v1/rooms/r-1': { status: 200, body: { id: 'r-1', branchId: 'b-1', name: 'Room 3', deviceCount: 2, revision: 1 } },
      'GET /api/v1/branches': { status: 200, body: { items: [{ id: 'b-1', name: 'Yangiariq', rooms: [], revision: 1 }] } },
      'GET /api/v1/site-rules': { status: 200, body: { items: [] } },
      'GET /api/v1/departments': { status: 200, body: { items: [] } },
      'GET /api/v1/rooms/r-1/timetable': { status: 200, body: { roomId: 'r-1', roomName: 'Room 3', timeZone: 'Asia/Tashkent', outsideLessons: null, lessons: [], revision: 0, now: { ruleSet: null, lesson: null, until: null } } },
      'GET /api/v1/rooms/r-1/enrollment-codes': { status: 200, body: { items: [], serverTime: '2026-12-26T10:00:00Z' } },
      'GET /api/v1/devices': page([device()]),
      'POST /api/v1/rooms/r-1/tasks': { status: 201, body: { items: [task()], skipped: 1 } },
    });
    renderAt('/rooms/r-1');
    const user = userEvent.setup();
    const buttons = await screen.findByTestId('room-remote-buttons');
    expect(within(buttons).queryByRole('button', { name: /Diagnose/ })).not.toBeInTheDocument();
    await user.click(within(buttons).getByRole('button', { name: 'Shut down all…' }));
    const dialog = await screen.findByRole('dialog');
    expect(dialog).toHaveTextContent('all computers of Room 3');
    await user.click(within(dialog).getByRole('button', { name: 'Shut down' }));
    expect(await screen.findByText('Shut down sent to 1 computers, 1 skipped.')).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/rooms/r-1/tasks')[0]?.body).toEqual({ kind: 'shutdown' });
  });
});
