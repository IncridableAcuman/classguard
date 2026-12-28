import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { AuditEvent } from '../api/types';
import { renderAt } from '../test/render';
import { fakeServer, IT_ADMIN, me, page } from '../test/server';

function event(overrides: Partial<AuditEvent> = {}): AuditEvent {
  return { id: 'e-1', time: '2026-12-26T09:00:00Z', actor: { kind: 'device', id: 'd-1', name: 'PC-12' },
    action: 'device.suspected_copy', target: { kind: 'device', id: 'd-1', name: 'PC-12' }, result: 'success',
    address: '192.0.2.10', chainValue: 'x', ...overrides };
}

const counts = {
  'signin.failed': 4, 'signin.factor_failed': 0, 'signin.wait_started': 1, 'signin.verification_failed': 0,
  'access.unusual_sign_in': 0, 'access.known_browser_ended': 0, 'access.refused': 2, 'enrollment.refused': 0,
  'device.suspected_copy': 1, 'device.revoked': 0, 'user.factor_reset': 0, 'user.password_reset_started': 0,
  'user.password_reset_completed': 0, 'user.sessions_ended': 0, 'user.disabled': 0,
};

describe('security events page (map 13.7)', () => {
  it('shows the count of each security event and the newest records, and changes the period', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
      'GET /api/v1/security-events': (call) => ({
        status: 200,
        body: { days: Number(call.query.get('days')), since: '2026-12-19T09:00:00Z', counts, recent: [event()] },
      }),
    });
    renderAt('/security');
    const tiles = await screen.findByTestId('security-counts');
    expect(within(tiles).getByLabelText('Failed sign-ins: 4')).toBeInTheDocument();
    expect(within(tiles).getByLabelText('Refused access: 2')).toBeInTheDocument();
    const row = screen.getByRole('link', { name: 'PC-12' }).closest('tr')!;
    expect(within(row).getByText('Suspected copies')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'PC-12' })).toHaveAttribute('href', '/devices/d-1');
    expect(server.callsTo('GET /api/v1/security-events')[0]!.query.get('days')).toBe('7');

    await userEvent.setup().click(screen.getByRole('button', { name: '30 days' }));
    await screen.findByRole('button', { name: '30 days', pressed: true });
    expect(server.callsTo('GET /api/v1/security-events').at(-1)!.query.get('days')).toBe('30');
  });

  it('says so when nothing happened', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
      'GET /api/v1/security-events': { status: 200, body: { days: 7, since: '2026-12-19T09:00:00Z', counts, recent: [] } },
    });
    renderAt('/security');
    expect(await screen.findByText('No security events')).toBeInTheDocument();
  });
});

describe('audit export (map 13.9)', () => {
  it('offers the export only with data.export and explains a refused export', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me([...IT_ADMIN, 'data.export']) },
      'GET /api/v1/audit-events': page([]),
      'GET /api/v1/audit-export': { status: 422, body: { code: 'export_too_large', message: 'x', field: 'from' } },
    });
    renderAt('/audit');
    await userEvent.setup().click(await screen.findByRole('button', { name: 'Export CSV' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(/Too many records for one file/);
  });

  it('has no export button without data.export', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
      'GET /api/v1/audit-events': page([]),
    });
    renderAt('/audit');
    expect(await screen.findByText('No audit records')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Export CSV' })).not.toBeInTheDocument();
  });
});

describe('audit chain (FR-AUD-002)', () => {
  it('shows owners the present chain value to copy', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me([...IT_ADMIN, 'organization.manage', 'data.export'], 'owner') },
      'GET /api/v1/audit-events': page([]),
      'GET /api/v1/audit-chain': { status: 200, body: { position: 42, value: 'a'.repeat(64), lastRecordAt: '2026-12-26T09:00:00Z' } },
    });
    renderAt('/audit');
    expect(await screen.findByTestId('chain-value')).toHaveTextContent('a'.repeat(64));
    expect(screen.getByTestId('chain-position')).toHaveTextContent('42');
    expect(screen.getByRole('button', { name: 'Copy value' })).toBeInTheDocument();
  });

  it('shows the operator the last check with its warnings', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: { ...me(['org.manage', 'service.view', 'release.manage'], 'platform_operator'), organization: null } },
      'GET /api/v1/organizations': page([]),
      'GET /api/v1/platform/audit-check': { status: 200, body: {
        checkedAt: '2026-12-26T03:00:00Z', result: 'failed',
        details: { chains: '3', records: '120', outside_compared: '5', problems: '1', problem_1: 'organization:o-1 17 value_changed' },
        lastOutsideSaveAt: '2026-12-26T09:00:00Z', lastOutsideSaveResult: 'success', warnings: ['check_failed'],
      } },
    });
    renderAt('/organizations');
    expect(await screen.findByText(/found a problem in the audit records/)).toBeInTheDocument();
    expect(screen.getByRole('list', { name: 'Problems found' })).toHaveTextContent('organization:o-1 17 value_changed');
  });

  it('creates an organization whose first owner gets a one-time password (D-232)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: { ...me(['org.manage'], 'platform_operator'), organization: null } },
      'GET /api/v1/organizations': page([]),
      'POST /api/v1/organizations': { status: 201, body: { id: 'o-9', ownerTemporaryPassword: 'Ab23-Cd45-Ef67-Gh89' } },
    });
    renderAt('/organizations');
    const user = userEvent.setup();
    const form = await screen.findByRole('form', { name: 'Create organization' });
    await user.type(within(form).getByLabelText('Name'), 'School 9');
    await user.type(within(form).getByLabelText(/Sign-in name/), 'school-9');
    await user.type(within(form).getByLabelText('E-mail of the first owner'), 'owner@school9.uz');
    await user.click(within(form).getByRole('button', { name: 'Create organization' }));
    expect(await screen.findByText('Enter the name of the first owner.')).toBeInTheDocument();
    await user.type(within(form).getByLabelText('Name of the first owner'), 'Olim Owner');
    await user.click(within(form).getByRole('button', { name: 'Create organization' }));
    expect(await screen.findByLabelText('One-time password for owner@school9.uz')).toHaveTextContent('Ab23-Cd45-Ef67-Gh89');
    expect(screen.getByText('school-9')).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/organizations')[0]?.body).toEqual({
      name: 'School 9', signInName: 'school-9', ownerEmail: 'owner@school9.uz', ownerName: 'Olim Owner', recoveryContact: null, kind: 'school',
    });
  });
});
