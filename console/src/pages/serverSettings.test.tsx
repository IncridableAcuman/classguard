import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { ServiceSettings } from '../api/operations';
import { renderAt } from '../test/render';
import { error, fakeServer, IT_ADMIN, me } from '../test/server';

const OPERATOR = { ...me(['org.manage', 'service.view', 'release.manage'], 'platform_operator'), organization: null };

function settings(overrides: Partial<ServiceSettings> = {}): ServiceSettings {
  return {
    support: { name: 'Help desk', email: 'help@example.org', phone: null, link: null },
    announcement: null,
    defaultLanguage: 'uz',
    revision: 4,
    changedAt: '2027-01-10T09:00:00Z',
    changedByName: 'Olim Operator',
    startup: [
      { key: 'classguard.server.port', value: '8443', set: true, secret: false },
      { key: 'classguard.tls.private-key-file', value: null, set: true, secret: true },
      { key: 'classguard.monitoring.token-file', value: null, set: false, secret: true },
    ],
    ...overrides,
  };
}

describe('server settings page (map 18.1, D-268)', () => {
  it('saves the contact, an announcement and the language with the revision read', async () => {
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/operations/settings': { status: 200, body: settings() },
      'PUT /api/v1/operations/settings': { status: 204 },
    });
    renderAt('/operations/settings');
    const name = await screen.findByLabelText('Support name');
    expect(name).toHaveValue('Help desk');
    const user = userEvent.setup();
    await user.type(screen.getByLabelText('Phone'), '+998 71 200-00-00');
    await user.type(screen.getByLabelText('Text'), 'Update tonight at 22:00');
    await user.selectOptions(screen.getByLabelText('Kind'), 'warning');
    await user.selectOptions(within(screen.getByRole('form', { name: 'Server settings' })).getByLabelText('Language'), 'ru');
    await user.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('Settings saved.')).toBeInTheDocument();
    expect(s.callsTo('PUT /api/v1/operations/settings')[0]!.body).toEqual({
      support: { name: 'Help desk', email: 'help@example.org', phone: '+998 71 200-00-00', link: '' },
      announcement: { message: 'Update tonight at 22:00', level: 'warning', until: null },
      defaultLanguage: 'ru',
      revision: 4,
    });
  });

  it('shows secret startup settings only as set, and says when someone changed the settings meanwhile', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/operations/settings': { status: 200, body: settings() },
      'PUT /api/v1/operations/settings': error(409, 'revision_conflict', 'revision'),
    });
    renderAt('/operations/settings');
    const startup = await screen.findByTestId('startup-settings');
    expect(within(startup).getByText('8443')).toBeInTheDocument();
    expect(within(startup).getByText('Secret file set')).toBeInTheDocument();
    expect(within(startup).getByText('Not set')).toBeInTheDocument();
    await userEvent.setup().click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Someone changed the settings meanwhile');
  });

  it('refuses a link without https before asking the server', async () => {
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/operations/settings': { status: 200, body: settings() },
    });
    renderAt('/operations/settings');
    const user = userEvent.setup();
    await user.type(await screen.findByLabelText('Web or Telegram link'), 'http://t.me/help');
    await user.click(screen.getByRole('button', { name: 'Save' }));
    expect(screen.getByRole('alert')).toHaveTextContent('https://');
    expect(s.callsTo('PUT /api/v1/operations/settings')).toHaveLength(0);
  });

  it('shows the announcement to every signed-in user and the contact on the profile page', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
      'GET /api/v1/service-state': {
        status: 200,
        body: {
          maintenance: null, disabledFeatures: [],
          announcement: { message: 'Update tonight at 22:00', level: 'warning', until: null },
          support: { name: 'Help desk', email: 'help@example.org', phone: '+998 71 200-00-00', link: 'https://t.me/help' },
        },
      },
    });
    renderAt('/profile');
    expect(await screen.findByTestId('announcement')).toHaveTextContent('Update tonight at 22:00');
    const help = await screen.findByTestId('support-contact');
    expect(within(help).getByRole('link', { name: '+998 71 200-00-00' })).toHaveAttribute('href', 'tel:+998712000000');
    expect(within(help).getByRole('link', { name: 't.me/help' })).toHaveAttribute('rel', 'noopener noreferrer');
  });

  it('shows the support contact on the sign-in page', async () => {
    fakeServer({
      'GET /api/v1/me': error(401, 'session_ended'),
      'GET /api/v1/public-settings': {
        status: 200,
        body: { support: { name: null, email: 'help@example.org', phone: null, link: null }, defaultLanguage: 'uz' },
      },
    });
    renderAt('/sign-in');
    const help = await screen.findByTestId('support-contact');
    expect(within(help).getByRole('link', { name: 'help@example.org' })).toHaveAttribute('href', 'mailto:help@example.org');
  });

  it('is reached from the Operations page', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/operations': error(500, 'internal'),
    });
    renderAt('/operations');
    expect(await screen.findByRole('link', { name: 'Server settings' })).toHaveAttribute('href', '/operations/settings');
  });
});
