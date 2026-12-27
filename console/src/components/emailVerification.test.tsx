import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { error, fakeServer, me } from '../test/server';
import { renderAt } from '../test/render';

const PENDING = { verified: false, verifiedAt: null, emailAvailable: true, codeSentAt: null, codeExpiresAt: null };

function server(state: object, extra: Parameters<typeof fakeServer>[0] = {}) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me() },
    'GET /api/v1/me/sessions': { status: 200, body: { items: [] } },
    'GET /api/v1/me/sign-ins': { status: 200, body: { items: [] } },
    'GET /api/v1/me/details': { status: 200, body: { jobTitle: null, workPhone: null, revision: 1 } },
    'GET /api/v1/me/email-verification': { status: 200, body: state },
    ...extra,
  });
}

describe('e-mail verification (D-243)', () => {
  it('sends the first code by itself, refuses a wrong one and confirms the right one', async () => {
    let tries = 0;
    const s = server(PENDING, {
      'POST /api/v1/me/email-verification': { status: 202, body: { expiresAt: '2026-12-27T10:15:00Z' } },
      'POST /api/v1/me/email-verification/confirm': () => (++tries === 1
        ? error(422, 'wrong_code', 'code') : { status: 204 }),
    });
    renderAt('/profile');
    const banner = await screen.findByTestId('email-verification-banner');
    expect(await within(banner).findByText(/We sent a 6-digit code to aziza@example.org/)).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/me/email-verification')).toHaveLength(1);
    expect(await screen.findByTestId('email-verified')).toHaveTextContent('Not confirmed');

    const user = userEvent.setup();
    const input = within(banner).getByRole('textbox', { name: 'Confirmation code' });
    await user.type(input, '12a345x6');
    expect(input).toHaveValue('123456');
    await user.click(within(banner).getByRole('button', { name: 'Confirm' }));
    expect(await within(banner).findByText(/The code is not right/)).toBeInTheDocument();
    await user.click(within(banner).getByRole('button', { name: 'Confirm' }));
    expect(await screen.findByText('Your e-mail address is confirmed.')).toBeInTheDocument();
    expect(screen.queryByTestId('email-verification-banner')).toBeNull();
    expect(s.callsTo('POST /api/v1/me/email-verification/confirm')[1]?.body).toEqual({ code: '123456' });
  });

  it('shows nothing and sends nothing while the organization has no e-mail', async () => {
    const s = server({ ...PENDING, emailAvailable: false });
    renderAt('/profile');
    expect(await screen.findByTestId('email-verified')).toHaveTextContent('Not confirmed');
    expect(screen.queryByTestId('email-verification-banner')).toBeNull();
    expect(s.callsTo('POST /api/v1/me/email-verification')).toHaveLength(0);
  });
});
