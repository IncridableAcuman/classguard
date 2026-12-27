import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { renderAt } from '../test/render';
import { details, error, fakeServer, group, IT_ADMIN, me, page, READ_ONLY } from '../test/server';
import type { DeviceDetails } from '../api/types';

function serve(device: DeviceDetails | (() => unknown), permissions = IT_ADMIN, extra: Parameters<typeof fakeServer>[0] = {}) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(permissions) },
    'GET /api/v1/devices/d-1': typeof device === 'function' ? (device as never) : { status: 200, body: device },
    'GET /api/v1/devices/d-1/events': page([
      { id: 'e-1', time: '2026-12-24T10:00:00Z', type: 'ownership_changed', summary: 'Ownership type set to corporate' },
    ]),
    'GET /api/v1/audit-events': page([
      {
        id: 'a-1', time: '2026-12-24T10:00:00Z', actor: { kind: 'user', id: 'u-1', name: 'Aziza Admin' },
        action: 'device.ownership_changed', target: { kind: 'device', id: 'd-1', name: 'Lab-PC-01' },
        result: 'success', address: '127.0.0.1', chainValue: 'x',
      },
    ]),
    'GET /api/v1/groups': page([group()]),
    'GET /api/v1/devices/d-1/inventory': { status: 200, body: { inventory: null } },
    'GET /api/v1/devices/d-1/software': { status: 200, body: { software: null } },
    'GET /api/v1/unwanted-software': { status: 200, body: { items: [] } },
    'GET /api/v1/devices/d-1/tasks': { status: 200, body: { items: [], catalog: [] } },
    'GET /api/v1/devices/d-1/effective-rules': { status: 200, body: { checksum: 'c'.repeat(64), keyId: null, signed: false, content: { room: null, timeZone: 'Asia/Tashkent', outsideLessons: null, lessons: [], ruleSets: {} } } },
    ...extra,
  });
}

