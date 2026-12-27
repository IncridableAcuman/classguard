import { act, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { LiveDevice, Room } from '../api/types';
import { renderAt } from '../test/render';
import { device, fakeServer, IT_ADMIN, me, page } from '../test/server';

const room: Room = { id: 'r-1', branchId: 'b-1', name: 'Room 3', deviceCount: 2, revision: 1 };

function live(overrides: Partial<LiveDevice>): LiveDevice {
  return { id: 'd-1', name: 'Lab-PC-01', state: 'active', online: true, lastSeen: '2026-12-28T03:40:00Z',
    session: null, rules: 'current', appliedAt: '2026-12-28T03:30:00Z', ...overrides };
}

function serve(items: LiveDevice[]) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
    'GET /api/v1/rooms/r-1': { status: 200, body: room },
    'GET /api/v1/branches': { status: 200, body: { items: [{ id: 'b-1', name: 'Yangiariq', rooms: [room], revision: 1 }] } },
    'GET /api/v1/departments': { status: 200, body: { items: [] } },
    'GET /api/v1/site-rules': { status: 200, body: { items: [] } },
    'GET /api/v1/rooms/r-1/timetable': { status: 200, body: { roomId: 'r-1', roomName: 'Room 3', timeZone: 'Asia/Tashkent', outsideLessons: null, lessons: [], revision: 0, now: { ruleSet: null, lesson: null, until: null } } },
    'GET /api/v1/devices': page([device(), device({ id: 'd-2', name: 'Lab-PC-02' })]),
    'GET /api/v1/rooms/r-1/live': { status: 200, body: { serverTime: '2026-12-28T03:40:10Z', items } },
    'GET /api/v1/rooms/r-1/enrollment-codes': { status: 200, body: { items: [], serverTime: '2026-12-26T10:00:00Z' } },
  });
}

afterEach(() => {
  vi.useRealTimers();
});

describe('live status of a room', () => {
  it('shows who is signed in and whether each computer applies the current rules', async () => {
    serve([
      live({ session: { account: 'PC12\\student', administrator: false } }),
      live({ id: 'd-2', name: 'Lab-PC-02', session: { account: 'PC13\\teacher', administrator: true }, rules: 'outdated' }),
    ]);
    renderAt('/rooms/r-1');
    const first = (await screen.findByRole('link', { name: 'Lab-PC-01' })).closest('tr')!;
    expect(await within(first).findByText('PC12\\student')).toBeInTheDocument();
    expect(within(first).getByText('Applied')).toBeInTheDocument();
    const second = screen.getByRole('link', { name: 'Lab-PC-02' }).closest('tr')!;
    expect(within(second).getByText('PC13\\teacher')).toBeInTheDocument();
    expect(within(second).getByText('Administrator')).toBeInTheDocument();
    expect(within(second).getByText('Older rules')).toHaveAttribute('title', expect.stringContaining('next contact with the server'));
  });

  it('says nobody is signed in, rules not yet applied or not delivered', async () => {
    serve([live({ rules: 'waiting' }), live({ id: 'd-2', name: 'Lab-PC-02', rules: 'unsigned', online: false })]);
    renderAt('/rooms/r-1');
    const first = (await screen.findByRole('link', { name: 'Lab-PC-01' })).closest('tr')!;
    expect(await within(first).findByText('Nobody')).toBeInTheDocument();
    expect(within(first).getByText('Not yet')).toBeInTheDocument();
    expect(within(screen.getByRole('link', { name: 'Lab-PC-02' }).closest('tr')!).getByText('Not delivered')).toBeInTheDocument();
  });

  it('refreshes the computers and their live status every 15 seconds', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    const server = serve([live({})]);
    renderAt('/rooms/r-1');
    await screen.findByText('Applied');
    const before = server.callsTo('GET /api/v1/rooms/r-1/live').length;
    const devices = server.callsTo('GET /api/v1/devices').length;
    await act(async () => {
      await vi.advanceTimersByTimeAsync(15_000);
    });
    expect(server.callsTo('GET /api/v1/rooms/r-1/live').length).toBe(before + 1);
    expect(server.callsTo('GET /api/v1/devices').length).toBe(devices + 1);
  });
});
