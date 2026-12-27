import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { ServerLogLine, ServerLogPage } from '../api/operations';
import { renderAt } from '../test/render';
import { fakeServer, me } from '../test/server';

const OPERATOR = { ...me(['org.manage', 'service.view', 'release.manage'], 'platform_operator'), organization: null };
const REQUEST = '0a1b2c3d-1111-4222-8333-444455556666';

function line(number: number, overrides: Partial<ServerLogLine> = {}): ServerLogLine {
  return {
    number, time: '2027-01-10T10:00:00Z', level: 'INFO', logger: 'uz.classguard.device.internal.DeviceAlerts',
    message: `line ${number}`, request: null, organization: null, failure: false,
    json: `{"time":"2027-01-10T10:00:00Z","level":"INFO","message":"line ${number}"}`, ...overrides,
  };
}

function logPage(lines: ServerLogLine[], more = false): ServerLogPage {
  return { lines, more, kept: 3, capacity: 5000, keptSince: '2027-01-10T08:00:00Z', startedAt: '2027-01-10T08:00:00Z' };
}

describe('server log page (map 18.9, D-266)', () => {
  it('shows the newest lines, filters and loads older lines', async () => {
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/operations/log': ({ query }) => {
        if (query.get('before') === '2') return { status: 200, body: logPage([line(1)]) };
        if (query.get('level') === 'ERROR') {
          return { status: 200, body: logPage([line(3, { level: 'ERROR', message: 'job failed', failure: true, request: REQUEST })]) };
        }
        return { status: 200, body: logPage([line(3, { level: 'WARN', request: REQUEST }), line(2)], true) };
      },
    });
    renderAt('/operations/log');
    const list = await screen.findByTestId('log-lines');
    expect(within(list).getByText('line 3')).toBeInTheDocument();
    expect(within(list).getByText('WARN')).toBeInTheDocument();
    expect(screen.getByTestId('log-kept')).toHaveTextContent('3 of at most 5000 lines');

    const user = userEvent.setup();
    await user.click(screen.getByRole('button', { name: 'Older lines' }));
    expect(await within(list).findByText('line 1')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Older lines' })).toBeNull();

    await user.selectOptions(screen.getByLabelText('Level'), 'ERROR');
    await user.click(screen.getByRole('button', { name: 'Apply' }));
    expect(await screen.findByText('job failed')).toBeInTheDocument();
    expect(s.callsTo('GET /api/v1/operations/log').at(-1)?.query.get('level')).toBe('ERROR');

    await user.click(screen.getByRole('button', { name: 'Error details' }));
    expect(screen.getByText(/"message": "line 3"/)).toBeInTheDocument();
  });

  it('shows only one request after a click on its number', async () => {
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/operations/log': { status: 200, body: logPage([line(3, { request: REQUEST })]) },
    });
    renderAt('/operations/log');
    await screen.findByTestId('log-lines');
    await userEvent.setup().click(screen.getByRole('button', { name: REQUEST.slice(0, 8) }));
    await screen.findByTestId('log-lines');
    expect(s.callsTo('GET /api/v1/operations/log').at(-1)?.query.get('request')).toBe(REQUEST);
  });

  it('refuses a request number with other characters before asking the server', async () => {
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/operations/log': { status: 200, body: logPage([]) },
    });
    renderAt('/operations/log');
    expect(await screen.findByText('No line matches the filter.')).toBeInTheDocument();
    const user = userEvent.setup();
    await user.type(screen.getByLabelText('Request number'), 'a b');
    await user.click(screen.getByRole('button', { name: 'Apply' }));
    expect(screen.getByRole('alert')).toHaveTextContent('A request number has letters');
    expect(s.callsTo('GET /api/v1/operations/log')).toHaveLength(1);
  });

  it('is reached from the Operations page', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/operations': { status: 500, body: { code: 'internal', message: 'x', field: null, requestId: null } },
    });
    renderAt('/operations');
    expect(await screen.findByRole('link', { name: 'Server log' })).toHaveAttribute('href', '/operations/log');
  });
});
