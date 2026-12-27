import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { Branch } from '../api/types';
import type { OrgUser, Roles } from '../api/users';
import { renderAt } from '../test/render';
import { error, fakeServer, IT_ADMIN, me, SERVER_TIME } from '../test/server';
import { parseImport } from './UsersPage';

const OWNER = [...IT_ADMIN, 'user.manage'];

function orgUser(overrides: Partial<OrgUser> = {}): OrgUser {
  return {
    id: 'u-2',
    name: 'Bobur Teacher',
    email: 'bobur@example.org',
    role: 'read_only_operator',
    customRoleId: null,
    customRoleName: null,
    scope: { organizationWide: true, branches: [], rooms: [] },
    state: 'active',
    revision: 3,
    manageable: true,
    emailVerified: true,
    ...overrides,
  };
}

const ROLES: Roles = {
  builtIn: [
    { role: 'owner', permissions: OWNER, grantable: true },
    { role: 'it_administrator', permissions: IT_ADMIN, grantable: true },
    { role: 'read_only_operator', permissions: ['device.read'], grantable: true },
  ],
  custom: [
    { id: 'c-1', name: 'Lab assistant', permissions: ['device.read'], users: 1, revision: 1, grantable: true },
    { id: 'c-2', name: 'Auditor', permissions: ['audit.read'], users: 0, revision: 1, grantable: false },
  ],
  permissionCodes: OWNER,
};

const BRANCHES: Branch[] = [
  {
    id: 'b-1',
    name: 'Yangiariq',
    revision: 1,
    rooms: [
      { id: 'r-1', branchId: 'b-1', name: 'Room 3', deviceCount: 2, revision: 1 },
      { id: 'r-2', branchId: 'b-1', name: 'Lab', deviceCount: 9, revision: 1 },
    ],
  },
];

function server(users: OrgUser[], extra: Parameters<typeof fakeServer>[0] = {}) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(OWNER, 'owner') },
    'GET /api/v1/users': { status: 200, body: { items: users, nextCursor: null, serverTime: SERVER_TIME } },
    'GET /api/v1/roles': { status: 200, body: ROLES },
    'GET /api/v1/branches': { status: 200, body: { items: BRANCHES } },
    'GET /api/v1/users/u-2/details': { status: 200, body: { jobTitle: null, workPhone: null, revision: 3 } },
    ...extra,
  });
}

