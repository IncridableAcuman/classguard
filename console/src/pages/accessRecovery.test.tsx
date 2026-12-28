import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { renderAt } from '../test/render';
import { error, fakeServer, me, page } from '../test/server';

const OPERATOR = { ...me(['org.manage', 'service.view', 'release.manage'], 'platform_operator'), organization: null };
const ORG_ID = '7c1e8a52-1111-4222-8333-944455556666';
const OPERATOR_ROUTES = {
  'GET /api/v1/me': { status: 200, body: OPERATOR },
  'GET /api/v1/organizations': page([{ id: ORG_ID, name: 'School 7', signInName: 'school-7', state: 'active', deviceCount: 31 }]),
  'GET /api/v1/platform/audit-check': { status: 200, body: { checkedAt: null, result: null, details: {},
    lastOutsideSaveAt: null, lastOutsideSaveResult: null, warnings: [] } },
};
const WAITING = {
  id: 'r-1', ownerEmail: 'owner@school7.uz', lost: 'password', state: 'waiting', startedAt: '2026-12-27T08:00:00Z',
  earliestCompletion: '2026-12-30T08:00:00Z', waitHours: 72, startedByName: 'Platform Operator',
  contact: '+998 90 123 45 67 (director)', contactNote: 'Called the director', finishedAt: null, finishedByName: null,
};
const SETTINGS = {
  name: 'School 7', signInName: 'school-7', state: 'active', createdAt: '2026-12-01T08:00:00Z', revision: 3,
  language: 'uz',
  kind: 'school',
};

