import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { EnrollmentToken } from '../api/types';
import { renderAt } from '../test/render';
import { error, fakeServer, IT_ADMIN, me, page, READ_ONLY } from '../test/server';
import { countProblem, labelProblem } from './EnrollmentTokensPage';

const VALUE_1 = 'q2H1y9bW0cXnU4mJ7sPzA6kLrT3vE8dFgYhNiOoQwKs';
const VALUE_2 = 'Zz9y8X7w6V5u4T3s2R1q0PoNmLkJiHgFeDcBa_-0123';

function token(overrides: Partial<EnrollmentToken> = {}): EnrollmentToken {
  return {
    id: 't-1',
    label: 'Room 101',
    state: 'open',
    createdAt: '2026-12-25T09:00:00Z',
    createdByName: 'Ilhom IT',
    expiresAt: '2026-12-26T09:00:00Z',
    cancelledAt: null,
    cancelledByName: null,
    usedAt: null,
    deviceId: null,
    ...overrides,
  };
}

function tokenServer(items: EnrollmentToken[], extra: Parameters<typeof fakeServer>[0] = {}, permissions = IT_ADMIN) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(permissions) },
    'GET /api/v1/enrollment-tokens': page(items),
    ...extra,
  });
}

describe('enrollment token input rules', () => {
  it('follow the server', () => {
    expect(countProblem('1')).toBeNull();
    expect(countProblem('50')).toBeNull();
    expect(countProblem('0')).not.toBeNull();
    expect(countProblem('51')).not.toBeNull();
    expect(countProblem('2.5')).not.toBeNull();
    expect(countProblem('')).not.toBeNull();
    expect(labelProblem('')).toBeNull();
    expect(labelProblem('x'.repeat(100))).toBeNull();
    expect(labelProblem('x'.repeat(101))).not.toBeNull();
    expect(labelProblem('a\tb')).not.toBeNull();
  });
});

