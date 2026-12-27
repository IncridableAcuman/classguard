import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { Room, RoomEnrollmentCode } from '../api/types';
import { renderAt } from '../test/render';
import { error, fakeServer, IT_ADMIN, me, page, READ_ONLY } from '../test/server';
import { usesProblem } from './RoomEnrollmentCodesSection';

const CODE = 'ABCD-EFGH-IJKL-MNOP-QRST-UVWX-YZ23-4567';

function room(overrides: Partial<Room> = {}): Room {
  return { id: 'r-1', branchId: 'b-1', name: 'Room 3', deviceCount: 0, revision: 1, ...overrides };
}

function code(overrides: Partial<RoomEnrollmentCode> = {}): RoomEnrollmentCode {
  return {
    id: 'c-1', roomId: 'r-1', label: 'September', state: 'open', maxUses: 30, useCount: 12,
    createdAt: '2026-12-26T08:00:00Z', createdByName: 'Ilhom IT', expiresAt: '2027-01-02T08:00:00Z',
    cancelledAt: null, cancelledByName: null, lastUsedAt: '2026-12-26T09:00:00Z', ...overrides,
  };
}

function server(items: RoomEnrollmentCode[], extra: Parameters<typeof fakeServer>[0] = {}, permissions = IT_ADMIN) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(permissions) },
    'GET /api/v1/rooms/r-1': { status: 200, body: room() },
    'GET /api/v1/branches': { status: 200, body: { items: [{ id: 'b-1', name: 'Yangiariq', rooms: [room()], revision: 1 }] } },
    'GET /api/v1/departments': { status: 200, body: { items: [] } },
    'GET /api/v1/rooms/r-1/live': { status: 200, body: { items: [] } },
    'GET /api/v1/rooms/r-1/timetable': { status: 200, body: { roomId: 'r-1', roomName: 'Room 3', timeZone: 'Asia/Tashkent', outsideLessons: null, lessons: [], revision: 0, now: { ruleSet: null, lesson: null, until: null } } },
    'GET /api/v1/site-rules': { status: 200, body: { items: [] } },
    'GET /api/v1/devices': page([]),
    'GET /api/v1/rooms/r-1/enrollment-codes': { status: 200, body: { items, serverTime: '2026-12-26T10:00:00Z' } },
    ...extra,
  });
}

describe('installation code input rules', () => {
  it('follow the server', () => {
    expect(usesProblem('1')).toBeNull();
    expect(usesProblem('500')).toBeNull();
    expect(usesProblem('0')).not.toBeNull();
    expect(usesProblem('501')).not.toBeNull();
    expect(usesProblem('1.5')).not.toBeNull();
    expect(usesProblem('')).not.toBeNull();
  });
});