describe('users page', () => {
  it('lists users with role, scope and state, and offers no controls for users beyond reach', async () => {
    server([
      orgUser(),
      orgUser({
        id: 'u-3',
        name: 'Dilnoza Lab',
        role: 'custom',
        customRoleId: 'c-1',
        customRoleName: 'Lab assistant',
        scope: { organizationWide: false, branches: [], rooms: [{ id: 'r-1', name: 'Room 3', branchId: 'b-1' }] },
        state: 'disabled',
        manageable: false,
      }),
    ]);
    renderAt('/users');
    const row = (await screen.findByText('Dilnoza Lab')).closest('tr')!;
    expect(within(row).getByText('Lab assistant')).toBeInTheDocument();
    expect(within(row).getByText('Room 3')).toBeInTheDocument();
    expect(within(row).getByText('Disabled')).toBeInTheDocument();
    expect(within(row).getByRole('button', { name: 'Manage Dilnoza Lab' })).toBeDisabled();
    const first = screen.getByText('Bobur Teacher').closest('tr')!;
    expect(within(first).getByText('Read-only Operator')).toBeInTheDocument();
    expect(within(first).getByText('Whole organization')).toBeInTheDocument();
    expect(screen.getByRole('navigation', { name: 'Main' })).toHaveTextContent('Users');
  });

  it('filters the page by name or e-mail', async () => {
    server([orgUser(), orgUser({ id: 'u-3', name: 'Aziz Nurse', email: 'aziz@example.org' })]);
    renderAt('/users');
    await screen.findByText('Aziz Nurse');
    await userEvent.setup().type(screen.getByLabelText('Search users by name or e-mail'), 'bobur');
    expect(screen.queryByText('Aziz Nurse')).not.toBeInTheDocument();
    expect(screen.getByText('1 of 2 on this page')).toBeInTheDocument();
  });

  it('creates an account with a name, role and chosen rooms and shows the one-time password once', async () => {
    const s = server([], {
      'POST /api/v1/users': {
        status: 201,
        body: { user: orgUser({ id: 'u-9', name: 'New Teacher', email: 'new@example.org' }), temporaryPassword: 'k7Rm-xP3d-Ws9q-HtZ4' },
      },
    });
    renderAt('/users');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: /Add user/ }));
    const form = screen.getByRole('form', { name: 'Add user' });
    await user.type(within(form).getByLabelText('E-mail address'), 'new@example.org');
    await user.click(within(form).getByRole('button', { name: 'Create account' }));
    expect(await screen.findByText(/Enter the person's name/)).toBeInTheDocument();
    await user.type(within(form).getByLabelText('Name'), 'New Teacher');
    expect(within(form).queryByRole('option', { name: 'Auditor' })).not.toBeInTheDocument();
    await user.selectOptions(within(form).getByLabelText('Role'), 'custom:c-1');
    await user.click(within(form).getByRole('radio', { name: /Chosen branches and rooms/ }));
    await user.click(within(form).getByRole('button', { name: 'Create account' }));
    expect(await screen.findByText('Choose at least one branch or room.')).toBeInTheDocument();
    await user.click(within(form).getByRole('checkbox', { name: 'Room 3 (Yangiariq)' }));
    await user.click(within(form).getByRole('button', { name: 'Create account' }));
    expect(await screen.findByLabelText('One-time password for new@example.org')).toHaveTextContent('k7Rm-xP3d-Ws9q-HtZ4');
    expect(screen.getByText('school-7')).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/users')[0]?.body).toEqual({
      email: 'new@example.org',
      name: 'New Teacher',
      role: 'custom',
      customRoleId: 'c-1',
      scope: { organizationWide: false, branches: [], rooms: ['r-1'] },
    });
    await user.click(screen.getByRole('button', { name: 'Done' }));
    expect(screen.queryByText(/k7Rm-xP3d/)).not.toBeInTheDocument();
    expect(s.callsTo('GET /api/v1/users').length).toBeGreaterThan(1);
  });
  it('keeps an owner in the whole organization', async () => {
    server([]);
    renderAt('/users');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: /Add user/ }));
    await user.selectOptions(screen.getByLabelText('Role'), 'owner');
    expect(screen.getByRole('radio', { name: /Chosen branches and rooms/ })).toBeDisabled();
    expect(screen.getByRole('radio', { name: /Whole organization/ })).toBeChecked();
  });

  it('changes the role with the last revision and explains the last-owner refusal', async () => {
    const s = server([orgUser()], {
      'PATCH /api/v1/users/u-2': ({ body }) =>
        (body as { role: string }).role === 'it_administrator'
          ? { status: 200, body: orgUser({ role: 'it_administrator', revision: 4 }) }
          : error(409, 'state_conflict'),
    });
    renderAt('/users');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Manage Bobur Teacher' }));
    const dialog = await screen.findByRole('dialog', { name: 'Manage Bobur Teacher' });
    await user.selectOptions(within(dialog).getByLabelText('Role'), 'it_administrator');
    await user.click(within(dialog).getByRole('button', { name: 'Change role' }));
    expect(await screen.findByText(/is now IT Administrator/)).toBeInTheDocument();
    expect(s.callsTo('PATCH /api/v1/users/u-2')[0]?.body).toEqual({ role: 'it_administrator', revision: 3 });
    await user.selectOptions(within(dialog).getByLabelText('Role'), 'read_only_operator');
    await user.click(within(dialog).getByRole('button', { name: 'Change role' }));
    expect(await within(dialog).findByText(/last active owner/)).toBeInTheDocument();
  });

  it('saves the work details with the last revision and uses the new revision for the next change', async () => {
    const s = server([orgUser()], {
      'PUT /api/v1/users/u-2/details': ({ body }) =>
        (body as { workPhone: string }).workPhone === '12'
          ? error(422, 'invalid_value', 'workPhone')
          : { status: 200, body: { jobTitle: 'Direktor', workPhone: '+998 71 200-00-00', revision: 4 } },
      'PATCH /api/v1/users/u-2': { status: 200, body: orgUser({ role: 'it_administrator', revision: 5 }) },
    });
    renderAt('/users');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Manage Bobur Teacher' }));
    const form = await screen.findByRole('form', { name: 'Work details of Bobur Teacher' });
    await user.type(within(form).getByLabelText('Job title'), 'Direktor');
    await user.type(within(form).getByLabelText('Work phone'), 'abc');
    await user.click(within(form).getByRole('button', { name: 'Save work details' }));
    expect(within(form).getByText(/Write the phone with digits/)).toBeInTheDocument();
    expect(s.callsTo('PUT /api/v1/users/u-2/details')).toHaveLength(0);
    await user.clear(within(form).getByLabelText('Work phone'));
    await user.type(within(form).getByLabelText('Work phone'), '+998 71 200-00-00');
    await user.click(within(form).getByRole('button', { name: 'Save work details' }));
    expect(await screen.findByText(/Work details of Bobur Teacher saved/)).toBeInTheDocument();
    expect(s.callsTo('PUT /api/v1/users/u-2/details')[0]?.body).toEqual({
      jobTitle: 'Direktor',
      workPhone: '+998 71 200-00-00',
      revision: 3,
    });
    const dialog = await screen.findByRole('dialog', { name: 'Manage Bobur Teacher' });
    await user.selectOptions(within(dialog).getByLabelText('Role'), 'it_administrator');
    await user.click(within(dialog).getByRole('button', { name: 'Change role' }));
    expect(await screen.findByText(/is now IT Administrator/)).toBeInTheDocument();
    expect(s.callsTo('PATCH /api/v1/users/u-2')[0]?.body).toEqual({ role: 'it_administrator', revision: 4 });
  });

  it('changes the scope alone and disables a user after confirmation', async () => {
    const s = server([orgUser()], {
      'PATCH /api/v1/users/u-2': ({ body }) =>
        'scope' in (body as object)
          ? {
              status: 200,
              body: orgUser({
                revision: 4,
                scope: { organizationWide: false, branches: [{ id: 'b-1', name: 'Yangiariq' }], rooms: [] },
              }),
            }
          : { status: 200, body: orgUser({ revision: 5, state: 'disabled' }) },
    });
    renderAt('/users');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Manage Bobur Teacher' }));
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByRole('radio', { name: /Chosen branches and rooms/ }));
    await user.click(within(dialog).getByRole('checkbox', { name: 'Whole branch Yangiariq' }));
    expect(within(dialog).queryByRole('checkbox', { name: 'Room 3 (Yangiariq)' })).not.toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Change scope' }));
    expect(await screen.findByText(/Scope of Bobur Teacher changed/)).toBeInTheDocument();
    expect(s.callsTo('PATCH /api/v1/users/u-2')[0]?.body).toEqual({
      scope: { organizationWide: false, branches: ['b-1'], rooms: [] },
      revision: 3,
    });
    await user.click(within(dialog).getByRole('button', { name: 'Disable…' }));
    await user.click(within(dialog).getByRole('button', { name: 'Disable user' }));
    expect(await screen.findByText(/is disabled and signed out/)).toBeInTheDocument();
    expect(s.callsTo('PATCH /api/v1/users/u-2')[1]?.body).toEqual({ state: 'disabled', revision: 4 });
  });

  it('signs a user out everywhere and gives a new one-time password with a reason', async () => {
    const s = server([orgUser()], {
      'DELETE /api/v1/users/u-2/sessions': { status: 200, body: { ended: 2 } },
      'POST /api/v1/users/u-2/password-reset': { status: 201, body: { userId: 'u-2', temporaryPassword: 'Ws9q-HtZ4-k7Rm-xP3d' } },
    });
    renderAt('/users');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Manage Bobur Teacher' }));
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: 'Sign out everywhere…' }));
    await user.click(within(dialog).getByRole('button', { name: 'End all sessions' }));
    expect(await screen.findByText('2 sessions ended.')).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Reset password…' }));
    await user.click(within(dialog).getByRole('button', { name: 'Create one-time password' }));
    expect(within(dialog).getByText(/Give a reason/)).toBeInTheDocument();
    await user.type(within(dialog).getByLabelText('Reason for the reset'), 'Forgot it');
    await user.click(within(dialog).getByRole('button', { name: 'Create one-time password' }));
    expect(await within(dialog).findByLabelText('One-time password for bobur@example.org')).toHaveTextContent('Ws9q-HtZ4-k7Rm-xP3d');
    expect(s.callsTo('POST /api/v1/users/u-2/password-reset')[0]?.body).toEqual({ reason: 'Forgot it' });
  });
  it('shows the activity of a user from the audit log', async () => {
    const s = server([orgUser()], {
      'GET /api/v1/audit-events': {
        status: 200,
        body: {
          items: [
            {
              id: 'e-1',
              time: '2026-12-25T09:00:00Z',
              actor: { kind: 'user', id: 'u-2', name: 'Bobur Teacher' },
              action: 'device.revoked',
              target: { kind: 'device', id: 'd-1', name: 'Lab-PC-01' },
              result: 'success',
              address: null,
              chainValue: 'x',
            },
          ],
          nextCursor: null,
          serverTime: SERVER_TIME,
        },
      },
    });
    renderAt('/users');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Manage Bobur Teacher' }));
    await user.click(screen.getByRole('tab', { name: 'Activity' }));
    expect(await screen.findByText('device.revoked')).toBeInTheDocument();
    expect(screen.getByText(/Lab-PC-01/)).toBeInTheDocument();
    expect(s.callsTo('GET /api/v1/audit-events')[0]?.query.get('actor')).toBe('u-2');
  });

  it('imports several people as accounts, one by one, and reports a refused one', async () => {
    const s = server([], {
      'POST /api/v1/users': ({ body }) =>
        (body as { email: string }).email === 'taken@example.org'
          ? error(409, 'already_exists', 'email')
          : { status: 201, body: { user: orgUser({ id: 'u-9', email: 'a@example.org', name: 'Aziza' }), temporaryPassword: 'Ab23-Cd45-Ef67-Gh89' } },
    });
    renderAt('/users');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: /Import/ }));
    await user.type(screen.getByLabelText('People'), 'a@example.org,Aziza,it_administrator{enter}taken@example.org,Taken One');
    await user.click(screen.getByRole('button', { name: 'Create accounts' }));
    expect(await screen.findByText('1 of 2 accounts created.')).toBeInTheDocument();
    expect(screen.getByText(/already has an account in this organization/)).toBeInTheDocument();
    expect(screen.getByLabelText('One-time password for a@example.org')).toHaveTextContent('Ab23-Cd45-Ef67-Gh89');
    expect(s.callsTo('POST /api/v1/users').map((c) => c.body)).toEqual([
      { email: 'a@example.org', name: 'Aziza', role: 'it_administrator', scope: { organizationWide: true } },
      { email: 'taken@example.org', name: 'Taken One', role: 'read_only_operator', scope: { organizationWide: true } },
    ]);
  });
  it('parses import lines and refuses missing names, unknown roles, duplicates and bad addresses', () => {
    expect(parseImport('email,name,role\nx@y.uz,Xurshid,Lab assistant\n\n# note\nz@y.uz,Zarina', ROLES, 'read_only_operator')).toEqual([
      { line: 2, email: 'x@y.uz', name: 'Xurshid', role: 'custom:c-1' },
      { line: 5, email: 'z@y.uz', name: 'Zarina', role: 'read_only_operator' },
    ]);
    expect(parseImport('x@y.uz,Xurshid,janitor', ROLES, 'owner')).toBe('Line 1: "janitor" is not a known role.');
    expect(parseImport('x@y.uz', ROLES, 'owner')).toBe("Line 1: add the person's name after the e-mail address.");
    expect(parseImport('x@y.uz,A\nX@y.uz,B', ROLES, 'owner')).toBe('Line 2: X@y.uz appears twice.');
    expect(parseImport('not-an-address,N', ROLES, 'owner')).toBe('Line 1: "not-an-address" is not an e-mail address.');
  });
  it('reports a refused list and hides the page without user.manage', async () => {
    fakeServer({ 'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) } });
    renderAt('/users');
    expect(await screen.findByText('Not permitted')).toBeInTheDocument();
    expect(screen.getByRole('navigation', { name: 'Main' })).not.toHaveTextContent('Users');
  });
});

describe('second factor of another user (FR-IAM-006/1)', () => {
  it('an owner resets it with a reason after confirmation', async () => {
    const s = server([orgUser()], { 'POST /api/v1/users/u-2/factor-reset': { status: 204 } });
    renderAt('/users');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Manage Bobur Teacher' }));
    const dialog = await screen.findByRole('dialog', { name: 'Manage Bobur Teacher' });
    await user.click(within(dialog).getByRole('button', { name: 'Reset second factor…' }));
    expect(within(dialog).getByText(/recovery codes stop working/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Reset second factor' }));
    expect(await within(dialog).findByText('Give a reason; it is recorded in the audit log.')).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/users/u-2/factor-reset')).toHaveLength(0);
    await user.type(within(dialog).getByLabelText('Reason for the reset'), 'Lost the phone');
    await user.click(within(dialog).getByRole('button', { name: 'Reset second factor' }));
    expect(await screen.findByText(/Second factor of Bobur Teacher reset/)).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/users/u-2/factor-reset')[0]?.body).toEqual({ reason: 'Lost the phone' });
  });
});
