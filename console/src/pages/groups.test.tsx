import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { renderAt } from '../test/render';
import { device, error, fakeServer, group, IT_ADMIN, me, page, READ_ONLY } from '../test/server';
import { groupNameProblem } from '../groupName';

describe('group name rule', () => {
  it('follows the server: 1 to 100 characters, no surrounding spaces, no control characters', () => {
    expect(groupNameProblem('Room 101')).toBeNull();
    expect(groupNameProblem('')).not.toBeNull();
    expect(groupNameProblem(' Room')).not.toBeNull();
    expect(groupNameProblem('a\tb')).not.toBeNull();
    expect(groupNameProblem('x'.repeat(101))).not.toBeNull();
    expect(groupNameProblem('x'.repeat(100))).toBeNull();
  });
});

describe('groups', () => {
  it('lists groups with device counts and shows the empty state', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/groups': page([group({ deviceCount: 3 })]),
    });
    renderAt('/groups');
    const row = (await screen.findByRole('link', { name: 'Room 101' })).closest('tr')!;
    expect(within(row).getByText('3')).toBeInTheDocument();
  });

  it('shows the empty state without a create form for a Read-only Operator', async () => {
    fakeServer({ 'GET /api/v1/me': { status: 200, body: me(READ_ONLY) }, 'GET /api/v1/groups': page([]) });
    renderAt('/groups');
    expect(await screen.findByText('No groups yet')).toBeInTheDocument();
    expect(screen.queryByRole('form', { name: 'Create group' })).not.toBeInTheDocument();
  });

  it('checks the name, creates the group and refreshes the list', async () => {
    let created = false;
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/groups': () => page(created ? [group({ name: 'Room 202' })] : []),
      'POST /api/v1/groups': () => {
        created = true;
        return { status: 201, body: group({ name: 'Room 202' }) };
      },
    });
    renderAt('/groups');
    const user = userEvent.setup();
    const input = await screen.findByLabelText('New group name');
    await user.type(input, ' Room 202');
    await user.click(screen.getByRole('button', { name: 'Create group' }));
    expect(screen.getByRole('alert')).toHaveTextContent(/spaces/);
    expect(server.callsTo('POST /api/v1/groups')).toHaveLength(0);
    await user.clear(input);
    await user.type(input, 'Room 202');
    await user.click(screen.getByRole('button', { name: 'Create group' }));
    expect(await screen.findByRole('link', { name: 'Room 202' })).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/groups')[0]?.body).toEqual({ name: 'Room 202' });
  });

  it('reports a used name (409 already_exists)', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/groups': page([group()]),
      'POST /api/v1/groups': error(409, 'already_exists', 'name'),
    });
    renderAt('/groups');
    const user = userEvent.setup();
    await user.type(await screen.findByLabelText('New group name'), 'ROOM 101');
    await user.click(screen.getByRole('button', { name: 'Create group' }));
    expect(await screen.findByText(/already exists/)).toBeInTheDocument();
  });
});

function groupServer(extra: Parameters<typeof fakeServer>[0] = {}, permissions = IT_ADMIN) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(permissions) },
    'GET /api/v1/groups': page([group({ deviceCount: 1, revision: 2 })]),
    'GET /api/v1/devices': (call) =>
      call.query.get('groupId') === 'g-1'
        ? page([device()])
        : page([device(), device({ id: 'd-2', name: 'Lab-PC-02' }), device({ id: 'd-3', name: 'Old-PC', state: 'revoked' })]),
    ...extra,
  });
}

