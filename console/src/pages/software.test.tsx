import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fileTypeOf, type SoftwarePackage } from '../api/software';
import { renderAt } from '../test/render';
import { error, fakeServer, me } from '../test/server';

function pkg(overrides: Partial<SoftwarePackage> = {}): SoftwarePackage {
  return {
    id: 'p-1', name: 'Chrome', version: '120', fileType: 'exe', fileName: 'ChromeSetup.exe', silent: 'quiet',
    programName: 'Google Chrome', size: 1048576, sha256: 'a'.repeat(64), state: 'ready',
    createdAt: '2026-12-27T08:00:00Z', createdByName: 'IT', readyAt: '2026-12-27T08:01:00Z', archivedAt: null,
    partsExpected: 2, partsStored: 2, ...overrides,
  };
}

const BRANCHES = { items: [{ id: 'b-1', name: 'Main', revision: 1, rooms: [{ id: 'r-1', branchId: 'b-1', name: '101' }] }] };

describe('software page', () => {
  it('reads the file type of an installer', () => {
    expect(fileTypeOf('Setup.MSI')).toBe('msi');
    expect(fileTypeOf('a.exe')).toBe('exe');
    expect(fileTypeOf('a.bat')).toBeNull();
  });

  it('shows packages and deployments with their counts per state', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/software-packages': { status: 200, body: { items: [pkg()], partSize: 524288, maxSize: 134217728 } },
      'GET /api/v1/software-deployments': { status: 200, body: { items: [{
        batchId: 'x-1', kind: 'install', packageId: 'p-1', programName: null, createdAt: '2026-12-27T09:00:00Z',
        createdBy: 'IT', states: { waiting: 3, succeeded: 2, failed: 1 },
      }] } },
      'GET /api/v1/software-deployments/x-1': { status: 200, body: { items: [
        { deviceId: 'd-1', deviceName: 'PC-1', task: { id: 't-1', state: 'failed', message: 'the installer ended with exit code 1603', finishedAt: null } },
      ] } },
    });
    renderAt('/software');
    const item = await screen.findByRole('listitem', { name: 'Chrome 120' });
    expect(within(item).getByText(/Listed in Windows as “Google Chrome”/)).toBeInTheDocument();
    const deployment = await screen.findByRole('listitem', { name: 'Install Chrome 120' });
    expect(within(deployment).getByText('3')).toBeInTheDocument();
    await userEvent.setup().click(within(deployment).getByRole('button', { name: 'Show computers' }));
    expect(await screen.findByText('the installer ended with exit code 1603')).toBeInTheDocument();
  });

  it('installs a package on a room and removes a program by name', async () => {
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/software-packages': { status: 200, body: { items: [pkg()], partSize: 524288, maxSize: 134217728 } },
      'GET /api/v1/software-deployments': { status: 200, body: { items: [] } },
      'GET /api/v1/branches': { status: 200, body: BRANCHES },
      'POST /api/v1/software-deployments': { status: 201, body: { batchId: 'x-2', tasks: 4, skipped: 1 } },
    });
    renderAt('/software');
    const user = userEvent.setup();
    const item = await screen.findByRole('listitem', { name: 'Chrome 120' });
    await user.click(within(item).getByRole('button', { name: 'Install' }));
    let dialog = screen.getByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: 'Install' }));
    expect(within(dialog).getByText('Choose where to deploy.')).toBeInTheDocument();
    await waitFor(() => expect(within(dialog).getByRole('option', { name: 'Main · 101' })).toBeInTheDocument());
    await user.selectOptions(within(dialog).getByRole('combobox', { name: 'Room' }), 'r-1');
    await user.click(within(dialog).getByRole('button', { name: 'Install' }));
    await waitFor(() => expect(s.callsTo('POST /api/v1/software-deployments')[0]?.body)
      .toEqual({ kind: 'install', level: 'room', targetId: 'r-1', packageId: 'p-1' }));

    s.set('POST /api/v1/software-deployments', error(409, 'device_not_active'));
    await user.click(await screen.findByRole('button', { name: 'Remove a program' }));
    dialog = screen.getByRole('dialog');
    await user.type(within(dialog).getByRole('textbox', { name: 'Program name as Windows lists it' }), 'Roblox');
    await user.selectOptions(within(dialog).getByRole('combobox', { name: 'Where' }), 'organization');
    await user.click(within(dialog).getByRole('button', { name: 'Remove' }));
    expect(await within(dialog).findByText('No active computer is there to deploy to.')).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/software-deployments')[1]?.body)
      .toEqual({ kind: 'uninstall', level: 'organization', programName: 'Roblox' });
  });

  it('updates the computers with an earlier version, from the install dialog and after an upload (map 9.8)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/software-packages': { status: 200, body: { items: [pkg()], partSize: 524288, maxSize: 134217728 } },
      'GET /api/v1/software-deployments': { status: 200, body: { items: [] } },
      'GET /api/v1/branches': { status: 200, body: BRANCHES },
      'POST /api/v1/software-deployments': { status: 201, body: { batchId: 'x-3', tasks: 2, skipped: 0 } },
      'POST /api/v1/software-packages': { status: 201, body: pkg({ id: 'p-2', version: '121', state: 'uploading', partsExpected: 1, partsStored: 0 }) },
      'PUT /api/v1/software-packages/p-2/parts/0': { status: 204 },
      'POST /api/v1/software-packages/p-2/completion': { status: 200, body: pkg({ id: 'p-2', version: '121' }) },
    });
    renderAt('/software');
    const user = userEvent.setup();
    const item = await screen.findByRole('listitem', { name: 'Chrome 120' });
    await user.click(within(item).getByRole('button', { name: 'Install' }));
    const dialog = screen.getByRole('dialog');
    await user.selectOptions(within(dialog).getByRole('combobox', { name: 'Where' }), 'earlier');
    expect(within(dialog).getByText(/a newer version is never replaced/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Install' }));
    await waitFor(() => expect(s.callsTo('POST /api/v1/software-deployments')[0]?.body)
      .toEqual({ kind: 'install', level: 'earlier', packageId: 'p-1' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());

    // Removal never offers it.
    await user.click(screen.getByRole('button', { name: 'Remove a program' }));
    expect(within(screen.getByRole('dialog')).queryByRole('option', { name: 'Computers with an earlier version' })).toBeNull();
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Cancel' }));

    await user.click(screen.getByRole('button', { name: 'Upload package' }));
    const upload = screen.getByRole('dialog');
    await user.upload(within(upload).getByLabelText('Installer (.msi or .exe)'), new File(['MZ12'], 'ChromeSetup.exe'));
    await user.type(within(upload).getByRole('textbox', { name: 'Name' }), 'Chrome');
    await user.type(within(upload).getByRole('textbox', { name: 'Version' }), '121');
    await user.click(within(upload).getByRole('checkbox', { name: 'Update the computers that have an earlier version of this program' }));
    await user.click(within(upload).getByRole('button', { name: 'Upload' }));
    await waitFor(() => expect(s.callsTo('POST /api/v1/software-deployments')[1]?.body)
      .toEqual({ kind: 'install', level: 'earlier', packageId: 'p-2' }));
    expect(await screen.findByText('Update sent to 2 computers with an earlier version.')).toBeInTheDocument();
  });

  it('hides the changes from a reader', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me(['device.read']) },
      'GET /api/v1/software-packages': { status: 200, body: { items: [pkg()], partSize: 524288, maxSize: 134217728 } },
      'GET /api/v1/software-deployments': { status: 200, body: { items: [] } },
    });
    renderAt('/software');
    const item = await screen.findByRole('listitem', { name: 'Chrome 120' });
    expect(within(item).queryByRole('button', { name: 'Install' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Upload package' })).toBeNull();
  });
});
