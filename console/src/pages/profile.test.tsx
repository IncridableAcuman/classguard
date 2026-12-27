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

describe('the first own password after a one-time password (PO 2026-12-26)', () => {
  it('shows only the password page, checks the input and opens the console after the change', async () => {
    let changed = false;
    const s = fakeServer({
      'GET /api/v1/me': () => ({ status: 200, body: { ...me(), passwordChangeRequired: !changed } }),
      'PUT /api/v1/me/initial-password': ({ body }) => {
        if ((body as { currentPassword: string }).currentPassword !== 'k7Rm-xP3d-Ws9q-HtZ4') {
          return error(422, 'invalid_value', 'currentPassword');
        }
        changed = true;
        return { status: 204 };
      },
      'GET /api/v1/me/sessions': { status: 200, body: SESSIONS },
      'GET /api/v1/me/sign-ins': { status: 200, body: SIGN_INS },
      'GET /api/v1/me/details': { status: 200, body: { jobTitle: null, workPhone: null, revision: 1 } },
    });
    renderAt('/profile');
    const user = userEvent.setup();
    expect(await screen.findByRole('heading', { name: 'Choose your own password' })).toBeInTheDocument();
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument();

    await user.type(screen.getByLabelText('One-time password'), 'wrong-one');
    await user.type(screen.getByLabelText('New password'), 'my own long password');
    await user.type(screen.getByLabelText('New password again'), 'my own long passwor');
    await user.click(screen.getByRole('button', { name: 'Save and open the console' }));
    expect(await screen.findByText('The two new passwords differ.')).toBeInTheDocument();
    expect(s.callsTo('PUT /api/v1/me/initial-password')).toHaveLength(0);

    await user.type(screen.getByLabelText('New password again'), 'd');
    await user.click(screen.getByRole('button', { name: 'Save and open the console' }));
    expect(await screen.findByText('The one-time password is wrong.')).toBeInTheDocument();

    await user.type(screen.getByLabelText('One-time password'), 'k7Rm-xP3d-Ws9q-HtZ4');
    await user.click(screen.getByRole('button', { name: 'Save and open the console' }));
    expect(await screen.findByRole('heading', { name: /profile/i })).toBeInTheDocument();
    expect(s.callsTo('PUT /api/v1/me/initial-password')[1]?.body).toEqual({
      currentPassword: 'k7Rm-xP3d-Ws9q-HtZ4',
      newPassword: 'my own long password',
    });
  });
});

describe('own second factor (FR-IAM-006)', () => {
  it('shows the state, warns when few recovery codes are left and creates new ones after confirmation', async () => {
    const s = server({
      'GET /api/v1/me/factor': { status: 200, body: { registered: true, confirmedAt: '2026-12-20T09:00:00Z', recoveryCodesLeft: 2 } },
      'POST /api/v1/me/factor/recovery-codes': { status: 200, body: { recoveryCodes: ['AAAA-1111', 'BBBB-2222'] } },
    });
    renderAt('/profile');
    const card = await screen.findByRole('region', { name: 'Second factor' });
    expect(await within(card).findByText('Set up')).toBeInTheDocument();
    expect(within(card).getByTestId('recovery-codes-left')).toHaveTextContent('2');
    expect(within(card).getByText(/Only a few recovery codes are left/)).toBeInTheDocument();
    const user = userEvent.setup();
    await user.click(within(card).getByRole('button', { name: 'New recovery codes…' }));
    expect(within(card).getByText(/The codes you have now stop working/)).toBeInTheDocument();
    await user.click(within(card).getByRole('button', { name: 'Create new codes' }));
    const list = await within(card).findByRole('list', { name: 'Recovery codes' });
    expect(list).toHaveTextContent('AAAA-1111');
    expect(s.callsTo('POST /api/v1/me/factor/recovery-codes')).toHaveLength(1);
  });

  it('tells a user without a factor that it is set up at the next sign-in', async () => {
    server({
      'GET /api/v1/me/factor': { status: 200, body: { registered: false, confirmedAt: null, recoveryCodesLeft: 0 } },
    });
    renderAt('/profile');
    const card = await screen.findByRole('region', { name: 'Second factor' });
    expect(await within(card).findByText('Not set up')).toBeInTheDocument();
    expect(within(card).getByText('You set up the authenticator at your next sign-in.')).toBeInTheDocument();
    expect(within(card).queryByRole('button', { name: 'New recovery codes…' })).not.toBeInTheDocument();
  });
});
