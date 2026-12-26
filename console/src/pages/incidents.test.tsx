import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { IncidentDetail } from '../api/incidents';
import { renderAt } from '../test/render';
import { error, fakeServer, IT_ADMIN, me, READ_ONLY } from '../test/server';

const ID = '22222222-2222-4222-8222-222222222222';
const EVENT = '33333333-3333-4333-8333-333333333333';

function incident(overrides: Partial<IncidentDetail> = {}): IncidentDetail {
  return {
    id: ID, title: 'Many failed sign-ins', description: 'From one network', severity: 'high', state: 'open',
    sourceEventId: EVENT, sourceAction: 'signin.failed', sourceTime: '2026-12-26T08:00:00Z',
    openedAt: '2026-12-26T09:00:00Z', openedByName: 'Sevara', changedAt: '2026-12-26T09:00:00Z',
    changedByName: 'Sevara', closedAt: null, revision: 1, notes: [], ...overrides,
  };
}

describe('security incidents (map 13.15)', () => {
  it('lists unresolved incidents first and filters by state', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
      'GET /api/v1/security-incidents': { status: 200, body: { items: [incident()], unresolved: 1 } },
    });
    renderAt('/incidents');
    const table = await screen.findByTestId('incidents');
    expect(within(table).getByRole('link', { name: 'Many failed sign-ins' })).toHaveAttribute('href', `/incidents/${ID}`);
    expect(within(table).getByText('From: Failed sign-ins')).toBeInTheDocument();
    expect(screen.getByText(/1 unresolved/)).toBeInTheDocument();
    expect(server.callsTo('GET /api/v1/security-incidents')[0]!.query.get('state')).toBe('unresolved');

    await userEvent.setup().selectOptions(screen.getByLabelText('Show incidents'), 'closed');
    await screen.findByTestId('incidents');
    expect(server.callsTo('GET /api/v1/security-incidents').at(-1)!.query.get('state')).toBe('closed');
  });

  it('opens an incident from a security event and goes to it', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
      'GET /api/v1/security-incidents': { status: 200, body: { items: [], unresolved: 0 } },
      'POST /api/v1/security-incidents': { status: 201, body: incident() },
      [`GET /api/v1/security-incidents/${ID}`]: { status: 200, body: incident() },
    });
    renderAt(`/incidents?event=${EVENT}&title=Failed%20sign-ins%3A%20Aziz`);
    const form = await screen.findByRole('form', { name: 'Open incident' });
    expect(within(form).getByLabelText('Title')).toHaveValue('Failed sign-ins: Aziz');
    const user = userEvent.setup();
    await user.selectOptions(within(form).getByLabelText('Severity'), 'high');
    await user.type(within(form).getByLabelText('Description'), 'From one network');
    await user.click(within(form).getByRole('button', { name: 'Open' }));
    expect(await screen.findByRole('heading', { name: 'Many failed sign-ins' })).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/security-incidents')[0]!.body).toEqual({
      title: 'Failed sign-ins: Aziz', description: 'From one network', severity: 'high', sourceEventId: EVENT,
    });
  });

  it('refuses an empty title without asking the server', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
      'GET /api/v1/security-incidents': { status: 200, body: { items: [], unresolved: 0 } },
    });
    renderAt('/incidents');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Open incident' }));
    await user.click(screen.getByRole('button', { name: 'Open' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Give the incident a title.');
    expect(server.callsTo('POST /api/v1/security-incidents')).toHaveLength(0);
  });

  it('changes the state with the revision read and adds a note', async () => {
    let current = incident();
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
      [`GET /api/v1/security-incidents/${ID}`]: () => ({ status: 200, body: current }),
      [`PATCH /api/v1/security-incidents/${ID}`]: () => {
        current = incident({ state: 'investigating', revision: 2 });
        return { status: 200, body: current };
      },
      [`POST /api/v1/security-incidents/${ID}/notes`]: (call) => {
        current = incident({ ...current, notes: [{ id: 'n-1', writtenAt: '2026-12-26T10:00:00Z', authorName: 'Sevara',
          text: (call.body as { text: string }).text }] });
        return { status: 201, body: current };
      },
    });
    renderAt(`/incidents/${ID}`);
    const user = userEvent.setup();
    await user.selectOptions(await screen.findByLabelText('State'), 'investigating');
    expect(await screen.findByText('Incident changed.')).toBeInTheDocument();
    expect(server.callsTo(`PATCH /api/v1/security-incidents/${ID}`)[0]!.body)
      .toEqual({ state: 'investigating', revision: 1 });
    expect(screen.getByText(/From the security event “Failed sign-ins”/)).toBeInTheDocument();

    await user.type(screen.getByLabelText('New note'), 'Password reset for the account.');
    await user.click(screen.getByRole('button', { name: 'Add note' }));
    const notes = await screen.findByRole('list', { name: 'Notes' });
    expect(within(notes).getByText('Password reset for the account.')).toBeInTheDocument();
  });

  it('explains a change made by someone else', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
      [`GET /api/v1/security-incidents/${ID}`]: { status: 200, body: incident() },
      [`PATCH /api/v1/security-incidents/${ID}`]: error(409, 'revision_conflict', 'revision'),
    });
    renderAt(`/incidents/${ID}`);
    await userEvent.setup().selectOptions(await screen.findByLabelText('Severity'), 'low');
    expect(await screen.findByText('Someone else changed this incident. It is reloaded.')).toBeInTheDocument();
  });

  it('is not offered without audit.read', async () => {
    fakeServer({ 'GET /api/v1/me': { status: 200, body: me(READ_ONLY, 'read_only_operator') } });
    renderAt('/incidents');
    expect(await screen.findByText('Not permitted')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Security incidents' })).not.toBeInTheDocument();
  });
});
