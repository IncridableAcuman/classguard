import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { renderAt } from '../test/render';
import { details, error, fakeServer, IT_ADMIN, me, page, READ_ONLY } from '../test/server';
import { removalCommands } from '../api/removalCode';

const CODE = 'ABCD-EFGH-2345';

function serve(permissions = IT_ADMIN, extra: Parameters<typeof fakeServer>[0] = {}) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(permissions) },
    'GET /api/v1/devices/d-1': { status: 200, body: details() },
    'GET /api/v1/devices/d-1/events': page([]),
    'GET /api/v1/audit-events': page([]),
    'GET /api/v1/groups': page([]),
    'GET /api/v1/devices/d-1/inventory': { status: 200, body: { inventory: null } },
    'GET /api/v1/devices/d-1/software': { status: 200, body: { software: null } },
    'GET /api/v1/unwanted-software': { status: 200, body: { items: [] } },
    'GET /api/v1/devices/d-1/tasks': { status: 200, body: { items: [], catalog: [] } },
    'GET /api/v1/devices/d-1/effective-rules': { status: 200, body: { checksum: 'c'.repeat(64), keyId: null, signed: false, content: { room: null, timeZone: 'Asia/Tashkent', outsideLessons: null, lessons: [], ruleSets: {} } } },
    ...extra,
  });
}

describe('agent removal code (map 6.15, D-267)', () => {
  it('builds the Windows and Linux removal commands', () => {
    expect(removalCommands(CODE)).toEqual({
      windows: `msiexec /x ClassGuardAgent.msi /qn REMOVALCODE=${CODE}`,
      linux: `sudo CLASSGUARD_REMOVAL_CODE=${CODE} apt remove classguard-agent`,
    });
  });

  it('creates a code, shows it once with both commands, and cancels it', async () => {
    let open = false;
    const s = serve(IT_ADMIN, {
      'GET /api/v1/devices/d-1/removal-code': () => ({ status: 200, body: open
        ? { open: true, expiresAt: '2026-12-28T10:00:00Z', createdAt: '2026-12-27T10:00:00Z', createdByName: 'Ilhom IT' }
        : { open: false, expiresAt: null, createdAt: null, createdByName: null } }),
      'POST /api/v1/devices/d-1/removal-code': () => { open = true; return { status: 201, body: { code: CODE, expiresAt: '2026-12-28T10:00:00Z' } }; },
      'DELETE /api/v1/devices/d-1/removal-code': () => { open = false; return { status: 204 }; },
    });
    renderAt('/devices/d-1');
    const user = userEvent.setup();
    const card = await screen.findByRole('region', { name: 'Agent removal' });
    expect(await within(card).findByTestId('removal-code-none')).toBeInTheDocument();
    await user.click(within(card).getByRole('button', { name: 'Create removal code' }));
    expect(await within(card).findByLabelText('Removal code')).toHaveTextContent(CODE);
    expect(within(card).getByLabelText('Windows removal command')).toHaveTextContent(`REMOVALCODE=${CODE}`);
    expect(within(card).getByLabelText('Linux removal command')).toHaveTextContent(`CLASSGUARD_REMOVAL_CODE=${CODE}`);
    expect(await within(card).findByTestId('removal-code-open')).toHaveTextContent('Ilhom IT');
    expect(s.callsTo('POST /api/v1/devices/d-1/removal-code')).toHaveLength(1);

    await user.click(within(card).getByRole('button', { name: 'Cancel code' }));
    expect(await within(card).findByTestId('removal-code-none')).toBeInTheDocument();
    expect(within(card).queryByLabelText('Removal code')).not.toBeInTheDocument();
    expect(s.callsTo('DELETE /api/v1/devices/d-1/removal-code')).toHaveLength(1);
  });

  it('explains a server without a rules key', async () => {
    serve(IT_ADMIN, { 'POST /api/v1/devices/d-1/removal-code': error(409, 'rules_key_missing') });
    renderAt('/devices/d-1');
    const user = userEvent.setup();
    const card = await screen.findByRole('region', { name: 'Agent removal' });
    await user.click(await within(card).findByRole('button', { name: 'Create removal code' }));
    expect(await screen.findByText(/no rules signing key yet/)).toBeInTheDocument();
    expect(within(card).queryByLabelText('Removal code')).not.toBeInTheDocument();
  });

  it('is not shown to a reader without device.manage', async () => {
    serve(READ_ONLY);
    renderAt('/devices/d-1');
    expect(await screen.findByRole('heading', { name: 'Lab-PC-01' })).toBeInTheDocument();
    expect(screen.queryByRole('region', { name: 'Agent removal' })).not.toBeInTheDocument();
  });
});
