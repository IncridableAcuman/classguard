import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { Branch, Building, Department, DepartmentDetails, Room } from '../api/types';
import { renderAt } from '../test/render';
import { error, fakeServer, IT_ADMIN, me, page, READ_ONLY } from '../test/server';

const OWNER = [...IT_ADMIN, 'user.manage'];

function room(overrides: Partial<Room> = {}): Room {
  return { id: 'r-1', branchId: 'b-1', name: 'Room 3', buildingId: null, floorId: null, departmentId: null,
    deviceCount: 2, revision: 1, ...overrides };
}

const MAIN: Building = { id: 'bu-1', branchId: 'b-1', name: 'Main', revision: 1, floors: [
  { id: 'f-0', buildingId: 'bu-1', name: 'Ground', level: 0, revision: 1 },
  { id: 'f-2', buildingId: 'bu-1', name: 'Second', level: 2, revision: 1 },
] };

function branch(overrides: Partial<Branch> = {}): Branch {
  return { id: 'b-1', name: 'Yangiariq', rooms: [room()], buildings: [], revision: 1, ...overrides };
}

function department(overrides: Partial<Department> = {}): Department {
  return { id: 'd-1', name: 'Informatika', description: '', roomCount: 1, memberCount: 0, revision: 1, ...overrides };
}

const branches = (items: Branch[]) => ({ status: 200, body: { items } });
const departments = (items: Department[]) => ({ status: 200, body: { items } });
const timetable = { status: 200, body: { roomId: 'r-1', roomName: 'Room 3', timeZone: 'Asia/Tashkent', outsideLessons: null,
  lessons: [], revision: 0, now: { ruleSet: null, lesson: null, until: null } } };

describe('buildings and floors on the rooms page', () => {
  it('shows buildings with floors, the place and the department of each room', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/branches': branches([branch({ buildings: [MAIN],
        rooms: [room({ buildingId: 'bu-1', floorId: 'f-2', departmentId: 'd-1' }), room({ id: 'r-2', name: 'Hall' })] })]),
      'GET /api/v1/departments': departments([department()]),
    });
    renderAt('/rooms');
    const row = (await screen.findByRole('link', { name: 'Room 3' })).closest('tr')!;
    expect(within(row).getByText('Main · Second')).toBeInTheDocument();
    expect(await within(row).findByText('Informatika')).toBeInTheDocument();
    const hall = screen.getByRole('link', { name: 'Hall' }).closest('tr')!;
    expect(within(hall).getAllByText('—')).toHaveLength(2);
    const floors = screen.getByRole('list', { name: 'Floors of Main' });
    expect(within(floors).getByText('Second')).toBeInTheDocument();
    // A building with floors or rooms cannot be deleted.
    expect(screen.getByRole('button', { name: 'Delete building Main' })).toBeDisabled();
  });

  it('adds a building and a floor with its level', async () => {
    let list = [branch()];
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/branches': () => branches(list),
      'GET /api/v1/departments': departments([]),
      'POST /api/v1/branches/b-1/buildings': () => {
        list = [branch({ buildings: [{ ...MAIN, floors: [] }] })];
        return { status: 201, body: list[0]!.buildings![0] };
      },
      'POST /api/v1/buildings/bu-1/floors': error(409, 'already_exists', 'name'),
    });
    renderAt('/rooms');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Add building to Yangiariq' }));
    await user.type(screen.getByLabelText('Name'), 'Main');
    await user.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('Main')).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/branches/b-1/buildings')[0]?.body).toEqual({ name: 'Main' });

    await user.click(screen.getByRole('button', { name: 'Add floor to Main' }));
    await user.type(screen.getByLabelText('Name'), 'First');
    const level = screen.getByLabelText(/Level/);
    await user.clear(level);
    await user.type(level, '300');
    await user.click(screen.getByRole('button', { name: 'Save' }));
    expect(screen.getByText(/whole number from -10 to 200/)).toBeInTheDocument();
    await user.clear(level);
    await user.type(level, '1');
    await user.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('This building already has a floor with this name.')).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/buildings/bu-1/floors')[0]?.body).toEqual({ name: 'First', level: 1 });
  });

  it('hides building controls from a Read-only Operator when there are none', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me(READ_ONLY) },
      'GET /api/v1/branches': branches([branch()]),
      'GET /api/v1/departments': departments([]),
    });
    renderAt('/rooms');
    expect(await screen.findByRole('link', { name: 'Room 3' })).toBeInTheDocument();
    expect(screen.queryByRole('group', { name: 'Buildings of Yangiariq' })).not.toBeInTheDocument();
  });
});