describe('access recovery by the Platform Operator (FR-IAM-006, D-247)', () => {
  it('starts a recovery for an owner and shows the one-time code once', async () => {
    const server = fakeServer({
      ...OPERATOR_ROUTES,
      [`GET /api/v1/organizations/${ORG_ID}/access-recovery`]: { status: 200, body: {
        contact: '+998 90 123 45 67 (director)', contactUsableFrom: null, items: [] } },
      [`POST /api/v1/organizations/${ORG_ID}/access-recovery`]: { status: 201, body: {
        id: 'r-1', code: 'k7Rm-xP3d-Ws9q-HtZ4', earliestCompletion: '2026-12-30T08:00:00Z', waitHours: 72 } },
    });
    renderAt('/organizations');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Access recovery of School 7' }));
    const dialog = await screen.findByRole('dialog');
    expect(await within(dialog).findByText('+998 90 123 45 67 (director)')).toBeInTheDocument();
    await user.type(within(dialog).getByLabelText('E-mail address of the owner'), 'owner@school7.uz');
    await user.selectOptions(within(dialog).getByLabelText('What was lost'), 'factor');
    await user.type(within(dialog).getByLabelText('How you reached the contact and checked the identity'), 'Called the director');
    await user.click(within(dialog).getByRole('button', { name: 'Continue' }));
    expect(within(dialog).getByText(/Every user of the organization is told. Press Start again/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Start' }));
    expect(await within(dialog).findByTestId('recovery-code')).toHaveTextContent('k7Rm-xP3d-Ws9q-HtZ4');
    expect(within(dialog).getByText(/types this code in place of the authenticator code/)).toBeInTheDocument();
    expect(server.callsTo(`POST /api/v1/organizations/${ORG_ID}/access-recovery`)[0]!.body).toEqual({
      ownerEmail: 'owner@school7.uz', lost: 'factor', contactNote: 'Called the director' });
  });

  it('refuses without a usable contact and names a wrong owner', async () => {
    fakeServer({
      ...OPERATOR_ROUTES,
      [`GET /api/v1/organizations/${ORG_ID}/access-recovery`]: { status: 200, body: {
        contact: null, contactUsableFrom: null, items: [WAITING] } },
    });
    renderAt('/organizations');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Access recovery of School 7' }));
    const dialog = await screen.findByRole('dialog');
    expect(await within(dialog).findByText(/needs a recorded recovery contact/)).toBeInTheDocument();
    expect(within(dialog).queryByLabelText('E-mail address of the owner')).not.toBeInTheDocument();
    expect(within(dialog).getByText('owner@school7.uz')).toBeInTheDocument();
  });

  it('tells the operator when the address is not an active owner', async () => {
    fakeServer({
      ...OPERATOR_ROUTES,
      [`GET /api/v1/organizations/${ORG_ID}/access-recovery`]: { status: 200, body: {
        contact: 'phone', contactUsableFrom: '2026-01-01T00:00:00Z', items: [] } },
      [`POST /api/v1/organizations/${ORG_ID}/access-recovery`]: error(422, 'not_an_owner', 'ownerEmail'),
    });
    renderAt('/organizations');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Access recovery of School 7' }));
    const dialog = await screen.findByRole('dialog');
    await user.type(await within(dialog).findByLabelText('E-mail address of the owner'), 'it@school7.uz');
    await user.type(within(dialog).getByLabelText('How you reached the contact and checked the identity'), 'Called');
    await user.click(within(dialog).getByRole('button', { name: 'Continue' }));
    await user.click(within(dialog).getByRole('button', { name: 'Start' }));
    expect(await within(dialog).findByText('No active owner of this organization has this e-mail address.')).toBeInTheDocument();
  });

  it('lets an owner stop a waiting recovery and change the recovery contact', async () => {
    let stopped = false;
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me(['organization.manage', 'user.manage', 'device.read'], 'owner') },
      'GET /api/v1/organization': { status: 200, body: SETTINGS },
      'GET /api/v1/access-recoveries': () => ({ status: 200, body: { items: [
        stopped ? { ...WAITING, state: 'stopped', finishedAt: '2026-12-27T09:00:00Z', finishedByName: 'Aziza Admin' } : WAITING] } }),
      'DELETE /api/v1/access-recoveries/r-1': () => { stopped = true; return { status: 204 }; },
      'GET /api/v1/organization/recovery-contact': { status: 200, body: { contact: 'old phone', changedAt: null, usableFrom: null } },
      'PUT /api/v1/organization/recovery-contact': { status: 200, body: {
        contact: '+998 90 000 00 00', changedAt: '2026-12-27T09:00:00Z', usableFrom: '2099-01-03T09:00:00Z' } },
    });
    renderAt('/organization');
    const user = userEvent.setup();
    const card = await screen.findByRole('region', { name: 'Access recoveries' });
    expect(within(card).getByText(/If you did not expect this recovery/)).toBeInTheDocument();
    await user.click(within(card).getByRole('button', { name: 'Stop the access recovery of owner@school7.uz' }));
    await waitFor(() => expect(server.callsTo('DELETE /api/v1/access-recoveries/r-1')).toHaveLength(1));
    expect(await within(card).findByText('Stopped')).toBeInTheDocument();
    expect(within(card).queryByRole('button', { name: /Stop the access recovery/ })).not.toBeInTheDocument();

    const contact = await screen.findByRole('region', { name: 'Recovery contact' });
    const input = within(contact).getByLabelText('Contact');
    await user.clear(input);
    await user.type(input, '+998 90 000 00 00');
    await user.click(within(contact).getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(server.callsTo('PUT /api/v1/organization/recovery-contact')).toHaveLength(1));
    expect(server.callsTo('PUT /api/v1/organization/recovery-contact')[0]!.body).toEqual({ contact: '+998 90 000 00 00' });
    expect(await within(contact).findByText(/Changed recently: it is used from/)).toBeInTheDocument();
  });

  it('turns the second step into a registration after the code of a recovered factor', async () => {
    const server = fakeServer({
      'GET /api/v1/me': error(401, 'session_ended'),
      'POST /api/v1/session': { status: 200, body: { nextStep: 'verify_factor' } },
      'POST /api/v1/session/factor': { status: 200, body: { nextStep: 'register_factor' } },
      'POST /api/v1/session/factor/registration': {
        status: 200, body: { secret: 'GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ', otpauthUri: 'otpauth://totp/Guardix:a?secret=X' },
      },
    });
    renderAt('/sign-in');
    const user = userEvent.setup();
    await user.type(await screen.findByLabelText('Organization sign-in name'), 'school-7');
    await user.type(await screen.findByLabelText('E-mail address'), 'owner@school7.uz');
    await user.type(screen.getByLabelText('Password'), 'long enough password');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    await user.type(await screen.findByLabelText('Code or recovery code'), 'k7Rm-xP3d-Ws9q-HtZ4');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('heading', { name: 'Set up your authenticator' })).toBeInTheDocument();
    expect(await screen.findByTestId('factor-secret')).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/session/factor')[0]!.body).toEqual({ code: 'k7Rm-xP3d-Ws9q-HtZ4' });
  });
});