describe('enrollment tokens page', () => {
  it('lists metadata with states and never shows a value', async () => {
    tokenServer([
      token(),
      token({ id: 't-2', label: null, state: 'expired' }),
      token({ id: 't-3', state: 'cancelled', cancelledAt: '2026-12-25T09:30:00Z', cancelledByName: 'Olim Owner' }),
      token({ id: 't-4', state: 'used', usedAt: '2026-12-25T09:20:00Z', deviceId: 'd-7' }),
    ]);
    renderAt('/enrollment-tokens');
    const table = await screen.findByRole('table');
    expect(within(table).getByText('Open')).toBeInTheDocument();
    expect(within(table).getByText('Expired')).toBeInTheDocument();
    expect(within(table).getByText('Cancelled')).toBeInTheDocument();
    expect(within(table).getByText('Used')).toBeInTheDocument();
    expect(within(table).getByText('No label')).toBeInTheDocument();
    expect(within(table).getByText(/by Olim Owner/)).toBeInTheDocument();
    expect(within(table).getAllByText('by Ilhom IT')).toHaveLength(4);
    // Open and expired tokens can be cancelled; used and cancelled ones cannot.
    expect(within(table).getAllByRole('button', { name: /^Cancel token/ })).toHaveLength(2);
    // A used token links to the device it enrolled (FR-DEV-002, M4-1).
    expect(within(table).getByRole('link', { name: 'View enrolled device' })).toHaveAttribute('href', '/devices/d-7');
    expect(within(table).getAllByRole('link', { name: 'View enrolled device' })).toHaveLength(1);
    expect(screen.getByText(/the device then appears as pending under Devices/)).toBeInTheDocument();
  });

  it('creates tokens, shows each value once with a warning, and forgets them when hidden', async () => {
    const server = tokenServer([], {
      'POST /api/v1/enrollment-tokens': {
        status: 201,
        body: { tokens: [
          { id: 't-1', token: VALUE_1, label: 'Room 101', expiresAt: '2026-12-26T10:00:00Z' },
          { id: 't-2', token: VALUE_2, label: 'Room 101', expiresAt: '2026-12-26T10:00:00Z' },
        ] },
      },
    });
    renderAt('/enrollment-tokens');
    const user = userEvent.setup();
    const form = await screen.findByRole('form', { name: 'Create enrollment tokens' });
    await user.clear(within(form).getByLabelText('Number of tokens'));
    await user.type(within(form).getByLabelText('Number of tokens'), '2');
    await user.type(within(form).getByLabelText('Label (optional)'), ' Room 101 ');
    await user.click(within(form).getByRole('button', { name: 'Create tokens' }));

    const reveal = await screen.findByRole('region', { name: '2 new enrollment tokens' });
    expect(within(reveal).getByText(VALUE_1)).toBeInTheDocument();
    expect(within(reveal).getByText(VALUE_2)).toBeInTheDocument();
    expect(within(reveal).getByRole('alert')).toHaveTextContent(/shown only this once and cannot be viewed again/);
    expect(server.callsTo('POST /api/v1/enrollment-tokens')[0]?.body).toEqual({ count: 2, label: 'Room 101' });
    // The list is read again, and the create form waits until the values are hidden.
    await waitFor(() => expect(server.callsTo('GET /api/v1/enrollment-tokens')).toHaveLength(2));
    expect(screen.queryByRole('form', { name: 'Create enrollment tokens' })).not.toBeInTheDocument();

    await user.click(within(reveal).getByRole('button', { name: 'I have copied them; hide' }));
    expect(screen.queryByText(VALUE_1)).not.toBeInTheDocument();
    expect(screen.queryByText(VALUE_2)).not.toBeInTheDocument();
    expect(screen.getByRole('form', { name: 'Create enrollment tokens' })).toBeInTheDocument();
    // Nothing kept in the browser's storage.
    expect(JSON.stringify({ ...window.localStorage })).not.toContain(VALUE_1);
    expect(JSON.stringify({ ...window.sessionStorage })).not.toContain(VALUE_1);
  });

  it('copies a token and all tokens to the clipboard', async () => {
    tokenServer([], {
      'POST /api/v1/enrollment-tokens': {
        status: 201,
        body: { tokens: [
          { id: 't-1', token: VALUE_1, label: null, expiresAt: '2026-12-26T10:00:00Z' },
          { id: 't-2', token: VALUE_2, label: null, expiresAt: '2026-12-26T10:00:00Z' },
        ] },
      },
    });
    renderAt('/enrollment-tokens');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Create tokens' }));
    const reveal = await screen.findByRole('region', { name: /new enrollment tokens/ });

    await user.click(within(reveal).getByRole('button', { name: 'Copy token 2' }));
    expect(await navigator.clipboard.readText()).toBe(VALUE_2);
    expect(within(reveal).getByRole('button', { name: 'Copied' })).toBeInTheDocument();
    await user.click(within(reveal).getByRole('button', { name: 'Copy all' }));
    expect(await navigator.clipboard.readText()).toBe(`${VALUE_1}\n${VALUE_2}`);
  });

  it('checks the input before sending', async () => {
    const server = tokenServer([]);
    renderAt('/enrollment-tokens');
    const user = userEvent.setup();
    const count = await screen.findByLabelText('Number of tokens');
    await user.clear(count);
    await user.type(count, '51');
    await user.click(screen.getByRole('button', { name: 'Create tokens' }));
    expect(screen.getByRole('alert')).toHaveTextContent('Enter a whole number from 1 to 50.');
    expect(server.callsTo('POST /api/v1/enrollment-tokens')).toHaveLength(0);
  });

  it('explains the limit of open tokens', async () => {
    tokenServer([], {
      'POST /api/v1/enrollment-tokens': {
        status: 409,
        body: { code: 'state_conflict', message: 'At most 200 tokens can be open; 195 are open now.', field: 'count',
          requestId: 'r-1' },
      },
    });
    renderAt('/enrollment-tokens');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Create tokens' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'At most 200 tokens can be open; 195 are open now. Cancel unused tokens or create fewer.');
  });

  it('cancels a token after confirmation', async () => {
    let cancelled = false;
    const server = tokenServer([], {
      'GET /api/v1/enrollment-tokens': () => page([cancelled
        ? token({ state: 'cancelled', cancelledAt: '2026-12-25T10:00:00Z', cancelledByName: 'Ilhom IT' })
        : token()]),
      'DELETE /api/v1/enrollment-tokens/t-1': () => { cancelled = true; return { status: 204 }; },
    });
    renderAt('/enrollment-tokens');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: /^Cancel token Room 101/ }));
    const dialog = screen.getByRole('dialog', { name: 'Cancel enrollment token' });
    expect(within(dialog).getByText(/never be used afterwards/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Keep token' }));
    expect(server.callsTo('DELETE /api/v1/enrollment-tokens/t-1')).toHaveLength(0);

    await user.click(screen.getByRole('button', { name: /^Cancel token Room 101/ }));
    await user.click(within(screen.getByRole('dialog', { name: 'Cancel enrollment token' }))
      .getByRole('button', { name: 'Cancel token' }));
    expect(await screen.findByText('Token cancelled. It can no longer be used.')).toBeInTheDocument();
    expect(await within(screen.getByRole('table')).findByText('Cancelled')).toBeInTheDocument();
    expect(server.callsTo('DELETE /api/v1/enrollment-tokens/t-1')).toHaveLength(1);
  });

  it('explains when a token was used before it could be cancelled', async () => {
    tokenServer([token()], { 'DELETE /api/v1/enrollment-tokens/t-1': error(409, 'state_conflict', 'used') });
    renderAt('/enrollment-tokens');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: /^Cancel token Room 101/ }));
    await user.click(within(screen.getByRole('dialog', { name: 'Cancel enrollment token' }))
      .getByRole('button', { name: 'Cancel token' }));
    expect(await screen.findByText('This token was already used and cannot be cancelled.')).toBeInTheDocument();
  });

  it('filters by state', async () => {
    const server = tokenServer([token()]);
    renderAt('/enrollment-tokens');
    const user = userEvent.setup();
    await screen.findByRole('table');
    server.set('GET /api/v1/enrollment-tokens', page([]));
    await user.selectOptions(screen.getByLabelText('State'), 'expired');
    expect(await screen.findByText('No expired tokens')).toBeInTheDocument();
    expect(server.callsTo('GET /api/v1/enrollment-tokens').at(-1)?.query.get('state')).toBe('expired');
  });

  it('shows an empty state and a load error', async () => {
    tokenServer([]);
    const first = renderAt('/enrollment-tokens');
    expect(await screen.findByText('No enrollment tokens yet')).toBeInTheDocument();
    first.unmount();
    tokenServer([], { 'GET /api/v1/enrollment-tokens': error(503, 'overloaded') });
    renderAt('/enrollment-tokens');
    expect(await screen.findByText(/The server is busy or storage is full/)).toBeInTheDocument();
  });

  it('is not offered to a Read-only Operator', async () => {
    const server = tokenServer([], {}, READ_ONLY);
    renderAt('/enrollment-tokens');
    expect(await screen.findByText('Not permitted')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Enrollment tokens' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Create tokens' })).not.toBeInTheDocument();
    expect(server.callsTo('GET /api/v1/enrollment-tokens')).toHaveLength(0);
  });

  it('shows the navigation entry to an IT Administrator', async () => {
    tokenServer([]);
    renderAt('/enrollment-tokens');
    const nav = await screen.findByRole('navigation', { name: 'Main' });
    expect(within(nav).getByRole('link', { name: 'Enrollment tokens' })).toBeInTheDocument();
  });

  it('returns to sign-in when the session ends', async () => {
    tokenServer([], { 'GET /api/v1/enrollment-tokens': error(401, 'session_ended') });
    renderAt('/enrollment-tokens');
    expect(await screen.findByText(/Your session has ended/)).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
  });
});
