import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { renderAt } from '../test/render';
import { error, fakeServer, IT_ADMIN, me, READ_ONLY } from '../test/server';

const OPEN = {
  id: 'a-1', deviceId: 'd-1', deviceName: 'Lab-PC-01', kind: 'disk_low', level: 'critical',
  openedAt: '2026-12-26T09:00:00Z', seenAt: '2026-12-26T10:00:00Z', closedAt: null, acknowledgedAt: null,
  acknowledgedByName: null, escalatedAt: '2026-12-26T09:30:00Z',
};
const CLOSED = { ...OPEN, id: 'a-2', kind: 'offline_long', level: 'warning', closedAt: '2026-12-26T09:30:00Z',
  acknowledgedAt: '2026-12-26T09:10:00Z', acknowledgedByName: 'Aziza Admin' };
const ALL = ['offline_long', 'metrics_missing', 'agent_restarts', 'rules_failing', 'disk_low', 'cpu_high',
  'memory_high', 'suspected_copy'];

function serve(permissions: string[], extra: Parameters<typeof fakeServer>[0] = {}) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(permissions) },
    'GET /api/v1/alerts': (call) => ({ status: 200, body: call.query.get('state') === 'closed'
      ? { items: [CLOSED], fresh: 1 } : { items: [OPEN], fresh: 1 } }),
    'GET /api/v1/alert-settings': { status: 200, body: { disabledKinds: [], escalateAfterMinutes: 30, revision: 0,
      kinds: ALL } },
    'GET /api/v1/me/alert-preferences': { status: 200, body: { mutedKinds: [], email: false, emailAvailable: true } },
    'GET /api/v1/email-settings': { status: 200, body: { configured: false, enabled: false, host: null, port: 587,
      security: 'starttls', username: null, passwordSet: false, fromAddress: null, revision: 0 } },
    'GET /api/v1/email-messages': { status: 200, body: { items: [] } },
    ...extra,
  });
}

describe('alerts', () => {
  it('shows open alerts, the history and the count in the header', async () => {
    serve(READ_ONLY);
    renderAt('/alerts');
    const row = (await screen.findByRole('link', { name: 'Lab-PC-01' })).closest('tr')!;
    expect(within(row).getByText('System disk almost full')).toBeInTheDocument();
    expect(within(row).getByText('Critical')).toBeInTheDocument();
    expect(within(row).getByText('Escalated')).toBeInTheDocument();
    expect(await screen.findByTestId('alert-indicator')).toHaveAccessibleName('1 new alert');
    // Read-only: no acknowledge, organization kinds cannot be changed.
    expect(screen.queryByRole('button', { name: /Acknowledge/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Save alert kinds' })).not.toBeInTheDocument();
    expect(screen.queryByRole('region', { name: 'E-mail server' })).not.toBeInTheDocument();
    await userEvent.setup().click(screen.getByRole('button', { name: 'History' }));
    const closed = (await screen.findByRole('cell', { name: 'Offline for more than 24 hours' })).closest('tr')!;
    expect(closed).toHaveTextContent('Aziza Admin,');
  });

  it('acknowledges an alert and saves the kinds of the organization and of the user', async () => {
    const server = serve(IT_ADMIN, {
      'POST /api/v1/alerts/a-1/acknowledge': { status: 204 },
      'PUT /api/v1/alert-settings': error(409, 'old_revision', 'revision'),
      'PUT /api/v1/me/alert-preferences': { status: 200, body: { mutedKinds: ['cpu_high'], email: true,
        emailAvailable: true } },
    });
    renderAt('/alerts');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Acknowledge System disk almost full on Lab-PC-01' }));
    expect(await screen.findByText('Alert of Lab-PC-01 acknowledged.')).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/alerts/a-1/acknowledge')).toHaveLength(1);

    const org = screen.getByRole('region', { name: 'Alerts the organization raises' });
    await user.click(within(org).getByRole('checkbox', { name: /Looks like a copy/ }));
    const delay = within(org).getByRole('combobox', { name: /Escalate to the owners/ });
    // D-226 allows 5 to 1440 minutes.
    expect(within(delay).getByRole('option', { name: '5 minutes' })).toBeInTheDocument();
    expect(within(delay).getByRole('option', { name: '10 minutes' })).toBeInTheDocument();
    await user.selectOptions(delay, '60');
    await user.click(within(org).getByRole('button', { name: 'Save alert kinds' }));
    expect(await within(org).findByText('Someone else changed the alert kinds. Reload the page.')).toBeInTheDocument();
    expect(server.callsTo('PUT /api/v1/alert-settings')[0]?.body).toEqual({ disabledKinds: ['suspected_copy'],
      escalateAfterMinutes: 60, revision: 0 });

    await user.click(screen.getByRole('checkbox', { name: 'Notify me: Processor above 90 % for 15 minutes' }));
    await user.click(screen.getByRole('checkbox', { name: 'E-mail me new alerts of computers I can see' }));
    await user.click(screen.getByRole('button', { name: 'Save my choices' }));
    expect(await screen.findByText('Your notification choices are saved.')).toBeInTheDocument();
    expect(server.callsTo('PUT /api/v1/me/alert-preferences')[0]?.body).toEqual({ mutedKinds: ['cpu_high'], email: true });
  });

  it('saves the e-mail server without showing the password and sends a test e-mail', async () => {
    const saved = { configured: true, enabled: true, host: 'smtp.school.example', port: 465, security: 'tls',
      username: 'mailer', passwordSet: true, fromAddress: 'classguard@school.example', revision: 1 };
    const server = serve(IT_ADMIN, {
      'PUT /api/v1/email-settings': { status: 200, body: saved },
      'POST /api/v1/email-settings/test': { status: 200, body: { result: 'failed', recipient: null,
        failure: 'authentication_refused' } },
    });
    renderAt('/alerts');
    const user = userEvent.setup();
    const form = await screen.findByRole('form', { name: 'E-mail server' });
    expect(within(form).getByRole('button', { name: 'Send a test e-mail to me' })).toBeDisabled();
    await user.click(within(form).getByRole('checkbox', { name: 'Send alert e-mails' }));
    await user.type(within(form).getByRole('textbox', { name: 'SMTP host' }), 'smtp.school.example');
    await user.selectOptions(within(form).getByRole('combobox', { name: 'Port and encryption' }), '465/tls');
    await user.type(within(form).getByRole('textbox', { name: 'User name (optional)' }), 'mailer');
    await user.type(within(form).getByLabelText(/^Password/), 'Pa55-word');
    await user.type(within(form).getByRole('textbox', { name: 'Sender address' }), 'classguard@school.example');
    await user.click(within(form).getByRole('button', { name: 'Save e-mail server' }));
    expect(await screen.findByText('E-mail server saved.')).toBeInTheDocument();
    expect(server.callsTo('PUT /api/v1/email-settings')[0]?.body).toEqual({ enabled: true,
      host: 'smtp.school.example', port: 465, security: 'tls', username: 'mailer', password: 'Pa55-word',
      fromAddress: 'classguard@school.example', revision: 0 });
    expect(within(form).getByLabelText(/^Password/)).toHaveValue('');
    expect(within(form).getByText(/saved; leave empty to keep/)).toBeInTheDocument();
    await user.click(within(form).getByRole('button', { name: 'Send a test e-mail to me' }));
    expect(await screen.findByText(/Test e-mail failed: The user name or password was refused/)).toBeInTheDocument();
  });
});
