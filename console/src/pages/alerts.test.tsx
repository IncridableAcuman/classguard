import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { renderAt } from '../test/render';
import { error, fakeServer, IT_ADMIN, me, READ_ONLY } from '../test/server';

const OPEN = {
  id: 'a-1', deviceId: 'd-1', deviceName: 'Lab-PC-01', kind: 'disk_low', level: 'critical',
  openedAt: '2026-12-26T09:00:00Z', seenAt: '2026-12-26T10:00:00Z', closedAt: null, acknowledgedAt: null,
  acknowledgedByName: null,
};
const CLOSED = { ...OPEN, id: 'a-2', kind: 'offline_long', level: 'warning', closedAt: '2026-12-26T09:30:00Z',
  acknowledgedAt: '2026-12-26T09:10:00Z', acknowledgedByName: 'Aziza Admin' };
const ALL = ['offline_long', 'metrics_missing', 'agent_restarts', 'rules_failing', 'disk_low', 'cpu_high',
  'memory_high', 'suspected_copy'];

function serve(permissions: string[], extra: Parameters<typeof fakeServer>[0] = {}) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(permissions) },
    'GET /api/v1/alerts': (call) => ({ status: 200, body: call.query.get('state') === 'closed'
      ? { items: [CLOSED], fresh: 1 } : { items: [OPEN], fresh: 1 } }),
    'GET /api/v1/alert-settings': { status: 200, body: { disabledKinds: [], revision: 0, kinds: ALL } },
    'GET /api/v1/me/alert-preferences': { status: 200, body: { mutedKinds: [] } },
    ...extra,
  });
}

describe('alerts', () => {
  it('shows open alerts, the history and the count in the header', async () => {
    serve(READ_ONLY);
    renderAt('/alerts');
    const row = (await screen.findByRole('link', { name: 'Lab-PC-01' })).closest('tr')!;
    expect(within(row).getByText('System disk almost full')).toBeInTheDocument();
    expect(within(row).getByText('Critical')).toBeInTheDocument();
    expect(await screen.findByTestId('alert-indicator')).toHaveAccessibleName('1 new alert');
    // Read-only: no acknowledge, organization kinds cannot be changed.
    expect(screen.queryByRole('button', { name: /Acknowledge/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Save alert kinds' })).not.toBeInTheDocument();
    await userEvent.setup().click(screen.getByRole('button', { name: 'History' }));
    const closed = (await screen.findByRole('cell', { name: 'Offline for more than 24 hours' })).closest('tr')!;
    expect(closed).toHaveTextContent('Aziza Admin,');
  });

  it('acknowledges an alert and saves the kinds of the organization and of the user', async () => {
    const server = serve(IT_ADMIN, {
      'POST /api/v1/alerts/a-1/acknowledge': { status: 204 },
      'PUT /api/v1/alert-settings': error(409, 'old_revision', 'revision'),
      'PUT /api/v1/me/alert-preferences': { status: 200, body: { mutedKinds: ['cpu_high'] } },
    });
    renderAt('/alerts');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Acknowledge System disk almost full on Lab-PC-01' }));
    expect(await screen.findByText('Alert of Lab-PC-01 acknowledged.')).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/alerts/a-1/acknowledge')).toHaveLength(1);

    const org = screen.getByRole('region', { name: 'Alerts the organization raises' });
    await user.click(within(org).getByRole('checkbox', { name: /Looks like a copy/ }));
    await user.click(within(org).getByRole('button', { name: 'Save alert kinds' }));
    expect(await within(org).findByText('Someone else changed the alert kinds. Reload the page.')).toBeInTheDocument();
    expect(server.callsTo('PUT /api/v1/alert-settings')[0]?.body).toEqual({ disabledKinds: ['suspected_copy'], revision: 0 });

    await user.click(screen.getByRole('checkbox', { name: 'Notify me: Processor above 90 % for 15 minutes' }));
    await user.click(screen.getByRole('button', { name: 'Save my choices' }));
    expect(await screen.findByText('Your notification choices are saved.')).toBeInTheDocument();
    expect(server.callsTo('PUT /api/v1/me/alert-preferences')[0]?.body).toEqual({ mutedKinds: ['cpu_high'] });
  });
});