describe('device details', () => {
  it('shows the managed settings, their source policies and the result on the computer (D-240, D-152)', async () => {
    serve(details(), IT_ADMIN, {
      'GET /api/v1/devices/d-1/effective-rules': { status: 200, body: { checksum: 'c'.repeat(64), keyId: 'k', signed: true, content: {
        room: null, timeZone: 'Asia/Tashkent', outsideLessons: null, lessons: [], ruleSets: {},
        settings: {
          firewall: { value: true, sources: [{ policyId: 'p-1', name: 'Alpha', version: 2 }, { policyId: 'p-2', name: 'Zeta', version: 1 }] },
          screenLockMinutes: { value: 5, sources: [{ policyId: 'p-1', name: 'Alpha', version: 2 }] },
        },
      } } },
      'GET /api/v1/devices/d-1/setting-results': { status: 200, body: { items: [
        { setting: 'firewall', result: 'failed', reason: 'failed: remote access would be blocked (sshd)', checksum: 'c'.repeat(64), policyId: 'p-1', policyVersion: 2, time: '2026-12-27T09:00:00Z', receivedAt: '2026-12-27T09:00:01Z' },
        { setting: 'screenLockMinutes', result: 'applied', reason: null, checksum: 'b'.repeat(64), policyId: 'p-1', policyVersion: 1, time: '2026-12-27T08:00:00Z', receivedAt: '2026-12-27T08:00:01Z' },
      ] } },
    });
    renderAt('/devices/d-1');
    const card = await screen.findByRole('region', { name: 'Device settings from policies' });
    const firewall = await within(card).findByTestId('setting-firewall');
    expect(within(firewall).getAllByRole('link').map((l) => l.textContent)).toEqual(['Alpha', 'Zeta']);
    expect(within(firewall).getByText('Failed')).toBeInTheDocument();
    expect(within(firewall).getByText('failed: remote access would be blocked (sshd)')).toBeInTheDocument();
    const lock = within(card).getByTestId('setting-screenLockMinutes');
    expect(within(lock).getByText('After 5 min')).toBeInTheDocument();
    expect(within(lock).getByText('Applied')).toBeInTheDocument();
    expect(within(lock).getByText(/For older rules/)).toBeInTheDocument();
  });

  it('says when no policy manages a setting of the computer', async () => {
    serve(details());
    renderAt('/devices/d-1');
    const card = await screen.findByRole('region', { name: 'Device settings from policies' });
    expect(await within(card).findByText('No policy manages a setting of this computer.')).toBeInTheDocument();
  });

  it('shows identity, lifecycle, ownership, groups and honest "not reported" states', async () => {
    serve(details({ groups: [{ id: 'g-1', name: 'Room 101' }] }));
    renderAt('/devices/d-1');
    expect(await screen.findByRole('heading', { name: 'Lab-PC-01', level: 1 })).toBeInTheDocument();
    expect(screen.getByText('d-1')).toBeInTheDocument();
    expect(screen.getByText('Linux 24.04')).toBeInTheDocument();
    expect(screen.getByText('Corporate')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Room 101' })).toHaveAttribute('href', '/groups/g-1');
    expect(await screen.findByTestId('inventory-none')).toHaveTextContent(/Not reported yet/);
    expect(await screen.findByTestId('software-none')).toHaveTextContent(/Not reported yet/);
    // Key protection is not reported by this device: no invented value.
    expect(screen.getAllByText('Not reported').length).toBeGreaterThan(0);
  });

  it('shows the account signed in now and warns about an administrator account (D-173, D-174)', async () => {
    serve(details({ session: { account: 'PC12\\teacher', administrator: true } }));
    renderAt('/devices/d-1');
    expect(await screen.findByRole('heading', { name: 'Lab-PC-01', level: 1 })).toBeInTheDocument();
    const card = screen.getByRole('heading', { name: 'Connection' }).closest('.card') as HTMLElement;
    expect(within(card).getByText('PC12\\teacher')).toBeInTheDocument();
    expect(within(card).getByText('Administrator')).toBeInTheDocument();
    expect(within(card).getByText(/can stop the agent/)).toBeInTheDocument();
  });

  it('says nobody is reported when no account is signed in', async () => {
    serve(details({ session: null }));
    renderAt('/devices/d-1');
    expect(await screen.findByRole('heading', { name: 'Lab-PC-01', level: 1 })).toBeInTheDocument();
    expect(screen.getByText('Nobody reported')).toBeInTheDocument();
    expect(screen.queryByText('Administrator')).not.toBeInTheDocument();
  });

  it('shows a pending device with its credential metadata and never a key', async () => {
    const fingerprint = '9f'.repeat(32);
    serve(details({
      state: 'pending', connection: 'never_connected', lastSeen: null, activatedAt: null, keyProtection: 'file',
      credential: {
        fingerprint, state: 'valid', startedAt: '2026-12-26T10:00:00Z', expiresAt: '2027-03-26T10:00:00Z',
        firstUsedAt: null, endedAt: null, endReason: null, keyProtection: 'file',
      },
    }));
    renderAt('/devices/d-1');
    expect(await screen.findByRole('heading', { name: 'Lab-PC-01', level: 1 })).toBeInTheDocument();
    expect(screen.getByRole('note')).toHaveTextContent(/Enrolled, waiting for the first contact/);
    const card = screen.getByRole('heading', { name: 'Credential' }).closest('.card') as HTMLElement;
    expect(within(card).getByText('Valid')).toBeInTheDocument();
    expect(within(card).getByLabelText('Key fingerprint')).toHaveTextContent(fingerprint);
    expect(within(card).getByText('Not yet')).toBeInTheDocument();
    expect(card).not.toHaveTextContent(/PRIVATE KEY|BEGIN/);
  });

  it('shows an ended credential with its reason after revocation', async () => {
    serve(details({
      state: 'revoked', revokedAt: '2026-12-26T11:00:00Z',
      credential: {
        fingerprint: 'ab'.repeat(32), state: 'ended', startedAt: '2026-12-26T10:00:00Z',
        expiresAt: '2027-03-26T10:00:00Z', firstUsedAt: null, endedAt: '2026-12-26T11:00:00Z',
        endReason: 'revoked', keyProtection: null,
      },
    }));
    renderAt('/devices/d-1');
    const heading = await screen.findByRole('heading', { name: 'Credential' });
    const card = heading.closest('.card') as HTMLElement;
    expect(card.querySelector('.badge-credential-ended')).toHaveTextContent('Ended');
    expect(within(card).getByText(/\(revoked\)/)).toBeInTheDocument();
    expect(screen.queryByText(/waiting for the first contact/)).not.toBeInTheDocument();
  });

  it('reads the history, newest first, with a type filter and "Show more"', async () => {
    const server = serve(details());
    server.set('GET /api/v1/devices/d-1/events', (call) =>
      call.query.get('cursor') === 'n2'
        ? page([{ id: 'e-0', time: '2026-12-20T10:00:00Z', type: 'revoked', summary: 'Older entry' }])
        : page([{ id: 'e-1', time: '2026-12-24T10:00:00Z', type: 'ownership_changed', summary: 'Newest entry' }], 'n2'),
    );
    renderAt('/devices/d-1');
    const history = await screen.findByRole('region', { name: 'History' });
    expect(await within(history).findByText('Newest entry')).toBeInTheDocument();
    const user = userEvent.setup();
    await user.click(within(history).getByRole('button', { name: 'Show more' }));
    expect(await within(history).findByText('Older entry')).toBeInTheDocument();
    await user.selectOptions(within(history).getByLabelText('Event type'), 'revoked');
    await waitFor(() => expect(server.callsTo('GET /api/v1/devices/d-1/events').at(-1)!.query.get('type')).toBe('revoked'));
  });

  it('shows who acted from the audit log only with audit.read', async () => {
    serve(details());
    renderAt('/devices/d-1');
    const audit = await screen.findByRole('region', { name: 'Audit trail' });
    expect(await within(audit).findByText('Aziza Admin')).toBeInTheDocument();
  });

  it('hides every change button from a Read-only Operator', async () => {
    const server = serve(details(), READ_ONLY);
    renderAt('/devices/d-1');
    await screen.findByRole('heading', { name: 'Lab-PC-01', level: 1 });
    for (const name of [/Revoke/, /Retire/, /Change/, /Add to group/]) {
      expect(screen.queryByRole('button', { name })).not.toBeInTheDocument();
    }
    expect(screen.queryByRole('region', { name: 'Audit trail' })).not.toBeInTheDocument();
    expect(server.callsTo('GET /api/v1/audit-events')).toHaveLength(0);
  });

  it('answers 404 for an unknown or foreign device', async () => {
    serve(() => error(404, 'not_found'));
    renderAt('/devices/d-1');
    expect(await screen.findByText('Device not found')).toBeInTheDocument();
  });

  it('requires a reason before revoking', async () => {
    const server = serve(details());
    renderAt('/devices/d-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Revoke…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Revoke device' });
    expect(within(dialog).getByText(/every credential of the device ends/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Revoke device' }));
    expect(within(dialog).getByRole('alert')).toHaveTextContent('Enter a reason.');
    expect(server.callsTo('POST /api/v1/devices/d-1/revoke')).toHaveLength(0);
  });

  it('shows 403 verification_required as a refusal, never as success (B-8)', async () => {
    const server = serve(details(), IT_ADMIN, {
      'POST /api/v1/devices/d-1/revoke': error(403, 'verification_required'),
    });
    renderAt('/devices/d-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Revoke…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Revoke device' });
    await user.type(within(dialog).getByLabelText(/Reason/), 'Laptop lost');
    await user.click(within(dialog).getByRole('button', { name: 'Revoke device' }));
    expect(await within(dialog).findByText(/Second-factor verification required/)).toBeInTheDocument();
    expect(within(dialog).getByText(/Nothing was changed/)).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/devices/d-1/revoke')[0]?.body).toEqual({ reason: 'Laptop lost' });
    expect(screen.queryByText(/is revoked/)).not.toBeInTheDocument();
    expect(screen.getAllByText('Active').length).toBeGreaterThan(0);
  });

  it('after a successful revoke, loads the device and the history again', async () => {
    let revoked = false;
    const server = serve(() => ({
      status: 200,
      body: revoked ? details({ state: 'revoked', revokedAt: '2026-12-25T10:00:00Z' }) : details(),
    }), IT_ADMIN, {
      'POST /api/v1/devices/d-1/revoke': () => {
        revoked = true;
        return { status: 200, body: { state: 'revoked', retirementRequestedAt: null, revision: 4 } };
      },
    });
    renderAt('/devices/d-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Revoke…' }));
    await user.type(screen.getByLabelText(/Reason/), 'Stolen');
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Revoke device' }));
    expect(await screen.findByText('Lab-PC-01 is revoked.')).toBeInTheDocument();
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Revoke…' })).not.toBeInTheDocument());
    expect(screen.getByRole('button', { name: 'Retire…' })).toBeInTheDocument();
    expect(server.callsTo('GET /api/v1/devices/d-1/events').length).toBeGreaterThanOrEqual(2);
  });

  it('explains retirement of a revoked device and handles verification_required', async () => {
    serve(details({ state: 'revoked', revokedAt: '2026-12-24T10:00:00Z' }), IT_ADMIN, {
      'POST /api/v1/devices/d-1/retire': error(403, 'verification_required'),
    });
    renderAt('/devices/d-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Retire…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Retire device' });
    expect(within(dialog).getByText(/retired at once without contact/)).toBeInTheDocument();
    await user.type(within(dialog).getByLabelText(/Reason/), 'Disposed');
    await user.click(within(dialog).getByRole('button', { name: 'Retire device' }));
    expect(await within(dialog).findByText(/Second-factor verification required/)).toBeInTheDocument();
  });

  it('closes a dialog with Escape', async () => {
    serve(details());
    renderAt('/devices/d-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Retire…' }));
    expect(screen.getByRole('dialog')).toBeInTheDocument();
    await user.keyboard('{Escape}');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('changes the ownership type after confirmation, with the revision', async () => {
    const server = serve(details(), IT_ADMIN, {
      'PATCH /api/v1/devices/d-1': { status: 200, body: details({ revision: 3 }) },
    });
    renderAt('/devices/d-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Change…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Ownership type' });
    expect(within(dialog).getByLabelText(/BYOD/)).toBeDisabled();
    expect(within(dialog).getByLabelText(/Kiosk/)).toBeDisabled();
    await user.click(within(dialog).getByRole('button', { name: 'Continue' }));
    expect(within(dialog).getByText(/Press Save again to confirm/)).toBeInTheDocument();
    expect(server.callsTo('PATCH /api/v1/devices/d-1')).toHaveLength(0);
    await user.click(within(dialog).getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('Ownership of Lab-PC-01 saved.')).toBeInTheDocument();
    expect(server.callsTo('PATCH /api/v1/devices/d-1')[0]?.body).toEqual({ ownership: 'corporate', revision: 3 });
  });

  it('reports an ownership change made by someone else (409 old_revision) and reloads', async () => {
    const server = serve(details(), IT_ADMIN, { 'PATCH /api/v1/devices/d-1': error(409, 'old_revision') });
    renderAt('/devices/d-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Change…' }));
    await user.click(screen.getByRole('button', { name: 'Continue' }));
    await user.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText(/Someone else changed this/)).toBeInTheDocument();
    await waitFor(() => expect(server.callsTo('GET /api/v1/devices/d-1').length).toBeGreaterThanOrEqual(2));
  });

  it('adds the device to a group after showing the affected policies (FR-DEV-007 AC-09.2)', async () => {
    const server = serve(details(), IT_ADMIN, {
      'POST /api/v1/groups/g-1/members': (call) => ({ status: 200, body: {
        affectedPolicies: ['Exam rules'], affectedDevices: 1, changed: !(call.body as { previewOnly?: boolean }).previewOnly } }),
    });
    renderAt('/devices/d-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Add to group…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Add to group' });
    await user.selectOptions(await within(dialog).findByLabelText('Group'), 'g-1');
    expect(await within(dialog).findByText(/Affected policies: Exam rules\./)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Add' }));
    expect(await screen.findByText('Lab-PC-01 added to the group.')).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/groups/g-1/members').map((c) => c.body)).toEqual([
      { add: ['d-1'], previewOnly: true }, { add: ['d-1'] },
    ]);
  });

  it('reads the device again every 30 seconds (FR-ADM-001/3)', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    try {
      const server = serve(details(), IT_ADMIN);
      renderAt('/devices/d-1');
      await screen.findByRole('heading', { name: 'Lab-PC-01' });
      const before = server.callsTo('GET /api/v1/devices/d-1').length;
      await vi.advanceTimersByTimeAsync(30_000);
      await waitFor(() => expect(server.callsTo('GET /api/v1/devices/d-1').length).toBeGreaterThan(before));
    } finally {
      vi.useRealTimers();
    }
  });

  it('shows the reported hardware and system with unknown values and their reasons (FR-INV-001)', async () => {
    serve(details(), IT_ADMIN, {
      'GET /api/v1/devices/d-1/inventory': {
        status: 200,
        body: {
          inventory: {
            collectedAt: '2026-12-26T09:00:00Z', receivedAt: '2026-12-26T09:00:05Z', confirmedAt: '2026-12-26T10:00:00Z',
            hostName: 'PC-12', manufacturer: 'Dell Inc.', model: '<b>Latitude</b>', serialNumber: null,
            processor: 'Intel(R) Core(TM) i5', processorCores: 8, memoryBytes: 17179869184, diskBytes: 549755813888,
            diskFreeBytes: 107374182400, systemName: 'Windows 11 Pro', systemVersion: '24H2', systemBuild: '26100.2894',
            architecture: 'amd64', unknown: { serialNumber: 'needs administrator rights' },
          },
        },
      },
    });
    renderAt('/devices/d-1');
    const inventory = await screen.findByTestId('inventory');
    expect(within(inventory).getByText('PC-12')).toBeInTheDocument();
    // Device values are plain text, never markup.
    expect(within(inventory).getByText('<b>Latitude</b>')).toBeInTheDocument();
    expect(within(inventory).getByText('Unknown (needs administrator rights)')).toBeInTheDocument();
    expect(inventory).toHaveTextContent('Intel(R) Core(TM) i5 · 8 logical cores');
    expect(inventory).toHaveTextContent('16.0 GiB');
    expect(inventory).toHaveTextContent('512.0 GiB · 100.0 GiB free');
    expect(inventory).toHaveTextContent('Windows 11 Pro 24H2 (build 26100.2894)');
    expect(screen.getByTestId('inventory-times')).toHaveTextContent(/computer clock/);
  });

  it('shows the protection state, unknown parts with their reason, and asks for an inventory now (FR-INV-002, FR-INV-004, D-239)', async () => {
    const server = serve(details(), IT_ADMIN, {
      'GET /api/v1/devices/d-1/inventory': { status: 200, body: { inventory: {
        collectedAt: '2026-12-26T09:00:00Z', receivedAt: '2026-12-26T09:00:05Z', confirmedAt: '2026-12-26T10:00:00Z',
        hostName: 'PC-12', manufacturer: null, model: null, serialNumber: null, processor: null, processorCores: null,
        memoryBytes: null, diskBytes: null, diskFreeBytes: null, systemName: null, systemVersion: null, systemBuild: null,
        architecture: null, unknown: {},
        protection: { receivedAt: '2026-12-26T09:00:05Z', diskEncryption: 'on', firewall: 'off', screenLock: null,
          updatesMissing: 4, updatesCheckedAt: '2026-12-26T08:00:00Z', unknown: { screenLock: 'can be changed by the user' } },
      } } },
      'POST /api/v1/devices/d-1/inventory-request': { status: 201, body: { taskId: 't-1' } },
    });
    renderAt('/devices/d-1');
    const protection = await screen.findByTestId('protection');
    expect(protection).toHaveTextContent(/Disk encryption\s*On/);
    expect(protection).toHaveTextContent(/Firewall\s*Off/);
    expect(within(protection).getByText('Unknown (can be changed by the user)')).toBeInTheDocument();
    expect(protection).toHaveTextContent(/Missing system updates\s*4/);
    const user = userEvent.setup();
    await user.click(screen.getByRole('button', { name: /Collect inventory now/ }));
    expect(await screen.findByText(/Inventory requested/)).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/devices/d-1/inventory-request')).toHaveLength(1);
  });

  it('offers no inventory request to a reader', async () => {
    serve(details(), READ_ONLY);
    renderAt('/devices/d-1');
    await screen.findByRole('heading', { name: 'Lab-PC-01' });
    expect(screen.queryByRole('button', { name: /Collect inventory now/ })).not.toBeInTheDocument();
  });

  it('lists the installed software and narrows it by a search (FR-INV-001 AC-07.2)', async () => {
    serve(details(), IT_ADMIN, {
      'GET /api/v1/unwanted-software': { status: 200, body: { items: [
        { id: 'u-1', pattern: 'roblox', note: null, createdAt: '2026-12-26T10:00:00Z', createdByName: 'A', devices: 1 },
      ] } },
      'GET /api/v1/devices/d-1/software': {
        status: 200,
        body: {
          software: {
            collectedAt: '2026-12-26T09:00:00Z', total: 3,
            items: [
              { name: '7-Zip 24.08 (x64)', version: '24.08', publisher: 'Igor Pavlov' },
              { name: '<i>Roblox Player</i>', version: null, publisher: null },
              { name: 'Zoom Workplace', version: '6.1.0', publisher: 'Zoom Communications, Inc.' },
            ],
          },
        },
      },
    });
    renderAt('/devices/d-1');
    const section = await screen.findByRole('region', { name: 'Installed software' });
    expect(await within(section).findByText('Zoom Workplace')).toBeInTheDocument();
    // Device values are plain text.
    expect(within(section).getByText('<i>Roblox Player</i>')).toBeInTheDocument();
    expect(within(section).getByTestId('software-count')).toHaveTextContent('3 programs');
    expect(within(section).getByTestId('software-unwanted')).toHaveTextContent('1 on the unwanted list');
    expect(within(section).getByText('Unwanted')).toBeInTheDocument();
    await userEvent.setup().type(within(section).getByLabelText('Search programs'), 'zip');
    expect(within(section).getByTestId('software-count')).toHaveTextContent('1 of 3 programs');
    expect(within(section).queryByText('Zoom Workplace')).not.toBeInTheDocument();
    expect(within(section).getByText('Igor Pavlov')).toBeInTheDocument();
  });

  it('explains a suspected copy and links a possible earlier record (FR-DEV-003)', async () => {
    serve(details({ suspectedCopy: true, possibleEarlierDevice: 'd-0' }));
    renderAt('/devices/d-1');
    const alert = await screen.findByTestId('suspected-copy');
    expect(alert).toHaveTextContent(/no new rules and no tasks/);
    expect(within(alert).getByRole('link', { name: 'open' })).toHaveAttribute('href', '/devices/d-0');
    expect(screen.queryByTestId('earlier-device')).not.toBeInTheDocument();
  });

  it('shows a possible earlier record of the same hardware as a hint only (FR-DEV-003, map 5.19)', async () => {
    serve(details({ suspectedCopy: false, possibleEarlierDevice: 'd-0' }));
    renderAt('/devices/d-1');
    const note = await screen.findByTestId('earlier-device');
    expect(within(note).getByRole('link', { name: 'open the earlier record' })).toHaveAttribute('href', '/devices/d-0');
    expect(note).toHaveTextContent(/hint only/);
  });

  it('edits the tags with suggestions, refuses a repeated tag and saves with the revision (D-248)', async () => {
    const server = serve(details({ tags: ['Physics'] }), IT_ADMIN, {
      'GET /api/v1/device-tags': { status: 200, body: { items: [{ tag: 'Physics', devices: 3 }, { tag: 'Projector', devices: 1 }] } },
      'PATCH /api/v1/devices/d-1': { status: 200, body: details({ tags: ['Physics', 'Room 3'], revision: 4 }) },
    });
    renderAt('/devices/d-1');
    const user = userEvent.setup();
    const shown = await screen.findByRole('list', { name: 'Tags of Lab-PC-01' });
    expect(within(shown).getByRole('link', { name: 'Physics' })).toHaveAttribute('href', '/devices?tag=Physics');
    await user.click(screen.getByRole('button', { name: 'Edit tags…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Tags' });
    const save = within(dialog).getByRole('button', { name: 'Save tags' });
    expect(save).toBeDisabled();
    await user.type(within(dialog).getByLabelText('New tag'), 'physics{Enter}');
    expect(within(dialog).getByRole('alert')).toHaveTextContent('This computer already has this tag.');
    await user.clear(within(dialog).getByLabelText('New tag'));
    await user.type(within(dialog).getByLabelText('New tag'), '  Room   3 ');
    await user.click(within(dialog).getByRole('button', { name: 'Add tag' }));
    expect(within(dialog).getByText('2 of 10 tags')).toBeInTheDocument();
    await user.click(save);
    expect(await screen.findByText('Tags of Lab-PC-01 saved.')).toBeInTheDocument();
    expect(server.callsTo('PATCH /api/v1/devices/d-1')[0]?.body).toEqual({ tags: ['Physics', 'Room 3'], revision: 3 });
  });

  it('removes a tag and saves the shorter list', async () => {
    const server = serve(details({ tags: ['Physics', 'Old'] }), IT_ADMIN, {
      'GET /api/v1/device-tags': { status: 200, body: { items: [] } },
      'PATCH /api/v1/devices/d-1': { status: 200, body: details({ tags: ['Physics'], revision: 4 }) },
    });
    renderAt('/devices/d-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Edit tags…' }));
    const dialog = await screen.findByRole('dialog', { name: 'Tags' });
    await user.click(within(dialog).getByRole('button', { name: 'Remove tag Old' }));
    await user.click(within(dialog).getByRole('button', { name: 'Save tags' }));
    await waitFor(() => expect(server.callsTo('PATCH /api/v1/devices/d-1')[0]?.body).toEqual({ tags: ['Physics'], revision: 3 }));
  });

  it('shows tags read-only to a Read-only Operator', async () => {
    serve(details({ tags: ['Physics'] }), READ_ONLY);
    renderAt('/devices/d-1');
    await screen.findByRole('list', { name: 'Tags of Lab-PC-01' });
    expect(screen.queryByRole('button', { name: 'Edit tags…' })).not.toBeInTheDocument();
  });
});
