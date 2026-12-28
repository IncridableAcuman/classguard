import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import * as landingPage from '../lib/landing';
import { renderAt } from '../test/render';
import { error, fakeServer, me, page, READ_ONLY } from '../test/server';

describe('authentication and protected routes', () => {
  it('sends an anonymous visitor to sign-in and back to the page after a complete sign-in', async () => {
    let signedIn = false;
    const server = fakeServer({
      'GET /api/v1/me': () => (signedIn ? { status: 200, body: me() } : error(401, 'session_ended')),
      'POST /api/v1/session': () => {
        signedIn = true;
        return { status: 200, body: { nextStep: 'none' } };
      },
      'GET /api/v1/devices': page([]),
      'GET /api/v1/groups': page([]),
    });
    renderAt('/groups');
    expect(await screen.findByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
    const user = userEvent.setup();
    await user.type(screen.getByLabelText('Organization sign-in name'), 'school-7');
    await user.type(screen.getByLabelText('E-mail address'), 'aziza@example.org');
    await user.type(screen.getByLabelText('Password'), 'Tashkent-river-42');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('heading', { name: 'Groups' })).toBeInTheDocument();
    expect(screen.getByTestId('location')).toHaveTextContent('/groups');
    expect(server.callsTo('POST /api/v1/session')[0]?.body).toEqual({
      signInName: 'school-7',
      email: 'aziza@example.org',
      password: 'Tashkent-river-42',
    });
    // Nothing of the session or the password is kept in browser storage.
    expect(window.localStorage.length).toBe(0);
    expect(window.sessionStorage.length).toBe(0);
  });

  it('shows the neutral refusal and clears the password', async () => {
    fakeServer({ 'GET /api/v1/me': error(401, 'session_ended'), 'POST /api/v1/session': error(401, 'sign_in_refused') });
    renderAt('/sign-in');
    const user = userEvent.setup();
    await user.type(await screen.findByLabelText('Organization sign-in name'), 'school-7');
    await user.type(screen.getByLabelText('E-mail address'), 'a@example.org');
    await user.type(screen.getByLabelText('Password'), 'wrong');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByText(/Sign-in refused/)).toBeInTheDocument();
    expect(screen.getByLabelText('Password')).toHaveValue('');
  });

  it('asks for the second factor without pretending to sign in (D-181)', async () => {
    const server = fakeServer({
      'GET /api/v1/me': error(401, 'session_ended'),
      'POST /api/v1/session': { status: 200, body: { nextStep: 'verify_factor' } },
    });
    renderAt('/sign-in');
    const user = userEvent.setup();
    await user.type(await screen.findByLabelText('Organization sign-in name'), 'school-7');
    await user.type(screen.getByLabelText('E-mail address'), 'a@example.org');
    await user.type(screen.getByLabelText('Password'), 'right-password');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('heading', { name: 'Second factor' })).toBeInTheDocument();
    expect(screen.getByTestId('location')).toHaveTextContent('/sign-in');
    expect(server.callsTo('GET /api/v1/me')).toHaveLength(1);
  });

  it('validates the sign-in form before sending', async () => {
    const server = fakeServer({ 'GET /api/v1/me': error(401, 'session_ended') });
    renderAt('/sign-in');
    await userEvent.setup().click(await screen.findByRole('button', { name: 'Sign in' }));
    expect(screen.getByRole('alert')).toHaveTextContent(/Enter the organization sign-in name/);
    expect(server.callsTo('POST /api/v1/session')).toHaveLength(0);
  });

  it('returns to sign-in with a notice when the server ends the session', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/devices': error(401, 'session_ended'),
      'GET /api/v1/groups': page([]),
    });
    renderAt('/devices');
    expect(await screen.findByText(/Your session has ended/)).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
  });

  it('signs out on the server and opens the landing page', async () => {
    const landing = vi.spyOn(landingPage, 'goToLanding').mockImplementation(() => {});
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/devices': page([]),
      'GET /api/v1/groups': page([]),
      'DELETE /api/v1/session': { status: 204 },
    });
    renderAt('/devices');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Sign out' }));
    // A confirmation first: Cancel keeps the session.
    const dialog = await screen.findByRole('dialog', { name: 'Sign out of ClassGuard?' });
    await user.click(within(dialog).getByRole('button', { name: 'Cancel' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(server.callsTo('DELETE /api/v1/session')).toHaveLength(0);
    await user.click(screen.getByRole('button', { name: 'Sign out' }));
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Sign out' }));
    expect(await screen.findByText('Signing out')).toBeInTheDocument();
    await waitFor(() => expect(landing).toHaveBeenCalledTimes(1));
    expect(server.callsTo('DELETE /api/v1/session')).toHaveLength(1);
  });

  it('shows the forbidden state without device.read and hides the navigation', async () => {
    fakeServer({ 'GET /api/v1/me': { status: 200, body: me(['policy.read'], 'custom') } });
    renderAt('/devices');
    expect(await screen.findByText('Not permitted')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Devices' })).not.toBeInTheDocument();
  });

  it('sends the Owner on a Platform Operator page to the operator sign-in', async () => {
    const assign = vi.fn();
    vi.stubGlobal('location', { ...window.location, assign });
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me(['user.manage', 'audit.read', 'device.read', 'organization.manage'], 'owner') },
      'DELETE /api/v1/session': { status: 204 },
    });
    renderAt('/organizations');
    expect(await screen.findByRole('heading', { name: 'Platform Operator page' })).toBeInTheDocument();
    expect(screen.queryByText('Not permitted')).not.toBeInTheDocument();
    await userEvent.setup().click(screen.getByRole('button', { name: 'Sign in as Platform Operator' }));
    await waitFor(() => expect(assign).toHaveBeenCalledWith('/sign-in?operator'));
    expect(server.callsTo('DELETE /api/v1/session')).toHaveLength(1);
    vi.unstubAllGlobals();
  });

  it('tells a Platform Operator that devices belong to organizations', async () => {
    fakeServer({ 'GET /api/v1/me': { status: 200, body: { ...me(READ_ONLY), organization: null } } });
    renderAt('/devices');
    expect(await screen.findByText('Not available for Platform Operators')).toBeInTheDocument();
  });

  it('offers a retry when the session cannot be loaded', async () => {
    let fail = true;
    fakeServer({
      'GET /api/v1/me': () => (fail ? error(503, 'overloaded') : { status: 200, body: me() }),
      'GET /api/v1/devices': page([]),
      'GET /api/v1/groups': page([]),
    });
    renderAt('/devices');
    expect(await screen.findByText(/server is busy/)).toBeInTheDocument();
    fail = false;
    await userEvent.setup().click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByRole('heading', { name: 'Devices' })).toBeInTheDocument();
  });
});
