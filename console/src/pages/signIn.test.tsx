import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { request } from '../api/client';
import { VerifyProvider } from '../components/VerifyDialog';
import { renderAt } from '../test/render';
import { error, fakeServer, me } from '../test/server';

async function password(user: ReturnType<typeof userEvent.setup>, operator = false) {
  if (!operator) await user.type(await screen.findByLabelText('Organization sign-in name'), 'school-7');
  await user.type(await screen.findByLabelText('E-mail address'), 'aziza@example.org');
  await user.type(screen.getByLabelText('Password'), 'long enough password');
  await user.click(screen.getByRole('button', { name: 'Sign in' }));
}

describe('sign-in with the second factor (D-181)', () => {
  it('registers an authenticator, shows the recovery codes once, then opens the console', async () => {
    let signedIn = false;
    const codes = Array.from({ length: 10 }, (_, i) => `abcd-efgh-${String(i).padStart(2, '0')}`);
    const s = fakeServer({
      'GET /api/v1/me': () => (signedIn ? { status: 200, body: me() } : error(401, 'session_ended')),
      'POST /api/v1/session': { status: 200, body: { nextStep: 'register_factor' } },
      'POST /api/v1/session/factor/registration': {
        status: 200,
        body: { secret: 'GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ', otpauthUri: 'otpauth://totp/ClassGuard:a?secret=X' },
      },
      'POST /api/v1/session/factor': (call) => {
        if ((call.body as { code: string }).code !== '287082') return error(401, 'code_refused', 'code');
        signedIn = true;
        return { status: 200, body: { nextStep: 'none', recoveryCodes: codes } };
      },
    });
    renderAt('/sign-in');
    const user = userEvent.setup();
    await password(user);
    expect(await screen.findByRole('heading', { name: 'Set up your authenticator' })).toBeInTheDocument();
    expect(await screen.findByTestId('factor-secret')).toHaveTextContent('GEZD GNBV GY3T QOJQ');
    expect(screen.getByRole('img', { name: 'QR code of the setup key for an authenticator app' }).querySelector('path')?.getAttribute('d')).toMatch(/^M4,4h1v1h-1z/);
    await user.type(screen.getByLabelText('Code from the app'), '111111');
    await user.click(screen.getByRole('button', { name: 'Confirm and sign in' }));
    expect(await screen.findByText(/code was not accepted/)).toBeInTheDocument();
    await user.type(screen.getByLabelText('Code from the app'), '287 082');
    await user.click(screen.getByRole('button', { name: 'Confirm and sign in' }));
    expect(await screen.findByRole('heading', { name: 'Save your recovery codes' })).toBeInTheDocument();
    expect(screen.getByText('abcd-efgh-09')).toBeInTheDocument();
    const next = screen.getByRole('button', { name: 'Continue to the console' });
    expect(next).toBeDisabled();
    await user.click(screen.getByLabelText('I have saved these codes.'));
    await user.click(next);
    await waitFor(() => expect(screen.getByTestId('location')).not.toHaveTextContent('/sign-in'));
    expect(s.callsTo('POST /api/v1/session/factor').map((c) => c.body)).toEqual([{ code: '111111' }, { code: '287082' }]);
  });

  it('checks a code at a later sign-in and returns to the password when the step has ended', async () => {
    fakeServer({
      'GET /api/v1/me': error(401, 'session_ended'),
      'POST /api/v1/session': { status: 200, body: { nextStep: 'verify_factor' } },
      'POST /api/v1/session/factor': error(401, 'sign_in_refused'),
    });
    renderAt('/sign-in');
    const user = userEvent.setup();
    await password(user);
    await user.type(await screen.findByLabelText('Code or recovery code'), 'abcd-efgh-01');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByText(/sign-in step has ended/)).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
  });

  it('leads back to the landing page', async () => {
    fakeServer({ 'GET /api/v1/me': error(401, 'session_ended') });
    renderAt('/sign-in');
    expect(await screen.findByRole('link', { name: /Back to the ClassGuard website/ })).toHaveAttribute('href', '/welcome/');
  });

  it('names a suspended organization (D-192)', async () => {
    fakeServer({
      'GET /api/v1/me': error(401, 'session_ended'),
      'POST /api/v1/session': error(403, 'organization_suspended'),
    });
    renderAt('/sign-in');
    const user = userEvent.setup();
    await password(user);
    expect(await screen.findByText(/organization is suspended/)).toBeInTheDocument();
  });

  it('signs in a platform operator without a sign-in name', async () => {
    const s = fakeServer({
      'GET /api/v1/me': error(401, 'session_ended'),
      'POST /api/v1/operator-session': { status: 200, body: { nextStep: 'verify_factor' } },
    });
    renderAt('/sign-in?operator');
    const user = userEvent.setup();
    expect(await screen.findByRole('heading', { name: 'Operator sign-in' })).toBeInTheDocument();
    expect(screen.queryByLabelText('Organization sign-in name')).toBeNull();
    await password(user, true);
    expect(await screen.findByLabelText('Code or recovery code')).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/operator-session')[0]?.body).toEqual({
      email: 'aziza@example.org',
      password: 'long enough password',
    });
  });
});

describe('verification of the own session (FR-IAM-005)', () => {
  it('asks for a code on verification_required and sends the request once more', async () => {
    let verified = false;
    const s = fakeServer({
      'POST /api/v1/me/factor/recovery-codes': () =>
        verified ? { status: 200, body: { recoveryCodes: ['x'] } } : error(403, 'verification_required'),
      'POST /api/v1/session/verify': () => {
        verified = true;
        return { status: 204 };
      },
    });
    function Probe() {
      return (
        <button onClick={() => void request('/api/v1/me/factor/recovery-codes', { method: 'POST' }).then(() => {
          document.title = 'done';
        })}>
          go
        </button>
      );
    }
    render(<VerifyProvider><Probe /></VerifyProvider>);
    const user = userEvent.setup();
    await user.click(screen.getByRole('button', { name: 'go' }));
    await user.type(await screen.findByLabelText('Authenticator code'), '123456');
    await user.click(screen.getByRole('button', { name: 'Confirm' }));
    await screen.findByRole('button', { name: 'go' });
    await expect.poll(() => document.title).toBe('done');
    expect(s.callsTo('POST /api/v1/me/factor/recovery-codes')).toHaveLength(2);
    expect(s.callsTo('POST /api/v1/session/verify')[0]?.body).toEqual({ code: '123456' });
  });
});
