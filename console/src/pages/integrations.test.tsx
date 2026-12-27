import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { ApiToken } from '../api/integrations';
import { renderAt } from '../test/render';
import { error, fakeServer, me } from '../test/server';
import { daysProblem, tokenNameProblem, tokenState } from './IntegrationsPage';

const OWNER = ['user.manage', 'device.read', 'policy.read', 'audit.read'];
export const NO_SIEM = {
  configured: false, enabled: false, host: null, port: 6514, caCertificate: null, revision: 0, sentTotal: 0,
  lastSentAt: null, lastFailureAt: null, lastFailure: null,
};
const VALUE = 'cg_q2H1y9bW0cXnU4mJ7sPzA6kLrT3vE8dFgYhNiOoQwKs';

function token(overrides: Partial<ApiToken> = {}): ApiToken {
  return {
    id: 't-1',
    name: 'Power BI',
    prefix: 'cg_q2H1y9',
    permissions: ['device.read'],
    createdAt: '2026-12-25T09:00:00Z',
    createdByName: 'Olim Owner',
    expiresAt: '2099-01-01T00:00:00Z',
    lastUsedAt: null,
    revokedAt: null,
    revokedByName: null,
    ...overrides,
  };
}

function server(items: ApiToken[], extra: Parameters<typeof fakeServer>[0] = {}) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(OWNER, 'owner') },
    'GET /api/v1/api-tokens': { status: 200, body: { items, permissions: ['device.read', 'policy.read', 'audit.read', 'data.export'] } },
    'GET /api/v1/webhooks': { status: 200, body: { items: [], events: [] } },
    'GET /api/v1/siem-settings': { status: 200, body: NO_SIEM },
    ...extra,
  });
}

describe('API token rules', () => {
  it('follow the server', () => {
    expect(tokenNameProblem('Power BI')).toBeNull();
    expect(tokenNameProblem(' ')).not.toBeNull();
    expect(tokenNameProblem('x'.repeat(101))).not.toBeNull();
    expect(daysProblem('1')).toBeNull();
    expect(daysProblem('366')).toBeNull();
    expect(daysProblem('0')).not.toBeNull();
    expect(daysProblem('367')).not.toBeNull();
    expect(tokenState(token())).toBe('active');
    expect(tokenState(token({ expiresAt: '2020-01-01T00:00:00Z' }))).toBe('expired');
    expect(tokenState(token({ revokedAt: '2026-12-25T10:00:00Z', revokedByName: 'X' }))).toBe('revoked');
  });
});

describe('integrations page', () => {
  it('lists tokens with their state and offers only the own permissions', async () => {
    server([token(), token({ id: 't-2', name: 'Old', revokedAt: '2026-12-25T10:00:00Z', revokedByName: 'Aziza' })]);
    renderAt('/integrations');
    const table = await screen.findByRole('table', { name: 'API tokens' });
    expect(within(table).getByText('Active')).toBeInTheDocument();
    expect(within(table).getByText('Revoked')).toBeInTheDocument();
    expect(within(table).getAllByRole('button', { name: /^Revoke token/ })).toHaveLength(1);
    const form = screen.getByRole('form', { name: 'Create API token' });
    // The user lacks data.export, so it is not offered.
    expect(within(form).queryByLabelText('Report and audit exports')).not.toBeInTheDocument();
    expect(within(form).getByLabelText('Computers (read)')).toBeInTheDocument();
  });

  it('creates a token and shows its value once', async () => {
    const s = server([], {
      'POST /api/v1/api-tokens': { status: 201, body: { ...token(), value: VALUE } },
    });
    renderAt('/integrations');
    const user = userEvent.setup();
    const form = await screen.findByRole('form', { name: 'Create API token' });
    await user.click(within(form).getByRole('button', { name: 'Create token' }));
    expect(await within(form).findByText('Enter a name.')).toBeInTheDocument();
    await user.type(within(form).getByLabelText('Name'), ' Power BI ');
    await user.click(within(form).getByRole('button', { name: 'Create token' }));
    expect(await within(form).findByText('Choose at least one permission.')).toBeInTheDocument();
    await user.click(within(form).getByLabelText('Computers (read)'));
    await user.click(within(form).getByLabelText('Audit log and security events (read)'));
    await user.click(within(form).getByRole('button', { name: 'Create token' }));

    const reveal = await screen.findByRole('region', { name: /New API token/ });
    expect(within(reveal).getByText(VALUE)).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/api-tokens')[0]?.body).toEqual({
      name: 'Power BI', permissions: ['device.read', 'audit.read'], days: 90,
    });
    await waitFor(() => expect(s.callsTo('GET /api/v1/api-tokens')).toHaveLength(2));
    await user.click(within(reveal).getByRole('button', { name: 'I have copied it; hide' }));
    expect(screen.queryByText(VALUE)).not.toBeInTheDocument();
  });

  it('explains the limit of 20 active tokens', async () => {
    server([], { 'POST /api/v1/api-tokens': error(409, 'too_many') });
    renderAt('/integrations');
    const user = userEvent.setup();
    const form = await screen.findByRole('form', { name: 'Create API token' });
    await user.type(within(form).getByLabelText('Name'), 'Script');
    await user.click(within(form).getByLabelText('Computers (read)'));
    await user.click(within(form).getByRole('button', { name: 'Create token' }));
    expect(await within(form).findByText(/already has 20 active tokens/)).toBeInTheDocument();
  });

  it('revokes a token after confirmation', async () => {
    const s = server([token()], { 'DELETE /api/v1/api-tokens/t-1': { status: 204 } });
    renderAt('/integrations');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Revoke token Power BI' }));
    await user.click(screen.getByRole('button', { name: 'Revoke token' }));
    await waitFor(() => expect(s.callsTo('DELETE /api/v1/api-tokens/t-1')).toHaveLength(1));
  });

  it('shows the API reference from the description', async () => {
    server([], {
      'GET /api/v1/api-description': {
        status: 200,
        body: { info: { title: 'ClassGuard API', version: '1' }, paths: {
          '/api/v1/devices': { get: { summary: 'List computers' } },
          '/api/v1/rooms/{id}': { get: { summary: 'Read a room' }, patch: { summary: 'Change a room' } },
          '/agent/v1/heartbeat': { post: { summary: 'Agent only' } },
        } },
      },
    });
    renderAt('/integrations');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Show the API reference' }));
    const routes = await screen.findByRole('table', { name: 'API routes' });
    expect(within(routes).getByText('List computers')).toBeInTheDocument();
    expect(within(routes).queryByText('Agent only')).not.toBeInTheDocument();
    await user.type(screen.getByLabelText('Filter routes'), 'room');
    expect(within(routes).queryByText('List computers')).not.toBeInTheDocument();
    expect(within(routes).getByText('Change a room')).toBeInTheDocument();
  });
});
