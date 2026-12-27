import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { Webhook } from '../api/integrations';
import { renderAt } from '../test/render';
import { error, fakeServer, me } from '../test/server';
import { failureText, urlProblem } from './IntegrationHooks';

const OWNER = ['user.manage', 'device.read', 'audit.read'];
const NO_SIEM = {
  configured: false, enabled: false, host: null, port: 6514, caCertificate: null, revision: 0, sentTotal: 0,
  lastSentAt: null, lastFailureAt: null, lastFailure: null,
};
const SECRET = 'whsec_q2H1y9bW0cXnU4mJ7sPzA6kLrT3vE8dFgYhNiOoQwKs';

function hook(overrides: Partial<Webhook> = {}): Webhook {
  return {
    id: 'w-1', name: 'Help desk', url: 'https://hooks.example.org/in', events: ['alert.opened'], enabled: true,
    createdAt: '2026-12-27T08:00:00Z', createdByName: 'Olim Owner', changedAt: '2026-12-27T08:00:00Z', revision: 3,
    failuresInRow: 0, lastSuccessAt: null, lastFailureAt: null, lastFailure: null, ...overrides,
  };
}

function server(items: Webhook[], extra: Parameters<typeof fakeServer>[0] = {}, permissions = OWNER) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(permissions, 'owner') },
    'GET /api/v1/api-tokens': { status: 200, body: { items: [], permissions: ['device.read'] } },
    'GET /api/v1/webhooks': { status: 200, body: { items, events: ['alert.opened', 'alert.escalated', 'alert.closed', 'audit.recorded'] } },
    'GET /api/v1/siem-settings': { status: 200, body: NO_SIEM },
    ...extra,
  });
}

describe('webhook rules', () => {
  it('follow the server', () => {
    expect(urlProblem('https://hooks.example.org/x')).toBeNull();
    expect(urlProblem('http://hooks.example.org/x')).not.toBeNull();
    expect(urlProblem('https://u:p@example.org/x')).not.toBeNull();
    expect(urlProblem('https://example.org/x#a')).not.toBeNull();
    expect(failureText('status_503')).toBe('The address answered HTTP 503.');
    expect(failureText('timeout')).toBe('No answer within 10 seconds.');
  });
});

