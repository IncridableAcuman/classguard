import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { Policy } from '../api/types';
import { renderAt } from '../test/render';
import { error, fakeServer, group, IT_ADMIN, me, page, READ_ONLY } from '../test/server';
import { lockProblem, policyNameProblem } from '../policyText';

function policy(overrides: Partial<Policy> = {}): Policy {
  return {
    id: 'p-1',
    name: 'Lab policy',
    state: 'active',
    currentVersion: null,
    draft: { settings: { firewall: true, screenLockMinutes: 10 }, changedAt: '2026-12-25T09:00:00Z', changedBy: 'Aziza Admin', published: false },
    versions: [],
    groups: [],
    createdAt: '2026-12-25T08:00:00Z',
    archivedAt: null,
    revision: 2,
    ...overrides,
  };
}

const published = (overrides: Partial<Policy> = {}) =>
  policy({
    currentVersion: 2,
    draft: { settings: { firewall: true, screenLockMinutes: 10 }, changedAt: '2026-12-25T09:00:00Z', changedBy: 'Aziza Admin', published: true },
    versions: [
      { version: 2, settings: { firewall: true, screenLockMinutes: 10 }, publishedAt: '2026-12-25T09:30:00Z',
        publishedBy: { id: 'u-2', name: 'Olim Owner' }, restoredFrom: null,
        changes: [{ setting: 'screenLockMinutes', before: 5, after: 10 }] },
      { version: 1, settings: { firewall: true, screenLockMinutes: 5 }, publishedAt: '2026-12-25T09:10:00Z',
        publishedBy: { id: 'u-1', name: 'Aziza Admin' }, restoredFrom: null,
        changes: [{ setting: 'firewall', before: null, after: true }, { setting: 'screenLockMinutes', before: null, after: 5 }] },
    ],
    revision: 5,
    ...overrides,
  });

function policyServer(current: Policy, extra: Parameters<typeof fakeServer>[0] = {}, permissions = IT_ADMIN) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(permissions) },
    'GET /api/v1/policies/p-1': { status: 200, body: current },
    'GET /api/v1/audit-events': page([]),
    ...extra,
  });
}

describe('policy input rules', () => {
  it('follow the server', () => {
    expect(policyNameProblem('Lab')).toBeNull();
    expect(policyNameProblem(' Lab')).not.toBeNull();
    expect(policyNameProblem('x'.repeat(101))).not.toBeNull();
    expect(lockProblem('')).toBeNull();
    expect(lockProblem('60')).toBeNull();
    expect(lockProblem('0')).not.toBeNull();
    expect(lockProblem('61')).not.toBeNull();
    expect(lockProblem('5.5')).not.toBeNull();
  });
});

describe('policy list', () => {
  it('shows published version and groups, and the create form only with policy.manage', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me(READ_ONLY) },
      'GET /api/v1/policies': page([
        { id: 'p-1', name: 'Lab policy', currentVersion: 3, groups: [{ id: 'g-1', name: 'Room 101' }] },
        { id: 'p-2', name: 'Draft one', currentVersion: null, groups: [] },
      ]),
    });
    renderAt('/policies');
    const row = (await screen.findByRole('link', { name: 'Lab policy' })).closest('tr')!;
    expect(within(row).getByText('Version 3')).toBeInTheDocument();
    expect(within(row).getByText('Room 101')).toBeInTheDocument();
    const draft = screen.getByRole('link', { name: 'Draft one' }).closest('tr')!;
    expect(within(draft).getByText('Draft only')).toBeInTheDocument();
    expect(within(draft).getByText('Not assigned')).toBeInTheDocument();
    expect(screen.queryByRole('form', { name: 'Create policy' })).not.toBeInTheDocument();
  });

  it('creates a draft and opens it; a used name is explained', async () => {
    let used = true;
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/policies': page([]),
      'POST /api/v1/policies': () => (used ? (used = false, error(409, 'already_exists', 'name')) : { status: 201, body: policy() }),
      'GET /api/v1/policies/p-1': { status: 200, body: policy() },
      'GET /api/v1/audit-events': page([]),
    });
    renderAt('/policies');
    const user = userEvent.setup();
    const form = await screen.findByRole('form', { name: 'Create policy' });
    await user.type(within(form).getByLabelText('New policy name'), 'Lab policy');
    await user.click(within(form).getByRole('button', { name: 'Create draft' }));
    expect(await within(form).findByText(/already exists/)).toBeInTheDocument();
    await user.click(within(form).getByRole('button', { name: 'Create draft' }));
    await waitFor(() => expect(screen.getByTestId('location')).toHaveTextContent('/policies/p-1'));
    expect(server.callsTo('POST /api/v1/policies')[1]?.body).toEqual({
      name: 'Lab policy',
      settings: { firewall: null, screenLockMinutes: null },
    });
  });

  it('is refused without policy.read', async () => {
    fakeServer({ 'GET /api/v1/me': { status: 200, body: me(['device.read']) } });
    renderAt('/policies');
    expect(await screen.findByText('Not permitted')).toBeInTheDocument();
  });
});