describe('group details', () => {
  it('shows the members from the device list filtered by the group', async () => {
    const server = groupServer();
    renderAt('/groups/g-1');
    expect(await screen.findByRole('heading', { name: 'Room 101' })).toBeInTheDocument();
    expect(await screen.findByRole('link', { name: 'Lab-PC-01' })).toBeInTheDocument();
    expect(server.callsTo('GET /api/v1/devices')[0]?.query.get('groupId')).toBe('g-1');
  });

  it('says so when the group does not exist', async () => {
    groupServer();
    renderAt('/groups/g-unknown');
    expect(await screen.findByText('Group not found')).toBeInTheDocument();
  });

  it('renames with the revision and reports a conflict', async () => {
    const server = groupServer({ 'PATCH /api/v1/groups/g-1': error(409, 'old_revision') });
    renderAt('/groups/g-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Rename…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Rename group' });
    const input = within(dialog).getByLabelText('Name');
    await user.clear(input);
    await user.type(input, 'Room 102');
    await user.click(within(dialog).getByRole('button', { name: 'Save' }));
    expect(await within(dialog).findByText(/Someone else changed this/)).toBeInTheDocument();
    expect(server.callsTo('PATCH /api/v1/groups/g-1')[0]?.body).toEqual({ name: 'Room 102', revision: 2 });
  });

  it('deletes after confirmation and returns to the list', async () => {
    const server = groupServer({
      'DELETE /api/v1/groups/g-1': { status: 204 },
      'GET /api/v1/policies': page([]),
    });
    renderAt('/groups/g-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Delete…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Delete group' });
    expect(within(dialog).getByText(/devices themselves are not changed/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Delete group' }));
    await waitFor(() => expect(screen.getByTestId('location')).toHaveTextContent(/^\/groups$/));
    expect(server.callsTo('DELETE /api/v1/groups/g-1')).toHaveLength(1);
  });

  it('shows the policies the server names for the group, linked to their pages', async () => {
    groupServer({
      'GET /api/v1/groups': page([group({ deviceCount: 1, revision: 2, policies: ['Lab policy'] })]),
      'GET /api/v1/policies': page([{ id: 'p-2', name: 'Lab policy', currentVersion: 2, groups: [{ id: 'g-1', name: 'Room 101' }] }]),
    });
    renderAt('/groups/g-1');
    const card = await screen.findByRole('region', { name: 'Assigned policies' });
    expect(await within(card).findByRole('link', { name: 'Lab policy' })).toHaveAttribute('href', '/policies/p-2');
    expect(within(card).getByText('Version 2')).toBeInTheDocument();
    expect(within(card).getByText(/receive the current version of these policies/)).toBeInTheDocument();
  });

  it('shows the names without links and without asking the policy list when policy.read is missing', async () => {
    const server = groupServer(
      { 'GET /api/v1/groups': page([group({ deviceCount: 1, revision: 2, policies: ['Lab policy'] })]) },
      ['device.read'],
    );
    renderAt('/groups/g-1');
    const card = await screen.findByRole('region', { name: 'Assigned policies' });
    expect(within(card).getByText('Lab policy')).toBeInTheDocument();
    expect(within(card).queryByRole('link')).not.toBeInTheDocument();
    expect(server.callsTo('GET /api/v1/policies')).toHaveLength(0);
  });

  it('says when no policy is assigned', async () => {
    groupServer();
    renderAt('/groups/g-1');
    const card = await screen.findByRole('region', { name: 'Assigned policies' });
    expect(within(card).getByText(/No policy is assigned to this group/)).toBeInTheDocument();
  });

  it('a group with assigned policies is deleted only with confirm=true (FR-DEV-007)', async () => {
    const server = groupServer({
      'GET /api/v1/groups': page([group({ deviceCount: 1, revision: 2, policies: ['Lab policy'] })]),
      'GET /api/v1/policies': page([]),
      'DELETE /api/v1/groups/g-1': { status: 204 },
    });
    renderAt('/groups/g-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Delete…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Delete group' });
    expect(within(dialog).getByText('Lab policy')).toBeInTheDocument();
    const remove = within(dialog).getByRole('button', { name: 'Delete group' });
    expect(remove).toBeDisabled();
    await user.click(within(dialog).getByRole('checkbox', { name: /End the policy assignment/ }));
    await user.click(remove);
    await waitFor(() => expect(screen.getByTestId('location')).toHaveTextContent(/^\/groups$/));
    expect(server.callsTo('DELETE /api/v1/groups/g-1')[0]?.query.get('confirm')).toBe('true');
  });

  it('a policy assigned meanwhile: the server refuses (409 confirm) and the dialog shows it', async () => {
    let assigned = false;
    const server = groupServer({
      'GET /api/v1/groups': () => page([group({ deviceCount: 1, revision: 2, policies: assigned ? ['Exam policy'] : [] })]),
      'GET /api/v1/policies': page([]),
      'DELETE /api/v1/groups/g-1': () => {
        assigned = true;
        return error(409, 'state_conflict', 'confirm');
      },
    });
    renderAt('/groups/g-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Delete…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Delete group' });
    await user.click(within(dialog).getByRole('button', { name: 'Delete group' }));
    expect(await within(dialog).findByText(/assigned to this group in the meantime/)).toBeInTheDocument();
    expect(await within(dialog).findByText('Exam policy')).toBeInTheDocument();
    expect(within(dialog).getByRole('button', { name: 'Delete group' })).toBeDisabled();
    expect(server.callsTo('DELETE /api/v1/groups/g-1')[0]?.query.get('confirm')).toBeNull();
  });

  it('adds devices: only pending or active are offered, preview first, then confirm', async () => {
    const server = groupServer({
      'POST /api/v1/groups/g-1/members': (call) => ({
        status: 200,
        body: { affectedPolicies: [], affectedDevices: 1, changed: !(call.body as { previewOnly?: boolean }).previewOnly },
      }),
    });
    renderAt('/groups/g-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Add devices…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Add devices to Room 101' });
    expect(await within(dialog).findByLabelText(/Lab-PC-02/)).toBeInTheDocument();
    expect(within(dialog).queryByLabelText(/Old-PC/)).not.toBeInTheDocument();
    await user.click(within(dialog).getByLabelText(/Lab-PC-02/));
    await user.click(within(dialog).getByRole('button', { name: 'Preview (1)' }));
    expect(await within(dialog).findByText(/1 device would change/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Confirm' }));
    expect(await screen.findByText('1 added to Room 101.')).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/groups/g-1/members').map((c) => c.body)).toEqual([
      { add: ['d-2'], previewOnly: true },
      { add: ['d-2'] },
    ]);
  });

  it('shows the refusal of an ended device (409 state_conflict)', async () => {
    groupServer({ 'POST /api/v1/groups/g-1/members': error(409, 'state_conflict', 'add') });
    renderAt('/groups/g-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Add devices…' }));
    const dialog = await screen.findByRole('dialog');
    await user.click(await within(dialog).findByLabelText(/Lab-PC-02/));
    await user.click(within(dialog).getByRole('button', { name: 'Preview (1)' }));
    expect(await within(dialog).findByText(/current state does not permit/)).toBeInTheDocument();
  });

  it('removes selected members after a preview of the effect (AC-09.2)', async () => {
    const server = groupServer({
      'POST /api/v1/groups/g-1/members': (call) => ({
        status: 200,
        body: { affectedPolicies: [], affectedDevices: 1, changed: !(call.body as { previewOnly?: boolean }).previewOnly },
      }),
    });
    renderAt('/groups/g-1');
    const user = userEvent.setup();
    await user.click(await screen.findByLabelText('Select Lab-PC-01'));
    await user.click(screen.getByRole('button', { name: 'Remove 1 selected…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Remove from group' });
    expect(await within(dialog).findByText(/1 device would change\. Affected policies: none/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Remove' }));
    expect(await screen.findByText('1 removed from Room 101.')).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/groups/g-1/members').map((c) => c.body)).toEqual([
      { remove: ['d-1'], previewOnly: true },
      { remove: ['d-1'] },
    ]);
  });

  it('names the policies that the removed devices are no longer meant to receive', async () => {
    groupServer({
      'POST /api/v1/groups/g-1/members': { status: 200, body: { affectedPolicies: ['Lab policy'], affectedDevices: 1, changed: false } },
    });
    renderAt('/groups/g-1');
    const user = userEvent.setup();
    await user.click(await screen.findByLabelText('Select Lab-PC-01'));
    await user.click(screen.getByRole('button', { name: 'Remove 1 selected…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Remove from group' });
    expect(await within(dialog).findByText(/no longer meant to receive Lab policy through this group/)).toBeInTheDocument();
  });

  it('does not offer Remove while the preview failed', async () => {
    groupServer({ 'POST /api/v1/groups/g-1/members': error(409, 'state_conflict', 'add') });
    renderAt('/groups/g-1');
    const user = userEvent.setup();
    await user.click(await screen.findByLabelText('Select Lab-PC-01'));
    await user.click(screen.getByRole('button', { name: 'Remove 1 selected…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Remove from group' });
    await within(dialog).findByRole('alert');
    expect(within(dialog).getByRole('button', { name: 'Remove' })).toBeDisabled();
  });

  it('hides member changes from a Read-only Operator', async () => {
    groupServer({}, READ_ONLY);
    renderAt('/groups/g-1');
    await screen.findByRole('link', { name: 'Lab-PC-01' });
    expect(screen.queryByRole('button', { name: /Add devices|Rename|Delete/ })).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Select Lab-PC-01')).not.toBeInTheDocument();
  });
});
