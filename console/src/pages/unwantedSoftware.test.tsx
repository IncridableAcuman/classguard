import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { renderAt } from '../test/render';
import { error, fakeServer, IT_ADMIN, me, READ_ONLY } from '../test/server';

const ROBLOX = {
  id: 'u-1', pattern: 'Roblox', note: 'Games', createdAt: '2026-12-26T10:00:00Z', createdByName: 'Aziza Admin',
  devices: 1,
};
const FINDING = {
  deviceId: 'd-1', deviceName: 'Lab-PC-01', program: '<b>Roblox Player</b>', version: '2.650', patternId: 'u-1',
  pattern: 'Roblox',
};

describe('unwanted software', () => {
  it('lists patterns and where matching programs are installed', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me(READ_ONLY) },
      'GET /api/v1/unwanted-software': { status: 200, body: { items: [ROBLOX] } },
      'GET /api/v1/unwanted-software/findings': { status: 200, body: { items: [FINDING], truncated: false } },
    });
    renderAt('/unwanted-software');
    const findings = await screen.findByRole('region', { name: 'Found on computers' });
    expect(await within(findings).findByRole('link', { name: 'Lab-PC-01' })).toHaveAttribute('href', '/devices/d-1');
    // Device values are plain text.
    expect(within(findings).getByText('<b>Roblox Player</b>')).toBeInTheDocument();
    expect(within(screen.getByRole('region', { name: 'Listed programs' })).getByText('Games')).toBeInTheDocument();
    // Read-only: no form, no remove.
    expect(screen.queryByRole('form', { name: 'Add a program' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Remove Roblox' })).not.toBeInTheDocument();
  });

  it('adds and removes a pattern', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
      'GET /api/v1/unwanted-software': { status: 200, body: { items: [ROBLOX] } },
      'GET /api/v1/unwanted-software/findings': { status: 200, body: { items: [], truncated: false } },
      'POST /api/v1/unwanted-software': error(409, 'already_exists', 'pattern'),
      'DELETE /api/v1/unwanted-software/u-1': { status: 204 },
    });
    renderAt('/unwanted-software');
    const user = userEvent.setup();
    expect(await screen.findByTestId('findings-none')).toBeInTheDocument();
    await user.type(screen.getByLabelText('Program name contains'), ' roblox ');
    await user.type(screen.getByLabelText('Note (optional)'), 'Games');
    await user.click(screen.getByRole('button', { name: 'Add to list' }));
    expect(await screen.findByText('This name is already listed.')).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/unwanted-software')[0]?.body).toEqual({ pattern: 'roblox', note: 'Games' });
    await user.click(screen.getByRole('button', { name: 'Remove Roblox' }));
    expect(await screen.findByText('"Roblox" removed from the list.')).toBeInTheDocument();
    expect(server.callsTo('DELETE /api/v1/unwanted-software/u-1')).toHaveLength(1);
  });
});
