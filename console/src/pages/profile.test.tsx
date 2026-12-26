import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { renderAt } from '../test/render';
import { error, fakeServer, me } from '../test/server';

const SESSIONS = {
  items: [
    { id: 's-1', startedAt: '2026-12-25T08:00:00Z', lastActivityAt: '2026-12-25T09:55:00Z', networkAddress: '10.0.0.5', browser: 'Firefox on Linux', current: true },
    { id: 's-2', startedAt: '2026-12-24T08:00:00Z', lastActivityAt: '2026-12-24T12:00:00Z', networkAddress: null, browser: null, current: false },
  ],
};

const SIGN_INS = {
  items: [
    { id: 'h-1', time: '2026-12-25T08:00:00Z', action: 'signin.succeeded', result: 'success', networkAddress: '10.0.0.5', reason: null },
    { id: 'h-2', time: '2026-12-24T07:59:00Z', action: 'signin.failed', result: 'failed', networkAddress: '10.0.0.9', reason: 'wrong_password' },
  ],
};

function server(extra: Parameters<typeof fakeServer>[0] = {}) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me() },
    'GET /api/v1/me/sessions': { status: 200, body: SESSIONS },
    'GET /api/v1/me/sign-ins': { status: 200, body: SIGN_INS },
    'GET /api/v1/me/details': { status: 200, body: { jobTitle: 'Tizim administratori', workPhone: null, revision: 2 } },
    ...extra,
  });
}

describe('profile page', () => {
  it('shows the account, the sessions and the sign-in history', async () => {
    server();
    renderAt('/profile');
    expect(await screen.findByRole('heading', { name: 'Aziza Admin' })).toBeInTheDocument();
    expect(screen.getByText('aziza@example.org')).toBeInTheDocument();
    expect(within(screen.getByRole('main')).getByText('IT Administrator')).toBeInTheDocument();
    expect(screen.getByText('Whole organization')).toBeInTheDocument();
    expect(await screen.findByText('Firefox on Linux')).toBeInTheDocument();
    expect(screen.getByText('This browser')).toBeInTheDocument();
    expect(await screen.findByText('Sign-in failed')).toBeInTheDocument();
    expect(screen.getByText('wrong password')).toBeInTheDocument();
    expect(screen.getByRole('navigation', { name: 'Main' }).querySelector('a[href="/profile"]')).not.toBeNull();
  });

  it('shows and saves the own work details for the directory', async () => {
    const s = server({
      'PUT /api/v1/me/details': { status: 200, body: { jobTitle: 'Tizim administratori', workPhone: '+998 90 111-22-33', revision: 3 } },
    });
    renderAt('/profile');
    const form = await screen.findByRole('form', { name: 'Work details' });
    expect(within(form).getByLabelText('Job title')).toHaveValue('Tizim administratori');
    const user = userEvent.setup();
    await user.type(within(form).getByLabelText('Work phone'), '+998 90 111-22-33');
    await user.click(within(form).getByRole('button', { name: 'Save work details' }));
    expect(await screen.findByText('Work details saved.')).toBeInTheDocument();
    expect(s.callsTo('PUT /api/v1/me/details')[0]?.body).toEqual({ jobTitle: 'Tizim administratori', workPhone: '+998 90 111-22-33' });
    expect(within(screen.getByRole('form', { name: 'Work details' })).getByLabelText('Work phone')).toHaveValue('+998 90 111-22-33');
  });

  it('ends one other session and all other sessions', async () => {
    const s = server({
      'DELETE /api/v1/me/sessions/s-2': { status: 204 },
      'DELETE /api/v1/me/sessions': { status: 200, body: { ended: 1 } },
    });
    renderAt('/profile');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'End session in unknown browser' }));
    expect(await screen.findByText('Session ended.')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'End all other sessions' }));
    expect(await screen.findByText('1 other session ended.')).toBeInTheDocument();
    expect(s.callsTo('DELETE /api/v1/me/sessions/s-2')).toHaveLength(1);
    expect(s.callsTo('DELETE /api/v1/me/sessions')).toHaveLength(1);
  });

  it('checks the new password, reports a wrong current one, and signs out after a change', async () => {
    let changed = false;
    const s = server({
      'PUT /api/v1/me/password': ({ body }) => {
        if ((body as { currentPassword: string }).currentPassword === 'wrong') return error(422, 'invalid_value', 'currentPassword');
        changed = true;
        return { status: 204 };
      },
    });
    s.set('GET /api/v1/me', () => (changed ? error(401, 'session_ended') : { status: 200, body: me() }));
    renderAt('/profile');
    const user = userEvent.setup();
    const form = await screen.findByRole('form', { name: 'Change password' });
    await user.type(within(form).getByLabelText('Current password'), 'wrong');
    await user.type(within(form).getByLabelText('New password'), 'short');
    await user.click(within(form).getByRole('button', { name: 'Change password' }));
    expect(screen.getByText('The new password needs 12 to 128 characters.')).toBeInTheDocument();
    await user.clear(within(form).getByLabelText('New password'));
    await user.type(within(form).getByLabelText('New password'), 'a long new passphrase');
    await user.type(within(form).getByLabelText('New password again'), 'a long new passphrase');
    await user.click(within(form).getByRole('button', { name: 'Change password' }));
    expect(await screen.findByText('The current password is wrong.')).toBeInTheDocument();
    await user.type(within(form).getByLabelText('Current password'), 'the old one');
    await user.click(within(form).getByRole('button', { name: 'Change password' }));
    expect(await screen.findByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
    expect(s.callsTo('PUT /api/v1/me/password')[1]?.body).toEqual({
      currentPassword: 'the old one',
      newPassword: 'a long new passphrase',
    });
  });
});

