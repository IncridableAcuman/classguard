import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { CustomRole, Roles } from '../api/users';
import { renderAt } from '../test/render';
import { error, fakeServer, IT_ADMIN, me } from '../test/server';
import { withImplied } from './RolesPage';

const OWNER = [...IT_ADMIN, 'user.manage', 'data.export'];

function custom(overrides: Partial<CustomRole> = {}): CustomRole {
  return { id: 'c-1', name: 'Lab assistant', permissions: ['device.enroll', 'device.read'], users: 2, revision: 3, grantable: true, ...overrides };
}

function roles(list: CustomRole[]): Roles {
  return {
    builtIn: [
      { role: 'owner', permissions: OWNER, grantable: true },
      { role: 'it_administrator', permissions: IT_ADMIN, grantable: true },
      { role: 'read_only_operator', permissions: ['device.read', 'policy.read'], grantable: true },
    ],
    custom: list,
    permissionCodes: OWNER,
  };
}

function server(list: CustomRole[], extra: Parameters<typeof fakeServer>[0] = {}, permissions = OWNER) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: { ...me(permissions, 'owner'), scope: { organizationWide: true, branches: [], rooms: [] } } },
    'GET /api/v1/roles': { status: 200, body: roles(list) },
    ...extra,
  });
}

describe('roles page', () => {
  it('shows custom roles with their permissions and a matrix of every role', async () => {
    server([custom(), custom({ id: 'c-2', name: 'Auditor', permissions: ['audit.read'], users: 0, grantable: false })]);
    renderAt('/roles');
    const card = (await screen.findByRole('heading', { name: 'Lab assistant' })).closest('section')!;
    expect(within(card).getByText('2 users')).toBeInTheDocument();
    expect(within(card).getByText('Enroll devices')).toBeInTheDocument();
    expect(within(card).getByRole('button', { name: 'Edit Lab assistant' })).toBeEnabled();
    const auditor = screen.getByRole('heading', { name: 'Auditor' }).closest('section')!;
    expect(within(auditor).getByText('Beyond yours')).toBeInTheDocument();
    expect(within(auditor).getByRole('button', { name: 'Delete Auditor' })).toBeDisabled();
    const matrix = screen.getByRole('table', { name: 'Permissions of every role' });
    const row = within(matrix).getByText('Manage users').closest('tr')!;
    expect(within(row).getByLabelText('Owner: yes')).toBeInTheDocument();
    expect(within(row).getByLabelText('IT Administrator: no')).toBeInTheDocument();
    expect(screen.getByRole('navigation', { name: 'Main' }).querySelector('a[href="/roles"]')).not.toBeNull();
  });

  it('creates a role; a managing permission brings its reading one, and permissions not held are closed', async () => {
    const s = server([], { 'POST /api/v1/roles': { status: 201, body: custom({ users: 0 }) } }, [...IT_ADMIN, 'user.manage']);
    renderAt('/roles');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: /New role/ }));
    const form = screen.getByRole('form', { name: 'New role' });
    await user.click(within(form).getByRole('button', { name: 'Create role' }));
    expect(within(form).getByText('The name needs 1 to 60 characters.')).toBeInTheDocument();
    await user.type(within(form).getByLabelText('Name'), 'Lab assistant');
    await user.click(within(form).getByRole('checkbox', { name: /Enroll devices/ }));
    expect(within(form).getByRole('checkbox', { name: /See devices/ })).toBeChecked();
    expect(within(form).getByRole('checkbox', { name: /See devices/ })).toBeDisabled();
    expect(within(form).getByRole('checkbox', { name: /Export data/ })).toBeDisabled();
    await user.click(within(form).getByRole('button', { name: 'Create role' }));
    expect(await screen.findByText('Role Lab assistant created.')).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/roles')[0]?.body).toEqual({ name: 'Lab assistant', permissions: ['device.read', 'device.enroll'] });
  });

  it('changes a role with its revision and reports a used name', async () => {
    const s = server([custom()], { 'PATCH /api/v1/roles/c-1': error(409, 'already_exists', 'name') });
    renderAt('/roles');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Edit Lab assistant' }));
    const form = screen.getByRole('form', { name: 'Edit role' });
    expect(within(form).getByText(/2 users have this role/)).toBeInTheDocument();
    await user.clear(within(form).getByLabelText('Name'));
    await user.type(within(form).getByLabelText('Name'), 'Auditor');
    await user.click(within(form).getByRole('checkbox', { name: /Read the audit log/ }));
    await user.click(within(form).getByRole('button', { name: 'Save role' }));
    expect(await within(form).findByText(/already exists/)).toBeInTheDocument();
    expect(s.callsTo('PATCH /api/v1/roles/c-1')[0]?.body).toEqual({
      name: 'Auditor',
      permissions: ['device.read', 'device.enroll', 'audit.read'],
      revision: 3,
    });
  });

  it('deletes an unused role and explains a role still in use', async () => {
    let gone = false;
    const s = server([custom({ users: 0 }), custom({ id: 'c-2', name: 'Busy', users: 1 })], {
      'DELETE /api/v1/roles/c-1': () => {
        gone = true;
        return { status: 204 };
      },
      'DELETE /api/v1/roles/c-2': error(409, 'state_conflict'),
    });
    s.set('GET /api/v1/roles', () => ({ status: 200, body: roles(gone ? [custom({ id: 'c-2', name: 'Busy', users: 1 })] : [custom({ users: 0 }), custom({ id: 'c-2', name: 'Busy', users: 1 })]) }));
    renderAt('/roles');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Delete Lab assistant' }));
    await user.click(screen.getByRole('button', { name: 'Delete role' }));
    expect(await screen.findByText('Role Lab assistant deleted.')).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Lab assistant' })).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Delete Busy' }));
    expect(screen.getByText(/refuses to delete a role in use/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Delete role' }));
    expect(await screen.findByText(/still given to users or open invitations/)).toBeInTheDocument();
  });

  it('lets a user with a limited scope read but not change roles', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: { ...me(OWNER), scope: { organizationWide: false, branches: ['b-1'], rooms: [] } } },
      'GET /api/v1/roles': { status: 200, body: roles([custom()]) },
    });
    renderAt('/roles');
    expect(await screen.findByRole('button', { name: 'Edit Lab assistant' })).toBeDisabled();
    expect(screen.getByRole('button', { name: /New role/ })).toBeDisabled();
    expect(screen.getByText(/can read roles but not change them/)).toBeInTheDocument();
  });

  it('adds the reading permission a managing one brings', () => {
    expect([...withImplied(['policy.manage', 'group.manage'])].sort()).toEqual(['device.read', 'group.manage', 'policy.manage', 'policy.read']);
  });
});
