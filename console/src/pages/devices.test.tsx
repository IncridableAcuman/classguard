import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { renderAt } from '../test/render';
import { REFRESH_MS } from './DevicesPage';
import { device, error, fakeServer, group, IT_ADMIN, me, page } from '../test/server';

function base(devices: Parameters<typeof fakeServer>[0][string]) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me() },
    'GET /api/v1/groups': page([group({ id: 'g-1', name: 'Room 101' })]),
    'GET /api/v1/devices': devices,
  });
}

describe('device list', () => {
  it('shows the fields of the server, including its connection state', async () => {
    base(page([
      device(),
      device({ id: 'd-2', name: 'Lab-PC-02', connection: 'never_connected', lastSeen: null, state: 'pending', agentVersion: null, stale: true }),
    ]));
    renderAt('/devices');
    const rows = await screen.findAllByRole('row');
    expect(rows).toHaveLength(3);
    const first = within(rows[1]!);
    expect(first.getByRole('link', { name: 'Lab-PC-01' })).toHaveAttribute('href', '/devices/d-1');
    expect(first.getByText('Active')).toBeInTheDocument();
    expect(first.getByText('Online')).toBeInTheDocument();
    expect(first.getByText('Linux')).toBeInTheDocument();
    expect(first.getByText('1 min ago')).toBeInTheDocument();
    const second = within(rows[2]!);
    expect(second.getByText('Never connected')).toBeInTheDocument();
    expect(second.getByText('Stale')).toBeInTheDocument();
    expect(second.getByText('Never')).toBeInTheDocument();
    expect(second.getByText('Not reported')).toBeInTheDocument();
  });

  it('sends search, filters and sort to the server and keeps them in the address', async () => {
    const server = base(page([device()]));
    renderAt('/devices');
    const user = userEvent.setup();
    await screen.findByRole('link', { name: 'Lab-PC-01' });
    await user.type(screen.getByLabelText('Search devices by name'), 'lab');
    await user.click(screen.getByRole('button', { name: 'Search' }));
    await user.selectOptions(screen.getByLabelText('State'), 'active');
    await user.selectOptions(screen.getByLabelText('Connection'), 'offline');
    await user.selectOptions(screen.getByLabelText('Operating system'), 'windows');
    await user.selectOptions(screen.getByLabelText('Group'), 'g-1');
    await user.selectOptions(screen.getByLabelText('Sort'), 'lastSeen');
    await waitFor(() => {
      const last = server.callsTo('GET /api/v1/devices').at(-1)!;
      expect(Object.fromEntries(last.query)).toEqual({
        search: 'lab', state: 'active', connection: 'offline', os: 'windows', groupId: 'g-1', sort: 'lastSeen', limit: '50',
      });
    });
    expect(screen.getByTestId('location')).toHaveTextContent('sort=lastSeen');
    expect(screen.getByText(/Showing members of group/)).toHaveTextContent('Room 101');
  });

  it('takes a branch from the address, as the dashboard links do, and clears the room with a new branch (map 20.2)', async () => {
    const server = base(page([device()]));
    server.set('GET /api/v1/branches', { status: 200, body: { items: [
      { id: '11111111-1111-4111-8111-111111111111', name: 'North', revision: 1, rooms: [
        { id: '22222222-2222-4222-8222-222222222222', branchId: '11111111-1111-4111-8111-111111111111', name: 'N1', revision: 1 }] },
      { id: '33333333-3333-4333-8333-333333333333', name: 'South', revision: 1, rooms: [] },
    ] } });
    renderAt('/devices?roomId=22222222-2222-4222-8222-222222222222&state=active');
    await screen.findAllByRole('row');
    await waitFor(() => expect(server.callsTo('GET /api/v1/devices').at(-1)?.query.get('roomId'))
      .toBe('22222222-2222-4222-8222-222222222222'));
    await userEvent.selectOptions(await screen.findByLabelText('Branch'), 'South');
    await waitFor(() => expect(server.callsTo('GET /api/v1/devices').at(-1)?.query.get('branchId'))
      .toBe('33333333-3333-4333-8333-333333333333'));
    expect(server.callsTo('GET /api/v1/devices').at(-1)?.query.get('roomId')).toBeNull();
    expect(server.callsTo('GET /api/v1/devices').at(-1)?.query.get('state')).toBe('active');
  });

  it('pages forward with the cursor of the server and back again', async () => {
    const server = base((call) =>
      call.query.get('cursor') === 'c2'
        ? page([device({ id: 'd-9', name: 'Zeta-PC' })])
        : page([device()], 'c2'),
    );
    renderAt('/devices');
    const user = userEvent.setup();
    await screen.findByRole('link', { name: 'Lab-PC-01' });
    expect(screen.getByRole('button', { name: 'Previous' })).toBeDisabled();
    await user.click(screen.getByRole('button', { name: 'Next' }));
    expect(await screen.findByRole('link', { name: 'Zeta-PC' })).toBeInTheDocument();
    expect(screen.getByText('Page 2')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Next' })).toBeDisabled();
    await user.click(screen.getByRole('button', { name: 'Previous' }));
    expect(await screen.findByRole('link', { name: 'Lab-PC-01' })).toBeInTheDocument();
    expect(server.callsTo('GET /api/v1/devices').map((c) => c.query.get('cursor'))).toEqual([null, 'c2', null]);
  });

  it('explains the real empty state: devices come only from enrollment by an agent', async () => {
    base(page([]));
    renderAt('/devices');
    expect(await screen.findByText('No devices yet')).toBeInTheDocument();
    expect(screen.getByText(/after an agent enrolls them with an enrollment token/)).toBeInTheDocument();
    // The console never creates a device itself.
    expect(screen.queryByRole('button', { name: /^enrol/i })).not.toBeInTheDocument();
  });

  it('lists pending devices with one switch, explains them, and has its own empty state', async () => {
    const server = base(page([device({ id: 'p-1', name: 'New-PC', state: 'pending', connection: 'never_connected',
      lastSeen: null })]));
    renderAt('/devices');
    const user = userEvent.setup();
    const pending = await screen.findByRole('button', { name: 'Pending enrollment' });
    expect(pending).toHaveAttribute('aria-pressed', 'false');
    await user.click(pending);
    await waitFor(() => expect(server.callsTo('GET /api/v1/devices').at(-1)?.query.get('state')).toBe('pending'));
    expect(screen.getByRole('button', { name: 'Pending enrollment' })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.getByRole('note')).toHaveTextContent(/wait for their first contact/);
    expect(await screen.findByRole('link', { name: 'New-PC' })).toHaveAttribute('href', '/devices/p-1');
  });

  it('says when no device is pending', async () => {
    base(page([]));
    renderAt('/devices?state=pending');
    expect(await screen.findByText('No pending devices')).toBeInTheDocument();
  });

  it('has a different empty state for filters, with a way to clear them', async () => {
    const server = base(page([]));
    renderAt('/devices?state=retired');
    expect(await screen.findByText('No device matches these filters')).toBeInTheDocument();
    await userEvent.setup().click(screen.getByRole('button', { name: 'Clear filters' }));
    await waitFor(() => expect(server.callsTo('GET /api/v1/devices').at(-1)!.query.get('state')).toBeNull());
  });

  it('shows the error and loads again on retry', async () => {
    let fail = true;
    base(() => (fail ? error(503, 'overloaded') : page([device()])));
    renderAt('/devices');
    expect(await screen.findByText(/server is busy/)).toBeInTheDocument();
    fail = false;
    await userEvent.setup().click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByRole('link', { name: 'Lab-PC-01' })).toBeInTheDocument();
  });

  it('shows a loading state while the server answers', async () => {
    // The gate exists before the request: on a busy machine the loading text may show before the fake server
    // sees the request, and a release function set by the server would then still be a no-op.
    let release: () => void = () => {};
    const gate = new Promise<void>((resolve) => { release = resolve; });
    base(() => gate.then(() => page([device()])));
    renderAt('/devices');
    expect(await screen.findByText(/Loading devices/)).toBeInTheDocument();
    release();
    expect(await screen.findByRole('link', { name: 'Lab-PC-01' })).toBeInTheDocument();
  });
  it('reads the list again every 30 seconds while the page is open (FR-ADM-001/3)', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    try {
      const server = base(page([device()]));
      renderAt('/devices');
      await screen.findByText(device().name);
      const before = server.callsTo('GET /api/v1/devices').length;
      expect(REFRESH_MS).toBe(30_000);
      await vi.advanceTimersByTimeAsync(REFRESH_MS);
      await waitFor(() => expect(server.callsTo('GET /api/v1/devices').length).toBeGreaterThan(before));
    } finally {
      vi.useRealTimers();
    }
  });
  it('exports the filtered list as CSV for a user with data.export (FR-ADM-003)', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me([...IT_ADMIN, 'data.export']) },
      'GET /api/v1/groups': page([group({ id: 'g-1', name: 'Room 101' })]),
      'GET /api/v1/devices': page([device()]),
      'GET /api/v1/device-export': { status: 200, body: 'id,name' },
    });
    URL.createObjectURL = vi.fn(() => 'blob:x');
    URL.revokeObjectURL = vi.fn();
    renderAt('/devices?state=active&os=windows');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Export CSV' }));
    await waitFor(() => expect(server.callsTo('GET /api/v1/device-export')).toHaveLength(1));
    const query = server.callsTo('GET /api/v1/device-export')[0]!.query;
    expect([query.get('state'), query.get('os'), query.get('cursor')]).toEqual(['active', 'windows', null]);
  });

  it('offers no export without data.export', async () => {
    base(page([device()]));
    renderAt('/devices');
    await screen.findByText(device().name);
    expect(screen.queryByRole('button', { name: 'Export CSV' })).not.toBeInTheDocument();
  });

  it('filters by a tag of the server, shows tags on rows and keeps the tag in the address and the export (D-248)', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me([...IT_ADMIN, 'data.export']) },
      'GET /api/v1/groups': page([]),
      'GET /api/v1/device-tags': { status: 200, body: { items: [{ tag: 'Physics', devices: 2 }, { tag: 'Projector', devices: 1 }] } },
      'GET /api/v1/devices': page([device({ tags: ['Physics', 'Upstairs'] })]),
      'GET /api/v1/device-export': { status: 200, body: 'id,name' },
    });
    URL.createObjectURL = vi.fn(() => 'blob:x');
    URL.revokeObjectURL = vi.fn();
    renderAt('/devices');
    const user = userEvent.setup();
    const tags = await screen.findByRole('list', { name: 'Tags' });
    expect(within(tags).getAllByRole('listitem').map((x) => x.textContent)).toEqual(['Physics', 'Upstairs']);
    await user.selectOptions(screen.getByLabelText('Tag'), 'Projector');
    await waitFor(() => expect(server.callsTo('GET /api/v1/devices').at(-1)!.query.get('tag')).toBe('Projector'));
    expect(screen.getByTestId('location')).toHaveTextContent('tag=Projector');
    // A tag on a row filters by it.
    await user.click(within(tags).getByRole('button', { name: 'Physics' }));
    await waitFor(() => expect(server.callsTo('GET /api/v1/devices').at(-1)!.query.get('tag')).toBe('Physics'));
    await user.click(screen.getByRole('button', { name: 'Export CSV' }));
    await waitFor(() => expect(server.callsTo('GET /api/v1/device-export')).toHaveLength(1));
    expect(server.callsTo('GET /api/v1/device-export')[0]!.query.get('tag')).toBe('Physics');
    await user.click(screen.getByRole('button', { name: 'Clear filters' }));
    await waitFor(() => expect(server.callsTo('GET /api/v1/devices').at(-1)!.query.get('tag')).toBeNull());
  });

  it('offers no tag filter when no reached device has a tag', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/groups': page([]),
      'GET /api/v1/device-tags': { status: 200, body: { items: [] } },
      'GET /api/v1/devices': page([device()]),
    });
    renderAt('/devices');
    await screen.findByRole('link', { name: 'Lab-PC-01' });
    expect(screen.queryByLabelText('Tag')).not.toBeInTheDocument();
    expect(screen.queryByRole('list', { name: 'Tags' })).not.toBeInTheDocument();
  });
});