describe('place of a room', () => {
  it('puts the room on a floor and into a department', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/rooms/r-1': { status: 200, body: room() },
      'GET /api/v1/branches': branches([branch({ buildings: [MAIN] })]),
      'GET /api/v1/departments': departments([department()]),
      'GET /api/v1/rooms/r-1/timetable': timetable,
      'GET /api/v1/devices': page([]),
      'GET /api/v1/rooms/r-1/enrollment-codes': { status: 200, body: { items: [], serverTime: '2026-12-26T10:00:00Z' } },
      'PUT /api/v1/rooms/r-1/place': { status: 200, body: room({ buildingId: 'bu-1', floorId: 'f-0', revision: 2 }) },
      'POST /api/v1/departments/d-1/rooms': { status: 200, body: { affected: 1, changed: true } },
    });
    renderAt('/rooms/r-1');
    const user = userEvent.setup();
    const section = await screen.findByRole('region', { name: 'Place and department' });
    const save = within(section).getByRole('button', { name: 'Save place' });
    expect(save).toBeDisabled();
    await user.selectOptions(await within(section).findByLabelText('Building'), 'bu-1');
    await user.selectOptions(within(section).getByLabelText('Floor'), 'f-0');
    await user.selectOptions(within(section).getByLabelText('Department'), 'd-1');
    await user.click(save);
    expect(await screen.findByText('Place of Room 3 saved.')).toBeInTheDocument();
    expect(server.callsTo('PUT /api/v1/rooms/r-1/place')[0]?.body).toEqual({ buildingId: 'bu-1', floorId: 'f-0', revision: 1 });
    expect(server.callsTo('POST /api/v1/departments/d-1/rooms')[0]?.body).toEqual({ add: ['r-1'] });
  });

  it('shows the place read only without group.manage', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me(READ_ONLY) },
      'GET /api/v1/rooms/r-1': { status: 200, body: room({ buildingId: 'bu-1', floorId: 'f-2', departmentId: 'd-1' }) },
      'GET /api/v1/branches': branches([branch({ buildings: [MAIN] })]),
      'GET /api/v1/departments': departments([department()]),
      'GET /api/v1/rooms/r-1/timetable': timetable,
      'GET /api/v1/devices': page([]),
    });
    renderAt('/rooms/r-1');
    const section = await screen.findByRole('region', { name: 'Place and department' });
    expect(await within(section).findByText('Main · Second')).toBeInTheDocument();
    expect(await within(section).findByText('Informatika')).toBeInTheDocument();
    expect(within(section).queryByRole('button')).not.toBeInTheDocument();
  });
});

function details(overrides: Partial<DepartmentDetails> = {}): DepartmentDetails {
  return { ...department(), rooms: [{ id: 'r-1', name: 'Room 3', branchId: 'b-1', branchName: 'Yangiariq' }],
    members: null, ...overrides };
}

