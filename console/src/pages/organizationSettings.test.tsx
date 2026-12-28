import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { renderAt } from '../test/render';
import { error, fakeServer, me } from '../test/server';

const SETTINGS = {
  name: 'School 7', signInName: 'school-7', state: 'active', createdAt: '2026-12-01T08:00:00Z', revision: 3,
  language: 'uz',
  kind: 'school',
};

describe('organization language (D-236, map 20.16)', () => {
  it('shows the language to everyone and lets the Owner change it with the revision', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me(['organization.manage', 'device.read'], 'owner') },
      'GET /api/v1/organization': { status: 200, body: SETTINGS },
      'PATCH /api/v1/organization': ({ body }) => ({
        status: 200, body: { ...SETTINGS, language: (body as { language: string }).language, revision: 4 },
      }),
    });
    const user = userEvent.setup();
    renderAt('/organization');
    const form = await screen.findByRole('form', { name: 'Language of e-mails and reports' });
    expect(screen.getAllByText("O'zbekcha").length).toBeGreaterThan(0);
    const save = within(form).getByRole('button', { name: 'Save language' });
    expect(save).toBeDisabled();
    await user.selectOptions(within(form).getByRole('combobox', { name: 'Language' }), 'ru');
    await user.click(save);
    await waitFor(() => expect(server.callsTo('PATCH /api/v1/organization')).toHaveLength(1));
    expect(server.callsTo('PATCH /api/v1/organization')[0]!.body).toEqual({ language: 'ru', revision: 3 });
    expect(await screen.findByText('E-mails and reports will be written in Русский.')).toBeInTheDocument();
  });

  it('reloads when someone else changed the organization, and hides the form from other roles', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me(['organization.manage', 'device.read'], 'owner') },
      'GET /api/v1/organization': { status: 200, body: SETTINGS },
      'PATCH /api/v1/organization': error(409, 'old_revision', 'revision'),
    });
    const user = userEvent.setup();
    renderAt('/organization');
    const form = await screen.findByRole('form', { name: 'Language of e-mails and reports' });
    await user.selectOptions(within(form).getByRole('combobox', { name: 'Language' }), 'en');
    await user.click(within(form).getByRole('button', { name: 'Save language' }));
    expect(await screen.findByText(/Someone else changed the organization/)).toBeInTheDocument();
    await waitFor(() => expect(server.callsTo('GET /api/v1/organization').length).toBeGreaterThan(1));
  });

  it('lets the Owner change the kind of organization, and then the console uses its words (D-288)', async () => {
    let kind = 'school';
    const server = fakeServer({
      'GET /api/v1/me': () => {
        const answer = me(['organization.manage', 'device.read'], 'owner');
        return { status: 200, body: { ...answer, organization: { ...answer.organization, kind } } };
      },
      'GET /api/v1/organization': { status: 200, body: SETTINGS },
      'PATCH /api/v1/organization': ({ body }) => {
        kind = (body as { kind: string }).kind;
        return { status: 200, body: { ...SETTINGS, kind, revision: 4 } };
      },
    });
    const user = userEvent.setup();
    renderAt('/organization');
    const form = await screen.findByRole('form', { name: 'Kind of organization' });
    await user.selectOptions(within(form).getByRole('combobox', { name: 'Kind' }), 'company');
    await user.click(within(form).getByRole('button', { name: 'Save kind' }));
    await waitFor(() => expect(server.callsTo('PATCH /api/v1/organization')).toHaveLength(1));
    expect(server.callsTo('PATCH /api/v1/organization')[0]!.body).toEqual({ kind: 'company', revision: 3 });
    expect(await screen.findByText('The console now uses the words of: Company.')).toBeInTheDocument();
    // The session is read again, so the menu and every page switch to the company's words.
    await waitFor(() => expect(server.callsTo('GET /api/v1/me').length).toBeGreaterThan(1));
  });

  it('is read-only for users who are not the Owner', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me(['device.read']) },
      'GET /api/v1/organization': { status: 200, body: { ...SETTINGS, language: 'ru' } },
    });
    renderAt('/organization');
    expect(await screen.findByText('Русский')).toBeInTheDocument();
    expect(screen.queryByRole('form', { name: 'Language of e-mails and reports' })).not.toBeInTheDocument();
  });
});