describe('policy details', () => {
  it('keeps created, published, assigned, delivered and applied apart', async () => {
    policyServer(published({ groups: [{ id: 'g-1', name: 'Room 101' }] }));
    renderAt('/policies/p-1');
    const status = await screen.findByRole('region', { name: 'Where this policy stands' });
    expect(within(status).getByText('Version 2')).toBeInTheDocument();
    expect(within(status).getByText('1 group')).toBeInTheDocument();
    expect(within(status).getByText('With the signed rules of each computer')).toBeInTheDocument();
    expect(within(status).getByText('See the results on computers below')).toBeInTheDocument();
    expect(screen.queryByText(/delivered successfully|applied successfully/i)).not.toBeInTheDocument();
  });

  it('says delivery waits while no group is assigned', async () => {
    policyServer(published());
    renderAt('/policies/p-1');
    const status = await screen.findByRole('region', { name: 'Where this policy stands' });
    expect(within(status).getByText('Needs a published version and a group')).toBeInTheDocument();
    expect(within(status).getByText('No computer gets it yet')).toBeInTheDocument();
  });

  it('lists the results on computers with the SRS terms and filters them (FR-POL-004, D-153)', async () => {
    const server = policyServer(published({ groups: [{ id: 'g-1', name: 'Room 101' }] }), {
      'GET /api/v1/policies/p-1/results': (call) => ({
        status: 200,
        body: {
          currentVersion: 2,
          nextCursor: null,
          items: call.query.get('result') === 'failed'
            ? [{ deviceId: 'd-1', deviceName: 'PC-01', setting: 'firewall', result: 'failed', reason: 'failed: remote access would be blocked (sshd)', version: 2, time: '2026-12-27T09:00:00Z' }]
            : [
                { deviceId: 'd-1', deviceName: 'PC-01', setting: 'firewall', result: 'failed', reason: 'failed: remote access would be blocked (sshd)', version: 2, time: '2026-12-27T09:00:00Z' },
                { deviceId: 'd-2', deviceName: 'PC-02', setting: 'screenLockMinutes', result: 'applied', reason: null, version: 1, time: '2026-12-27T08:00:00Z' },
                { deviceId: 'd-3', deviceName: 'PC-03', setting: 'firewall', result: 'pending', reason: null, version: null, time: null },
              ],
        },
      }),
    });
    renderAt('/policies/p-1');
    const card = await screen.findByRole('region', { name: 'Results on computers' });
    expect(await within(card).findByRole('link', { name: 'PC-01' })).toHaveAttribute('href', '/devices/d-1');
    expect(within(card).getByText('failed: remote access would be blocked (sshd)')).toBeInTheDocument();
    const table = within(card).getByRole('table');
    expect(within(table).getByText('Applied')).toBeInTheDocument();
    expect(within(table).getByText('Pending')).toBeInTheDocument();
    expect(within(card).getByText(/not the current version yet/)).toBeInTheDocument();
    await userEvent.selectOptions(within(card).getByLabelText('Result'), 'failed');
    await waitFor(() => expect(within(card).queryByText('PC-02')).not.toBeInTheDocument());
    expect(server.callsTo('GET /api/v1/policies/p-1/results').at(-1)?.query.get('result')).toBe('failed');
  });

  it('shows versions newest first with author, time and what changed', async () => {
    policyServer(published());
    renderAt('/policies/p-1');
    const table = await screen.findByRole('table');
    const rows = within(table).getAllByRole('row').slice(1);
    if (!rows[0] || !rows[1]) throw new Error('two versions expected');
    expect(rows[0]).toHaveTextContent('2');
    expect(rows[0]).toHaveTextContent('Olim Owner');
    expect(rows[0]).toHaveTextContent('Screen lock: After 5 min → After 10 min');
    expect(rows[1]).toHaveTextContent('Firewall: Not managed → On');
    expect(within(rows[1]).getByRole('button', { name: 'Restore…' })).toBeInTheDocument();
    expect(within(rows[0]).queryByRole('button', { name: 'Restore…' })).not.toBeInTheDocument();
  });

  it('saves the draft with the revision; publish waits for the save', async () => {
    const server = policyServer(policy(), {
      'PATCH /api/v1/policies/p-1': { status: 200, body: policy({ revision: 3 }) },
    });
    renderAt('/policies/p-1');
    const user = userEvent.setup();
    const lock = await screen.findByLabelText('Screen lock minutes');
    await user.clear(lock);
    await user.type(lock, '61');
    expect(screen.getByRole('button', { name: 'Publish…' })).toBeDisabled();
    await user.click(screen.getByRole('button', { name: 'Save draft' }));
    expect(await screen.findByText(/whole minutes from 1 to 60/)).toBeInTheDocument();
    expect(server.callsTo('PATCH /api/v1/policies/p-1')).toHaveLength(0);
    await user.clear(lock);
    await user.type(lock, '15');
    await user.click(screen.getByRole('checkbox', { name: 'Turn the firewall on' }));
    await user.click(screen.getByRole('button', { name: 'Save draft' }));
    await waitFor(() => expect(server.callsTo('PATCH /api/v1/policies/p-1')).toHaveLength(1));
    expect(server.callsTo('PATCH /api/v1/policies/p-1')[0]?.body).toEqual({
      name: 'Lab policy',
      settings: { firewall: null, screenLockMinutes: 15 },
      revision: 2,
    });
  });

  it('reports a second editor (409 old_revision) and reloads', async () => {
    const server = policyServer(policy(), { 'PATCH /api/v1/policies/p-1': error(409, 'old_revision', 'revision') });
    renderAt('/policies/p-1');
    const user = userEvent.setup();
    const lock = await screen.findByLabelText('Screen lock minutes');
    await user.clear(lock);
    await user.type(lock, '20');
    await user.click(screen.getByRole('button', { name: 'Save draft' }));
    expect(await screen.findByText(/Someone else changed this/)).toBeInTheDocument();
    await waitFor(() => expect(server.callsTo('GET /api/v1/policies/p-1').length).toBeGreaterThan(1));
  });

  it('publishes after confirmation and explains a refused verification', async () => {
    let refuse = true;
    const server = policyServer(policy(), {
      'POST /api/v1/policies/p-1/versions': () =>
        refuse ? (refuse = false, error(403, 'verification_required')) : { status: 201, body: { version: 1, revision: 3 } },
    });
    renderAt('/policies/p-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Publish…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Publish draft' });
    expect(within(dialog).getByText(/can never be changed/)).toBeInTheDocument();
    expect(within(dialog).getByText(/not assigned, so no device is meant to receive it/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Publish version 1' }));
    expect(await within(dialog).findByText(/Second-factor verification required/)).toBeInTheDocument();
    expect(within(dialog).getByText(/Nothing was changed/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Publish version 1' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(server.callsTo('POST /api/v1/policies/p-1/versions')[1]?.body).toEqual({ revision: 2 });
  });

  it('restores an earlier version as a new version', async () => {
    const server = policyServer(published(), {
      'POST /api/v1/policies/p-1/versions': { status: 201, body: { version: 3, revision: 6 } },
    });
    renderAt('/policies/p-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Restore…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Restore version 1' });
    expect(within(dialog).getByText(/Screen lock after 5 min/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Publish version 3' }));
    await waitFor(() => expect(server.callsTo('POST /api/v1/policies/p-1/versions')).toHaveLength(1));
    expect(server.callsTo('POST /api/v1/policies/p-1/versions')[0]?.body).toEqual({ restoreVersion: 1 });
  });

  it('assigns: needs a published version, previews per system, then confirms', async () => {
    const server = policyServer(published(), {
      'GET /api/v1/groups': page([group({ deviceCount: 3 }), group({ id: 'g-2', name: 'Room 102', deviceCount: 1 })]),
      'PUT /api/v1/policies/p-1/assignments': (call) => {
        const preview = (call.body as { previewOnly: boolean }).previewOnly;
        return { status: 200, body: { affectedDevices: { linux: 2, windows: 1 }, totalDevices: 3,
          groups: [{ id: 'g-1', name: 'Room 101' }], changed: !preview } };
      },
    });
    renderAt('/policies/p-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Change…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Assign Lab policy' });
    await user.click(await within(dialog).findByRole('checkbox', { name: /Room 101/ }));
    expect(within(dialog).queryByRole('button', { name: 'Confirm assignment' })).not.toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Preview' }));
    expect(await within(dialog).findByText('3 devices would be meant to receive this policy')).toBeInTheDocument();
    expect(within(dialog).getByText('Linux: 2')).toBeInTheDocument();
    expect(within(dialog).getByText('Windows: 1')).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Confirm assignment' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(server.callsTo('PUT /api/v1/policies/p-1/assignments').map((c) => c.body)).toEqual([
      { groupIds: ['g-1'], previewOnly: true },
      { groupIds: ['g-1'], previewOnly: false },
    ]);
  });

  it('does not overwrite assignments changed by someone else after the dialog opened (PA-36 open)', async () => {
    let reads = 0;
    const server = policyServer(published(), {
      'GET /api/v1/policies/p-1': () => {
        reads += 1;
        return { status: 200, body: reads === 1 ? published() : published({ groups: [{ id: 'g-2', name: 'Room 102' }] }) };
      },
      'GET /api/v1/groups': page([group(), group({ id: 'g-2', name: 'Room 102' })]),
      'PUT /api/v1/policies/p-1/assignments': { status: 200, body: { affectedDevices: {}, totalDevices: 0, groups: [], changed: false } },
    });
    renderAt('/policies/p-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Change…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Assign Lab policy' });
    await user.click(await within(dialog).findByRole('checkbox', { name: /Room 101/ }));
    await user.click(within(dialog).getByRole('button', { name: 'Preview' }));
    await user.click(await within(dialog).findByRole('button', { name: 'Confirm assignment' }));
    expect(await within(dialog).findByText(/Someone else changed the assignments/)).toBeInTheDocument();
    // Only the preview went to the server; the real change was not sent.
    expect(server.callsTo('PUT /api/v1/policies/p-1/assignments').map((c) => (c.body as { previewOnly: boolean }).previewOnly)).toEqual([true]);
  });

  it('cannot assign a policy without a published version', async () => {
    policyServer(policy());
    renderAt('/policies/p-1');
    expect(await screen.findByRole('button', { name: 'Change…' })).toBeDisabled();
    expect(screen.getByText(/A published version is needed before assigning/)).toBeInTheDocument();
  });

  it('a refused assignment change explains verification and keeps the dialog', async () => {
    policyServer(published(), {
      'GET /api/v1/groups': page([group()]),
      'PUT /api/v1/policies/p-1/assignments': (call) =>
        (call.body as { previewOnly: boolean }).previewOnly
          ? { status: 200, body: { affectedDevices: {}, totalDevices: 0, groups: [], changed: false } }
          : error(403, 'verification_required'),
    });
    renderAt('/policies/p-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Change…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Assign Lab policy' });
    await within(dialog).findByRole('checkbox', { name: /Room 101/ });
    await user.click(within(dialog).getByRole('button', { name: 'Preview' }));
    await user.click(await within(dialog).findByRole('button', { name: 'Confirm assignment' }));
    expect(await within(dialog).findByText(/Second-factor verification required/)).toBeInTheDocument();
  });

  it('archive is blocked while assigned and works without assignments', async () => {
    policyServer(published({ groups: [{ id: 'g-1', name: 'Room 101' }] }));
    renderAt('/policies/p-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Archive…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Archive policy' });
    expect(within(dialog).getByText(/Remove all assignments before archiving/)).toBeInTheDocument();
    expect(within(dialog).getByRole('button', { name: 'Archive policy' })).toBeDisabled();
  });

  it('archives and returns to the list', async () => {
    const server = policyServer(published(), {
      'DELETE /api/v1/policies/p-1': { status: 204 },
      'GET /api/v1/policies': page([]),
    });
    renderAt('/policies/p-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Archive…' }));
    await user.click(within(screen.getByRole('dialog', { name: 'Archive policy' })).getByRole('button', { name: 'Archive policy' }));
    await waitFor(() => expect(screen.getByTestId('location')).toHaveTextContent(/^\/policies$/));
    expect(server.callsTo('DELETE /api/v1/policies/p-1')).toHaveLength(1);
  });

  it('a Read-only Operator sees the policy without any change control', async () => {
    policyServer(published(), {}, READ_ONLY);
    renderAt('/policies/p-1');
    expect(await screen.findByRole('heading', { name: 'Lab policy' })).toBeInTheDocument();
    expect(screen.getByRole('region', { name: 'Draft' })).toHaveTextContent('Firewall on · Screen lock after 10 min');
    for (const name of ['Archive…', 'Publish…', 'Save draft', 'Change…', 'Restore…']) {
      expect(screen.queryByRole('button', { name })).not.toBeInTheDocument();
    }
  });

  it('an archived policy is read-only and says so', async () => {
    policyServer(published({ state: 'archived', archivedAt: '2026-12-25T11:00:00Z' }));
    renderAt('/policies/p-1');
    expect(await screen.findByText('Archived')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Save draft' })).not.toBeInTheDocument();
  });

  it('an unknown or foreign policy is not found', async () => {
    fakeServer({ 'GET /api/v1/me': { status: 200, body: me() }, 'GET /api/v1/policies/p-1': error(404, 'not_found') });
    renderAt('/policies/p-1');
    expect(await screen.findByText('Policy not found')).toBeInTheDocument();
  });
});
