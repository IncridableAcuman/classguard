import { screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import type { OrgUser } from '../api/users';
import { renderAt } from '../test/render';
import { fakeServer, IT_ADMIN, me, SERVER_TIME } from '../test/server';

function orgUser(id: string, name: string, emailVerified: boolean): OrgUser {
  return {
    id, name, email: `${id}@example.org`, role: 'read_only_operator', customRoleId: null, customRoleName: null,
    scope: { organizationWide: true, branches: [], rooms: [] }, state: 'active', revision: 1, manageable: true,
    emailVerified,
  };
}

describe('users page: confirmed e-mail addresses (D-243)', () => {
  it('shows for each user whether the e-mail address is confirmed', async () => {
    const owner = [...IT_ADMIN, 'user.manage'];
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me(owner, 'owner') },
      'GET /api/v1/users': { status: 200, body: { items: [orgUser('u-2', 'Aziza Confirmed', true),
        orgUser('u-3', 'Bobur Unconfirmed', false)], nextCursor: null, serverTime: SERVER_TIME } },
      'GET /api/v1/roles': { status: 200, body: { builtIn: [], custom: [], permissionCodes: owner } },
      'GET /api/v1/branches': { status: 200, body: { items: [] } },
    });
    renderAt('/users');
    const confirmed = (await screen.findByText('Aziza Confirmed')).closest('tr')!;
    expect(within(confirmed).getByTestId('user-email-verified')).toHaveTextContent('Confirmed');
    const unconfirmed = screen.getByText('Bobur Unconfirmed').closest('tr')!;
    expect(within(unconfirmed).getByTestId('user-email-verified')).toHaveTextContent('Not confirmed');
  });
});
