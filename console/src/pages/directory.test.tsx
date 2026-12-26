import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { DirectoryPerson } from '../api/users';
import { renderAt } from '../test/render';
import { fakeServer, me, SERVER_TIME } from '../test/server';

function person(overrides: Partial<DirectoryPerson> = {}): DirectoryPerson {
  return {
    id: 'u-2',
    name: 'Bobur Teacher',
    email: 'bobur@example.org',
    jobTitle: "Informatika o'qituvchisi",
    workPhone: '+998 90 123-45-67',
    role: 'read_only_operator',
    customRoleName: null,
    department: { id: 'd-1', name: 'Informatika' },
    scope: { organizationWide: false, branches: [], rooms: [{ id: 'r-1', name: 'Room 3', branchId: 'b-1' }] },
    ...overrides,
  };
}

function server(people: DirectoryPerson[], permissions: string[] = ['device.read']) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(permissions, 'read_only') },
    'GET /api/v1/directory': ({ query }) => ({
      status: 200,
      body: {
        items: people.filter((p) => !query.get('search') || p.name.toLowerCase().includes(query.get('search')!)),
        nextCursor: null,
        serverTime: SERVER_TIME,
      },
    }),
    'GET /api/v1/departments': { status: 200, body: { items: [{ id: 'd-1', name: 'Informatika', description: '', roomCount: 1, memberCount: 1, revision: 1 }] } },
    'GET /api/v1/branches': { status: 200, body: { items: [{ id: 'b-1', name: 'Yangiariq', revision: 1, rooms: [] }] } },
  });
}

describe('employee directory', () => {
  it('shows every active person with role, department and place, for a read-only user too', async () => {
    server([
      person(),
      person({ id: 'u-3', name: 'Aziz Owner', role: 'owner', department: null, workPhone: null, jobTitle: null, scope: { organizationWide: true, branches: [], rooms: [] } }),
    ]);
    renderAt('/directory');
    const row = (await screen.findByText('Bobur Teacher')).closest('tr')!;
    expect(within(row).getByText('Informatika')).toBeInTheDocument();
    expect(within(row).getByText("Informatika o'qituvchisi")).toBeInTheDocument();
    expect(within(row).getByRole('link', { name: /\+998 90 123-45-67/ })).toHaveAttribute('href', 'tel:+998901234567');
    expect(within(row).getByText('Room 3')).toBeInTheDocument();
    expect(within(row).getByText('Read-only Operator')).toBeInTheDocument();
    expect(within(row).getByRole('link', { name: /bobur@example.org/ })).toHaveAttribute('href', 'mailto:bobur@example.org');
    const owner = screen.getByText('Aziz Owner').closest('tr')!;
    expect(within(owner).getByText('Whole organization')).toBeInTheDocument();
    expect(within(owner).getAllByText('—')).toHaveLength(2);
    expect(screen.queryByRole('button', { name: /Manage/ })).not.toBeInTheDocument();
    expect(screen.getByRole('navigation', { name: 'Main' })).toHaveTextContent('Directory');
    expect(screen.getByRole('navigation', { name: 'Main' })).not.toHaveTextContent('Users');
  });

  it('searches on the server and filters by department and branch', async () => {
    const s = server([person(), person({ id: 'u-3', name: 'Aziz Nurse' })]);
    renderAt('/directory');
    await screen.findByText('Aziz Nurse');
    const user = userEvent.setup();
    await user.type(screen.getByLabelText('Search people by name, e-mail or job title'), 'bobur');
    await waitFor(() => expect(screen.queryByText('Aziz Nurse')).not.toBeInTheDocument());
    expect(s.callsTo('GET /api/v1/directory').at(-1)!.query.get('search')).toBe('bobur');

    await user.selectOptions(await screen.findByLabelText('Department'), 'd-1');
    await waitFor(() => expect(s.callsTo('GET /api/v1/directory').at(-1)!.query.get('department')).toBe('d-1'));
    await user.selectOptions(screen.getByLabelText('Branch'), 'b-1');
    await waitFor(() => {
      const last = s.callsTo('GET /api/v1/directory').at(-1)!.query;
      expect(last.get('branch')).toBe('b-1');
      expect(last.get('department')).toBe('d-1');
      expect(last.get('search')).toBe('bobur');
    });
  });

  it('hides the filters when the reader may not read departments and branches', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me([], 'custom') },
      'GET /api/v1/directory': { status: 200, body: { items: [person()], nextCursor: null, serverTime: SERVER_TIME } },
      'GET /api/v1/departments': { status: 403, body: { code: 'permission_missing', message: 'x', field: null, requestId: 'r' } },
      'GET /api/v1/branches': { status: 403, body: { code: 'permission_missing', message: 'x', field: null, requestId: 'r' } },
    });
    renderAt('/directory');
    await screen.findByText('Bobur Teacher');
    expect(screen.queryByLabelText('Department')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Branch')).not.toBeInTheDocument();
  });
});
