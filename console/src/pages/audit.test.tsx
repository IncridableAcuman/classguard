import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { AuditEvent } from '../api/types';
import { renderAt } from '../test/render';
import { fakeServer, IT_ADMIN, me, page } from '../test/server';

function event(overrides: Partial<AuditEvent> = {}): AuditEvent {
  return { id: 'e-1', time: '2026-12-25T09:00:00Z', actor: { kind: 'user', id: 'u-1', name: 'Aziza Admin' },
    action: 'device.revoked', target: { kind: 'device', id: 'd-1', name: 'Lab-PC-01' }, result: 'success',
    address: '192.0.2.10', chainValue: 'x', ...overrides };
}

describe('audit log page', () => {
  it('lists records with who, what and result, and filters by action and dates', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
      'GET /api/v1/audit-events': (call) => call.query.get('action')
        ? page([event({ id: 'e-2', action: 'signin.failed', result: 'refused', target: { kind: 'user', id: null, name: null } })])
        : page([event()], 'next-1'),
    });
    renderAt('/audit');
    const row = (await screen.findByText('Lab-PC-01')).closest('tr')!;
    expect(within(row).getByText('Computer revoked')).toBeInTheDocument();
    expect(within(row).getByText('Aziza Admin')).toBeInTheDocument();
    expect(within(row).getByText('Lab-PC-01')).toBeInTheDocument();
    expect(within(row).getByText('192.0.2.10')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /next/i })).toBeEnabled();

    const user = userEvent.setup();
    await user.type(screen.getByLabelText('Action'), 'signin.failed');
    await user.type(screen.getByLabelText('From'), '2026-12-01');
    await user.type(screen.getByLabelText('To'), '2026-12-25');
    await user.click(screen.getByRole('button', { name: 'Apply' }));
    expect(await screen.findByRole('cell', { name: /Sign-in failed/ })).toBeInTheDocument();
    const query = server.callsTo('GET /api/v1/audit-events').at(-1)!.query;
    expect(query.get('action')).toBe('signin.failed');
    expect(query.get('from')).toBe(new Date('2026-12-01T00:00:00').toISOString());
    expect(query.get('to')).toBe(new Date('2026-12-25T23:59:59.999').toISOString());
  });

  it('refuses a start date after the end date without asking the server', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
      'GET /api/v1/audit-events': page([]),
    });
    renderAt('/audit');
    expect(await screen.findByText('No audit records')).toBeInTheDocument();
    const user = userEvent.setup();
    await user.type(screen.getByLabelText('From'), '2026-12-25');
    await user.type(screen.getByLabelText('To'), '2026-12-01');
    await user.click(screen.getByRole('button', { name: 'Apply' }));
    expect(screen.getByRole('alert')).toHaveTextContent('The start date is after the end date.');
    expect(server.callsTo('GET /api/v1/audit-events')).toHaveLength(1);
  });
  it('narrows the list to one person and one target, kept in the address (FR-AUD-003)', async () => {
    const A = '11111111-1111-1111-1111-111111111111';
    const D = '22222222-2222-2222-2222-222222222222';
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
      'GET /api/v1/audit-events': page([event({ actor: { kind: 'user', id: A, name: 'Aziza Admin' },
        target: { kind: 'device', id: D, name: 'Lab-PC-01' } })]),
    });
    renderAt('/audit');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Only records by Aziza Admin' }));
    expect(await screen.findByText('Who: Aziza Admin')).toBeInTheDocument();
    expect(server.callsTo('GET /api/v1/audit-events').at(-1)!.query.get('actor')).toBe(A);
    await user.click(screen.getByRole('button', { name: 'Only records about Lab-PC-01' }));
    expect(await screen.findByText('What: Lab-PC-01')).toBeInTheDocument();
    const query = server.callsTo('GET /api/v1/audit-events').at(-1)!.query;
    expect([query.get('actor'), query.get('target')]).toEqual([A, D]);
    await user.click(screen.getByRole('button', { name: 'Show records of everyone' }));
    expect(screen.queryByText('Who: Aziza Admin')).not.toBeInTheDocument();
    expect(server.callsTo('GET /api/v1/audit-events').at(-1)!.query.get('actor')).toBeNull();
  });

  it('opens already narrowed from a shared address', async () => {
    const A = '11111111-1111-1111-1111-111111111111';
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
      'GET /api/v1/audit-events': page([event()]),
    });
    renderAt(`/audit?actor=${A}&actorName=Aziza%20Admin`);
    expect(await screen.findByText('Who: Aziza Admin')).toBeInTheDocument();
    expect(server.callsTo('GET /api/v1/audit-events')[0]!.query.get('actor')).toBe(A);
  });
});
