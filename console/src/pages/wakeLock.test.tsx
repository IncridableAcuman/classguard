import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { renderAt } from '../test/render';
import { device, error, fakeServer, IT_ADMIN, me, page } from '../test/server';

const monitoring = {
  status: 200,
  body: {
    serverTime: '2026-12-27T10:00:00Z',
    summary: { total: 2, connections: { online: 1, offline: 1, never_connected: 0 }, withIssues: 0, critical: 0, issues: {} },
    items: [],
  },
};

const pc1 = device({ id: 'd-1', name: 'Lab-PC-01' });
const pc2 = device({ id: 'd-2', name: 'Lab-PC-02', connection: 'offline' });

function serve(extra: Parameters<typeof fakeServer>[0] = {}) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
    'GET /api/v1/groups': page([]),
    'GET /api/v1/devices': page([pc1, pc2]),
    'GET /api/v1/monitoring': monitoring,
    ...extra,
  });
}

describe('wake and screen lock (map 11.12, 11.13; D-280)', () => {
  it('locks the selected screens with the chosen minutes and notice', async () => {
    const server = serve({
      'POST /api/v1/devices/d-1/tasks': { status: 201, body: { id: 't-1' } },
      'POST /api/v1/devices/d-2/tasks': { status: 201, body: { id: 't-2' } },
    });
    renderAt('/devices');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('checkbox', { name: 'Select all active computers on this page' }));
    await user.click(within(screen.getByTestId('bulk-actions')).getByRole('button', { name: 'Lock the screen' }));
    const dialog = await screen.findByRole('dialog');
    const minutes = within(dialog).getByLabelText('For how many minutes (1 to 240)');
    await user.clear(minutes);
    await user.type(minutes, '300');
    await user.click(within(dialog).getByRole('button', { name: 'Lock the screen' }));
    expect(await within(dialog).findByText('Choose 1 to 240 minutes.')).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/devices/d-1/tasks')).toHaveLength(0);
    await user.clear(minutes);
    await user.type(minutes, '30');
    await user.type(within(dialog).getByLabelText('Notice on the screen (optional)'), 'Doskaga qarang');
    await user.click(within(dialog).getByRole('button', { name: 'Lock the screen' }));
    await screen.findByText(/sent to 2 computers/);
    expect(server.callsTo('POST /api/v1/devices/d-1/tasks')[0]?.body).toEqual({
      kind: 'screen_lock', minutes: 30, message: 'Doskaga qarang',
    });
    expect(server.callsTo('POST /api/v1/devices/d-2/tasks')).toHaveLength(1);
  });

  it('turns on a computer and explains why one cannot be woken', async () => {
    const server = serve({
      'POST /api/v1/devices/d-2/tasks': error(409, 'no_relay'),
    });
    renderAt('/devices');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('checkbox', { name: 'Select Lab-PC-02' }));
    await user.click(within(screen.getByTestId('bulk-actions')).getByRole('button', { name: 'Turn on' }));
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).queryByTestId('lock-options')).not.toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Turn on' }));
    expect(await within(dialog).findByText(
      'Nothing was sent: Lab-PC-02 (No computer is on in the same network or room to send the signal. Turn on one computer there first.).',
    )).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/devices/d-2/tasks')[0]?.body).toEqual({ kind: 'wake' });
  });
});
