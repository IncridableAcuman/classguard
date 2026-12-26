import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { Branch, Room } from '../api/types';
import { renderAt } from '../test/render';
import { details, device, error, fakeServer, IT_ADMIN, me, page, READ_ONLY } from '../test/server';

function room(overrides: Partial<Room> = {}): Room {
  return { id: 'r-1', branchId: 'b-1', name: 'Room 3', deviceCount: 2, revision: 1, ...overrides };
}

function branch(overrides: Partial<Branch> = {}): Branch {
  return { id: 'b-1', name: 'Yangiariq', rooms: [room()], revision: 1, ...overrides };
}

const branches = (items: Branch[]) => ({ status: 200, body: { items } });

describe('rooms page', () => {
  it('lists branches with their rooms and computer counts', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/branches': branches([branch(), branch({ id: 'b-2', name: 'Urganch', rooms: [] })]),
    });
    renderAt('/rooms');
    const row = (await screen.findByRole('link', { name: 'Room 3' })).closest('tr')!;
    expect(within(row).getByText('2')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Urganch' })).toBeInTheDocument();
    expect(screen.getByText('No rooms in this branch yet.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Rooms' })).toHaveAttribute('href', '/rooms');
  });

  it('shows no change controls to a Read-only Operator', async () => {
    fakeServer({ 'GET /api/v1/me': { status: 200, body: me(READ_ONLY) }, 'GET /api/v1/branches': branches([]) });
    renderAt('/rooms');
    expect(await screen.findByText('No branches yet')).toBeInTheDocument();
    expect(screen.queryByRole('form', { name: 'Create branch' })).not.toBeInTheDocument();
  });

  it('creates a branch, then a room in it, and reports a used room name', async () => {
    let list: Branch[] = [];
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
      'GET /api/v1/branches': () => branches(list),
      'POST /api/v1/branches': () => {
        list = [branch({ rooms: [] })];
        return { status: 201, body: list[0] };
      },
      'POST /api/v1/branches/b-1/rooms': error(409, 'already_exists', 'name'),
    });
    renderAt('/rooms');
    const user = userEvent.setup();
    await user.type(await screen.findByLabelText('New branch name'), 'Yangiariq');
    await user.click(screen.getByRole('button', { name: 'Create branch' }));
    expect(await screen.findByRole('heading', { name: 'Yangiariq' })).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/branches')[0]?.body).toEqual({ name: 'Yangiariq' });
    await user.type(screen.getByLabelText('New room in Yangiariq'), 'Room 3');
    await user.click(screen.getByRole('button', { name: 'Add room' }));
    expect(await screen.findByText('This branch already has a room with this name.')).toBeInTheDocument();
  });

  it('does not offer to delete a branch that still has rooms', async () => {
    fakeServer({ 'GET /api/v1/me': { status: 200, body: me() }, 'GET /api/v1/branches': branches([branch()]) });
    renderAt('/rooms');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Delete branch Yangiariq' }));
    expect(screen.getByRole('button', { name: 'Delete branch' })).toBeDisabled();
    expect(screen.getByRole('alert')).toHaveTextContent(/Delete the rooms first/);
  });
});

describe('room details', () => {
  function roomServer(extra: Parameters<typeof fakeServer>[0] = {}, permissions = IT_ADMIN) {
    return fakeServer({
      'GET /api/v1/me': { status: 200, body: me(permissions) },
      'GET /api/v1/rooms/r-1': { status: 200, body: room() },
      'GET /api/v1/branches': branches([branch()]),
      'GET /api/v1/site-rules': { status: 200, body: { items: [] } },
      'GET /api/v1/rooms/r-1/timetable': { status: 200, body: { roomId: 'r-1', roomName: 'Room 3', timeZone: 'Asia/Tashkent', outsideLessons: null, lessons: [], revision: 0, now: { ruleSet: null, lesson: null, until: null } } },
      'GET /api/v1/rooms/r-1/enrollment-codes': { status: 200, body: { items: [], serverTime: '2026-12-26T10:00:00Z' } },
      'GET /api/v1/devices': (call) =>
        call.query.get('roomId') === 'r-1'
          ? page([device(), device({ id: 'd-2', name: 'Lab-PC-02' })])
          : page([device({ id: 'd-9', name: 'Lab-PC-09', state: 'pending' }), device({ id: 'd-8', name: 'Old', state: 'revoked' })]),
      ...extra,
    });
  }

  it('shows the computers of the room and its branch', async () => {
    roomServer();
    renderAt('/rooms/r-1');
    expect(await screen.findByRole('heading', { name: 'Room 3' })).toBeInTheDocument();
    expect(await screen.findByRole('link', { name: 'Lab-PC-02' })).toBeInTheDocument();
    expect(screen.getByText(/Yangiariq · 2 computers/)).toBeInTheDocument();
  });

  it('adds only pending or active computers and removes one', async () => {
    const server = roomServer({
      'POST /api/v1/rooms/r-1/devices': { status: 200, body: { affectedDevices: 1, changed: true } },
    });
    renderAt('/rooms/r-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Add computers…' }));
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).queryByText('Old')).not.toBeInTheDocument();
    await user.click(await within(dialog).findByLabelText('Lab-PC-09'));
    await user.click(within(dialog).getByRole('button', { name: /Add 1 computer/ }));
    expect(server.callsTo('POST /api/v1/rooms/r-1/devices')[0]?.body).toEqual({ add: ['d-9'] });
    await user.click(await screen.findByRole('button', { name: 'Remove Lab-PC-02 from the room' }));
    expect(server.callsTo('POST /api/v1/rooms/r-1/devices')[1]?.body).toEqual({ remove: ['d-2'] });
  });

  it('answers a room of another organization as not found', async () => {
    roomServer({ 'GET /api/v1/rooms/r-1': error(404, 'not_found') }, READ_ONLY);
    renderAt('/rooms/r-1');
    expect(await screen.findByText('Room not found')).toBeInTheDocument();
  });

  it('names the room on the device page', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me(READ_ONLY) },
      'GET /api/v1/devices/d-1': {
        status: 200,
        body: details({ room: { id: 'r-1', name: 'Room 3', branchId: 'b-1', branchName: 'Yangiariq' } }),
      },
      'GET /api/v1/devices/d-1/events': page([]),
      'GET /api/v1/devices/d-1/effective-rules': { status: 200, body: { checksum: 'c'.repeat(64), keyId: null, signed: false, content: { room: null, timeZone: 'Asia/Tashkent', outsideLessons: null, lessons: [], ruleSets: {} } } },
    });
    renderAt('/devices/d-1');
    expect(await screen.findByRole('link', { name: 'Room 3' })).toHaveAttribute('href', '/rooms/r-1');
    expect(screen.getByText('(Yangiariq)')).toBeInTheDocument();
  });
});