describe('invitation and password reset links', () => {
  it('accepts an invitation with the token from the link', async () => {
    const s = fakeServer({
      'GET /api/v1/me': error(401, 'not_signed_in'),
      'POST /api/v1/invitations/accept': { status: 200, body: { nextStep: 'register_factor' } },
    });
    renderAt('/invitation#tok-1');
    const user = userEvent.setup();
    await user.type(await screen.findByLabelText('Your name'), 'Nodira Teacher');
    await user.type(screen.getByLabelText('Password'), 'twelve chars plus');
    await user.type(screen.getByLabelText('Password again'), 'twelve chars plus');
    await user.click(screen.getByRole('button', { name: 'Create account' }));
    expect(await screen.findByText(/Your account is ready/)).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/invitations/accept')[0]?.body).toEqual({
      token: 'tok-1',
      name: 'Nodira Teacher',
      password: 'twelve chars plus',
    });
    expect(screen.getByRole('link', { name: 'Go to sign-in' })).toHaveAttribute('href', '/sign-in');
  });

  it('explains a refused invitation link and a missing token', async () => {
    fakeServer({
      'GET /api/v1/me': error(401, 'not_signed_in'),
      'POST /api/v1/invitations/accept': error(401, 'link_refused'),
    });
    const view = renderAt('/invitation');
    expect(await screen.findByText(/has no invitation in it/)).toBeInTheDocument();
    view.unmount();
    renderAt('/invitation#old');
    const user = userEvent.setup();
    await user.type(await screen.findByLabelText('Your name'), 'X');
    await user.type(screen.getByLabelText('Password'), 'twelve chars plus');
    await user.type(screen.getByLabelText('Password again'), 'twelve chars plus');
    await user.click(screen.getByRole('button', { name: 'Create account' }));
    expect(await screen.findByText(/invitation link is not valid/)).toBeInTheDocument();
  });

  it('completes a password reset with an optional code and explains a missing second factor', async () => {
    const s = fakeServer({
      'GET /api/v1/me': error(401, 'not_signed_in'),
      'POST /api/v1/password-resets/complete': ({ body }) =>
        (body as { factorCode: string | null }).factorCode ? { status: 204 } : error(403, 'verification_required'),
    });
    renderAt('/password-reset#reset-1');
    const user = userEvent.setup();
    await user.type(await screen.findByLabelText('New password'), 'a brand new password');
    await user.type(screen.getByLabelText('New password again'), 'a brand new password');
    await user.click(screen.getByRole('button', { name: 'Set new password' }));
    expect(await screen.findByText(/needs a second-factor code/)).toBeInTheDocument();
    await user.type(screen.getByLabelText('New password'), 'a brand new password');
    await user.type(screen.getByLabelText('New password again'), 'a brand new password');
    await user.type(screen.getByLabelText(/Code from your authenticator app/), '123456');
    await user.click(screen.getByRole('button', { name: 'Set new password' }));
    expect(await screen.findByText(/Your password is changed/)).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/password-resets/complete')[1]?.body).toEqual({
      token: 'reset-1',
      newPassword: 'a brand new password',
      factorCode: '123456',
    });
  });
});
