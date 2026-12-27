import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, me } from '../test/server';
import { renderAt } from '../test/render';
import { describeNotice } from './NoticeBell';

describe('a waiting second reset (FR-IAM-009/4)', () => {
  it('shows the user their own waiting password reset and lets them stop it', async () => {
    const self = me();
    let waiting = true;
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: self },
      'GET /api/v1/me/sessions': { status: 200, body: { items: [] } },
      'GET /api/v1/me/sign-ins': { status: 200, body: { items: [] } },
      'GET /api/v1/me/details': { status: 200, body: { jobTitle: null, workPhone: null, revision: 1 } },
      [`GET /api/v1/users/${self.user.id}/pending-reset`]: () => ({
        status: 200,
        body: { pending: waiting ? { id: 'p-1', kind: 'password', requestedAt: '2026-12-27T08:00:00Z',
          effectiveAt: '2026-12-28T08:00:00Z', requestedByName: 'Olim Owner' } : null },
      }),
      [`DELETE /api/v1/users/${self.user.id}/pending-reset`]: () => {
        waiting = false;
        return { status: 204 };
      },
    });
    renderAt('/profile');
    const notice = await screen.findByTestId('pending-reset');
    expect(notice).toHaveTextContent(/Olim Owner reset your password soon after your second factor/);
    await userEvent.setup().click(screen.getByRole('button', { name: 'Stop the reset' }));
    expect(await screen.findByText('The waiting reset is stopped.')).toBeInTheDocument();
    expect(screen.queryByTestId('pending-reset')).toBeNull();
    expect(s.callsTo(`DELETE /api/v1/users/${self.user.id}/pending-reset`)).toHaveLength(1);
  });

  it('describes the notices', () => {
    const base = { id: 'n-1', createdAt: '2026-12-27T08:00:00Z', readAt: null };
    expect(describeNotice({ ...base, kind: 'reset_waiting', details: { kind: 'factor', by: 'Olim Owner',
      email: 'aziza@example.org', effective_at: '2026-12-28T08:00:00Z' } }))
      .toMatch(/^Olim Owner reset the second factor of aziza@example.org soon after its password/);
    expect(describeNotice({ ...base, kind: 'reset_stopped', details: { by: 'Aziza', email: 'aziza@example.org' } }))
      .toBe('Aziza stopped the waiting reset of aziza@example.org.');
  });
});