describe('webhooks on the integrations page', () => {
  it('adds a webhook and shows its secret once', async () => {
    const s = server([], { 'POST /api/v1/webhooks': { status: 201, body: { ...hook(), secret: SECRET } } });
    renderAt('/integrations');
    const user = userEvent.setup();
    const form = await screen.findByRole('form', { name: 'Add webhook' });
    await user.type(within(form).getByLabelText('Name'), 'Help desk');
    await user.type(within(form).getByLabelText('Address (https)'), 'http://x.example.org');
    await user.click(within(form).getByRole('button', { name: 'Add webhook' }));
    expect(await within(form).findByText('Enter an address that starts with https://.')).toBeInTheDocument();
    await user.clear(within(form).getByLabelText('Address (https)'));
    await user.type(within(form).getByLabelText('Address (https)'), 'https://hooks.example.org/in');
    await user.click(within(form).getByLabelText('Every audit record'));
    await user.click(within(form).getByRole('button', { name: 'Add webhook' }));
    const reveal = await screen.findByRole('region', { name: /Signing secret/ });
    expect(within(reveal).getByText(SECRET)).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/webhooks')[0]?.body).toEqual({
      name: 'Help desk', url: 'https://hooks.example.org/in', events: ['alert.opened', 'audit.recorded'],
    });
    await user.click(within(reveal).getByRole('button', { name: 'I have copied it; hide' }));
    expect(screen.queryByText(SECRET)).not.toBeInTheDocument();
  });

  it('does not offer audit records without audit.read and hides the SIEM export', async () => {
    server([], {}, ['user.manage', 'device.read']);
    renderAt('/integrations');
    const form = await screen.findByRole('form', { name: 'Add webhook' });
    expect(within(form).queryByLabelText('Every audit record')).not.toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'SIEM export' })).not.toBeInTheDocument();
  });

  it('lists webhooks, tests, turns off, shows deliveries and removes', async () => {
    const s = server([hook({ failuresInRow: 2, lastFailure: 'status_500', lastFailureAt: '2026-12-27T08:10:00Z' })], {
      'POST /api/v1/webhooks/w-1/test': { status: 200, body: { delivered: true, responseStatus: 204, failure: null } },
      'PATCH /api/v1/webhooks/w-1': { status: 200, body: hook({ enabled: false, revision: 4 }) },
      'GET /api/v1/webhooks/w-1/deliveries': { status: 200, body: { items: [{
        id: 'd-1', eventType: 'alert.opened', eventKey: 'k', createdAt: '2026-12-27T08:05:00Z', state: 'queued', attempts: 2,
        nextAttemptAt: '2026-12-27T08:40:00Z', finishedAt: null, responseStatus: 500, failure: 'status_500',
      }] } },
      'DELETE /api/v1/webhooks/w-1': { status: 204 },
    });
    renderAt('/integrations');
    const user = userEvent.setup();
    const table = await screen.findByRole('table', { name: 'Webhooks' });
    expect(within(table).getByText('Failing')).toBeInTheDocument();
    expect(within(table).getAllByText(/The address answered HTTP 500/).length).toBeGreaterThan(0);
    await user.click(within(table).getByRole('button', { name: 'Send a test to Help desk' }));
    expect(await screen.findByText('Test delivered (HTTP 204).')).toBeInTheDocument();
    await user.click(within(table).getByRole('button', { name: 'Turn off' }));
    await waitFor(() => expect(s.callsTo('PATCH /api/v1/webhooks/w-1')[0]?.body).toEqual({ enabled: false, revision: 3 }));
    await user.click(within(table).getByRole('button', { name: 'Deliveries' }));
    const deliveries = await screen.findByRole('table', { name: 'Deliveries' });
    expect(within(deliveries).getByText('Waiting')).toBeInTheDocument();
    await user.click(within(table).getByRole('button', { name: 'Remove webhook Help desk' }));
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Remove webhook' }));
    await waitFor(() => expect(s.callsTo('DELETE /api/v1/webhooks/w-1')).toHaveLength(1));
  });

  it('explains the limit of 10 webhooks', async () => {
    server([], { 'POST /api/v1/webhooks': error(409, 'too_many') });
    renderAt('/integrations');
    const user = userEvent.setup();
    const form = await screen.findByRole('form', { name: 'Add webhook' });
    await user.type(within(form).getByLabelText('Name'), 'A');
    await user.type(within(form).getByLabelText('Address (https)'), 'https://a.example.org');
    await user.click(within(form).getByRole('button', { name: 'Add webhook' }));
    expect(await within(form).findByText(/already has 10 webhooks/)).toBeInTheDocument();
  });
});

describe('SIEM export on the integrations page', () => {
  it('saves the syslog server and sends a test', async () => {
    const saved = { ...NO_SIEM, configured: true, enabled: true, host: 'siem.example.org', revision: 1, sentTotal: 5,
      lastSentAt: '2026-12-27T08:00:00Z' };
    const s = server([], {
      'PUT /api/v1/siem-settings': { status: 200, body: saved },
      'POST /api/v1/siem-settings/test': { status: 200, body: { delivered: false, failure: 'tls_failed' } },
    });
    renderAt('/integrations');
    const user = userEvent.setup();
    const form = await screen.findByRole('form', { name: 'SIEM settings' });
    await user.click(within(form).getByRole('button', { name: 'Save' }));
    expect(await within(form).findByText('Enter the host name of the syslog server.')).toBeInTheDocument();
    await user.type(within(form).getByLabelText('Syslog server'), 'siem.example.org');
    s.set('GET /api/v1/siem-settings', { status: 200, body: saved });
    await user.click(within(form).getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(s.callsTo('PUT /api/v1/siem-settings')[0]?.body).toEqual({
      enabled: true, host: 'siem.example.org', port: 6514, caCertificate: null, revision: 0,
    }));
    expect(await screen.findByText(/5 messages sent/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Send a test message' }));
    expect(await screen.findByText(/Test failed: The TLS connection failed/)).toBeInTheDocument();
  });
});
