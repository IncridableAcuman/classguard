import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { SoftwarePackage } from '../api/software';
import { renderAt } from '../test/render';
import { error, fakeServer, me } from '../test/server';

function file(overrides: Partial<SoftwarePackage> = {}): SoftwarePackage {
  return {
    id: 'f-1', name: 'Dars 5.pdf', version: null, fileType: 'file', fileName: 'Dars 5.pdf', silent: null,
    programName: null, size: 2048, sha256: 'b'.repeat(64), state: 'ready', createdAt: '2026-12-27T08:00:00Z',
    createdByName: 'IT', readyAt: '2026-12-27T08:01:00Z', archivedAt: null, partsExpected: 1, partsStored: 1,
    ...overrides,
  };
}

const INSTALLER: SoftwarePackage = {
  ...file(), id: 'p-1', name: 'Chrome', version: '120', fileType: 'exe', fileName: 'Chrome-120.exe', silent: 'quiet',
};
const BRANCHES = { items: [{ id: 'b-1', name: 'Main', revision: 1, rooms: [{ id: 'r-1', branchId: 'b-1', name: '101' }] }] };

describe('files page', () => {
  it('lists only plain files and sends one to a room', async () => {
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/software-packages': { status: 200, body: { items: [file(), INSTALLER], partSize: 524288, maxSize: 134217728 } },
      'GET /api/v1/software-deployments': { status: 200, body: { items: [
        { batchId: 'x-1', kind: 'file', packageId: 'f-1', programName: null, createdAt: '2026-12-27T09:00:00Z',
          createdBy: 'IT', states: { succeeded: 12 } },
        { batchId: 'x-2', kind: 'install', packageId: 'p-1', programName: null, createdAt: '2026-12-27T09:00:00Z',
          createdBy: 'IT', states: {} },
      ] } },
      'GET /api/v1/branches': { status: 200, body: BRANCHES },
      'POST /api/v1/software-deployments': { status: 201, body: { batchId: 'x-3', tasks: 12, skipped: 0 } },
    });
    renderAt('/files');
    const user = userEvent.setup();
    const item = await screen.findByRole('listitem', { name: 'Dars 5.pdf' });
    expect(screen.queryByRole('listitem', { name: 'Chrome' })).toBeNull();
    expect(screen.getByRole('listitem', { name: 'Send Dars 5.pdf' })).toBeInTheDocument();
    expect(screen.queryByRole('listitem', { name: 'Install Chrome 120' })).toBeNull();
    await user.click(within(item).getByRole('button', { name: 'Send' }));
    const dialog = screen.getByRole('dialog');
    await waitFor(() => expect(within(dialog).getByRole('option', { name: 'Main · 101' })).toBeInTheDocument());
    await user.selectOptions(within(dialog).getByRole('combobox', { name: 'Room' }), 'r-1');
    await user.click(within(dialog).getByRole('button', { name: 'Send' }));
    await waitFor(() => expect(s.callsTo('POST /api/v1/software-deployments')[0]?.body)
      .toEqual({ kind: 'file', level: 'room', targetId: 'r-1', packageId: 'f-1' }));
  });

  it('uploads a file by its name and explains a refused name', async () => {
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/software-packages': { status: 200, body: { items: [], partSize: 4, maxSize: 134217728 } },
      'GET /api/v1/software-deployments': { status: 200, body: { items: [] } },
      'POST /api/v1/software-packages': { status: 201, body: file({ state: 'uploading', partsExpected: 2, partsStored: 0, sha256: null }) },
      'PUT /api/v1/software-packages/f-1/parts/0': { status: 204 },
      'PUT /api/v1/software-packages/f-1/parts/1': { status: 204 },
      'POST /api/v1/software-packages/f-1/completion': { status: 200, body: file() },
    });
    renderAt('/files');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Upload file' }));
    let dialog = screen.getByRole('dialog');
    const input = dialog.querySelector('input[type=file]') as HTMLInputElement;
    await user.upload(input, new File(['lesson'], 'Dars 5.pdf', { type: 'application/pdf' }));
    await user.click(within(dialog).getByRole('button', { name: 'Upload' }));
    await waitFor(() => expect(s.callsTo('POST /api/v1/software-packages/f-1/completion')).toHaveLength(1));
    expect(s.callsTo('POST /api/v1/software-packages')[0]?.body).toEqual({ purpose: 'file', fileName: 'Dars 5.pdf', size: 6 });
    expect(s.callsTo('PUT /api/v1/software-packages/f-1/parts/1')).toHaveLength(1);

    s.set('POST /api/v1/software-packages', error(422, 'validation_failed', 'fileName'));
    await user.click(await screen.findByRole('button', { name: 'Upload file' }));
    dialog = screen.getByRole('dialog');
    await user.upload(dialog.querySelector('input[type=file]') as HTMLInputElement, new File(['x'], 'CON.txt'));
    await user.click(within(dialog).getByRole('button', { name: 'Upload' }));
    expect(await within(dialog).findByText(/may not contain a folder/)).toBeInTheDocument();
  });
});