describe('departments', () => {
  it('lists departments and creates one', async () => {
    let list = [department()];
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/departments': () => departments(list),
      'POST /api/v1/departments': () => {
        list = [...list, department({ id: 'd-2', name: 'Matematika', roomCount: 0 })];
        return { status: 201, body: list[1] };
      },
    });
    renderAt('/departments');
    const row = (await screen.findByRole('link', { name: 'Informatika' })).closest('tr')!;
    expect(within(row).getByText('1')).toBeInTheDocument();
    const user = userEvent.setup();
    await user.type(screen.getByLabelText('New department name'), 'Matematika');
    await user.click(screen.getByRole('button', { name: 'Create department' }));
    expect(await screen.findByRole('link', { name: 'Matematika' })).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/departments')[0]?.body).toEqual({ name: 'Matematika', description: '' });
  });

  it('adds a room to a department; the staff is only for an owner', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/departments/d-1': { status: 200, body: details() },
      'GET /api/v1/branches': branches([branch({ rooms: [room(), room({ id: 'r-2', name: 'Hall', departmentId: 'd-9' })] })]),
      'POST /api/v1/departments/d-1/rooms': { status: 200, body: { affected: 1, changed: true } },
    });
    renderAt('/departments/d-1');
    expect(await screen.findByRole('heading', { name: 'Informatika' })).toBeInTheDocument();
    expect(screen.getByText(/Only an owner/)).toBeInTheDocument();
    const user = userEvent.setup();
    await user.selectOptions(await screen.findByLabelText('Add room'), 'r-2');
    expect(screen.getByRole('option', { name: 'Yangiariq / Hall (moves from another department)' })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Add' }));
    expect(server.callsTo('POST /api/v1/departments/d-1/rooms')[0]?.body).toEqual({ add: ['r-2'] });
  });

  it('lets an owner add active people to the staff', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me(OWNER, 'owner') },
      'GET /api/v1/departments/d-1': { status: 200, body: details({ members: [] }) },
      'GET /api/v1/branches': branches([branch()]),
      'GET /api/v1/users': { status: 200, body: { items: [
        { id: 'u-2', name: 'Dilnoza', email: 'dilnoza@example.org', state: 'active' },
        { id: 'u-3', name: 'Gone', email: 'gone@example.org', state: 'disabled' },
      ], nextCursor: null } },
      'POST /api/v1/departments/d-1/members': { status: 200, body: { affected: 1, changed: true } },
    });
    renderAt('/departments/d-1');
    const user = userEvent.setup();
    const picker = await screen.findByLabelText('Add person');
    expect(await within(picker).findByRole('option', { name: 'Dilnoza (dilnoza@example.org)' })).toBeInTheDocument();
    expect(within(picker).queryByRole('option', { name: /Gone/ })).not.toBeInTheDocument();
    await user.selectOptions(picker, 'u-2');
    await user.click(screen.getAllByRole('button', { name: 'Add' })[1]!);
    expect(server.callsTo('POST /api/v1/departments/d-1/members')[0]?.body).toEqual({ add: ['u-2'] });
  });
});

describe('structure tree', () => {
  it('shows branch, building, floor and room, and filters by department', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me(READ_ONLY) },
      'GET /api/v1/branches': branches([branch({ buildings: [MAIN], rooms: [
        room({ buildingId: 'bu-1', floorId: 'f-2', departmentId: 'd-1' }),
        room({ id: 'r-2', name: 'Hall', deviceCount: 5 }),
      ] })]),
      'GET /api/v1/departments': departments([department()]),
    });
    renderAt('/structure');
    const tree = await screen.findByRole('tree', { name: 'Organization structure' });
    const floor = within(tree).getByRole('treeitem', { name: 'Floor Second' });
    expect(within(floor).getByRole('link', { name: 'Room 3' })).toBeInTheDocument();
    expect(within(tree).getByRole('link', { name: 'Hall' })).toBeInTheDocument();
    expect(screen.getByText('7 computers shown')).toBeInTheDocument();
    await userEvent.setup().selectOptions(screen.getByLabelText('Department'), 'd-1');
    expect(within(tree).queryByRole('link', { name: 'Hall' })).not.toBeInTheDocument();
    expect(screen.getByText('2 computers shown')).toBeInTheDocument();
  });
});