describe('installation codes of a room', () => {
  it('lists codes with their uses and never a value', async () => {
    server([code(), code({ id: 'c-2', label: null, state: 'used_up', useCount: 30 }),
      code({ id: 'c-3', useCount: 5, state: 'cancelled', cancelledAt: '2026-12-26T09:30:00Z', cancelledByName: 'Olim Owner' })]);
    renderAt('/rooms/r-1');
    const section = await screen.findByRole('region', { name: 'Installation codes' });
    expect(await within(section).findByText('12 of 30')).toBeInTheDocument();
    expect(within(section).getByText('All uses taken')).toBeInTheDocument();
    expect(within(section).getByText(/by Olim Owner/)).toBeInTheDocument();
    expect(within(section).getAllByRole('button', { name: /^Cancel code/ })).toHaveLength(2);
    expect(section.textContent).not.toContain('ABCD');
  });

  it('creates a code, shows it once with the command, and hides it', async () => {
    let items: RoomEnrollmentCode[] = [];
    const fake = server([], {
      'GET /api/v1/rooms/r-1/enrollment-codes': () => ({ status: 200, body: { items, serverTime: '2026-12-26T10:00:00Z' } }),
      'POST /api/v1/rooms/r-1/enrollment-codes': () => {
        items = [code({ useCount: 0, lastUsedAt: null, maxUses: 25, label: 'Lab' })];
        return { status: 201, body: { id: 'c-1', roomId: 'r-1', code: CODE, label: 'Lab', maxUses: 25, expiresAt: '2027-01-02T08:00:00Z' } };
      },
    });
    renderAt('/rooms/r-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'New code…' }));
    const form = screen.getByRole('form', { name: 'Create an installation code' });
    await user.clear(within(form).getByLabelText('Number of computers'));
    await user.type(within(form).getByLabelText('Number of computers'), '501');
    await user.click(within(form).getByRole('button', { name: 'Create code' }));
    expect(screen.getByText('Enter a whole number from 1 to 500.')).toBeInTheDocument();
    await user.clear(within(form).getByLabelText('Number of computers'));
    await user.type(within(form).getByLabelText('Number of computers'), '25');
    await user.type(within(form).getByLabelText('Label (optional)'), 'Lab');
    await user.click(within(form).getByRole('button', { name: 'Create code' }));

    expect(await screen.findByLabelText('Installation code')).toHaveTextContent(CODE);
    expect(screen.getByLabelText('Enrollment command')).toHaveTextContent(`-room-code ${CODE}`);
    expect(fake.callsTo('POST /api/v1/rooms/r-1/enrollment-codes')[0]?.body).toEqual({ maxUses: 25, label: 'Lab' });
    await user.click(screen.getByRole('button', { name: 'I have copied it; hide' }));
    expect(screen.queryByText(CODE)).not.toBeInTheDocument();
    expect(await screen.findByText('0 of 25')).toBeInTheDocument();
  });

  it('offers the Windows installer of the server with the msiexec command (map 6.4)', async () => {
    server([], {
      'POST /api/v1/rooms/r-1/enrollment-codes': { status: 201, body: { id: 'c-1', roomId: 'r-1', code: CODE, label: null, maxUses: 30, expiresAt: '2027-01-02T08:00:00Z' } },
      'GET /api/v1/agent-installer': (call) => call.query.get('system') === 'linux'
        ? { status: 200, body: { system: 'linux', version: '0.4.0', fileName: 'classguard-agent_0.4.0_amd64.deb', size: 10, sha256: 'c'.repeat(64), readyAt: '2026-12-27T08:00:00Z' } }
        : { status: 200, body: { system: 'windows', version: '0.3.0', fileName: 'ClassGuardAgent-0.3.0.msi', size: 10, sha256: 'a'.repeat(64), readyAt: '2026-12-27T08:00:00Z' } },
    });
    renderAt('/rooms/r-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'New code…' }));
    const form = screen.getByRole('form', { name: 'Create an installation code' });
    await user.click(within(form).getByRole('button', { name: 'Create code' }));
    expect(await screen.findByLabelText('Installation command'))
      .toHaveTextContent(`msiexec /i ClassGuardAgent-0.3.0.msi /qn ROOMCODE=${CODE}`);
    expect(screen.getByRole('button', { name: 'Download ClassGuardAgent-0.3.0.msi' })).toBeInTheDocument();
    expect(screen.getByLabelText('Enrollment command')).toHaveTextContent(`-room-code ${CODE}`);
    // Map 6.4 (D-264): the Linux package with its apt command.
    expect(await screen.findByLabelText('Linux installation command'))
      .toHaveTextContent(`sudo CLASSGUARD_ROOM_CODE=${CODE} apt install ./classguard-agent_0.4.0_amd64.deb`);
    expect(screen.getByRole('button', { name: 'Download classguard-agent_0.4.0_amd64.deb' })).toBeInTheDocument();
  });

  it('cancels a code and reports the limit of open codes', async () => {
    const fake = server([code()], {
      'DELETE /api/v1/room-enrollment-codes/c-1': { status: 204 },
      'POST /api/v1/rooms/r-1/enrollment-codes': error(409, 'state_conflict', 'count'),
    });
    renderAt('/rooms/r-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: /^Cancel code September/ }));
    await user.click(screen.getByRole('button', { name: 'Cancel code' }));
    expect(fake.callsTo('DELETE /api/v1/room-enrollment-codes/c-1')).toHaveLength(1);

    await user.click(screen.getByRole('button', { name: 'New code…' }));
    await user.click(screen.getByRole('button', { name: 'Create code' }));
    expect(await screen.findByText(/Cancel codes that are no longer needed/)).toBeInTheDocument();
  });

  it('is not shown without device.enroll', async () => {
    server([], {}, READ_ONLY);
    renderAt('/rooms/r-1');
    expect(await screen.findByRole('heading', { name: 'Room 3' })).toBeInTheDocument();
    expect(screen.queryByRole('region', { name: 'Installation codes' })).not.toBeInTheDocument();
  });
});
