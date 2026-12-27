import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { ApiDescription } from '../api/integrations';
import { renderAt } from '../test/render';
import { fakeServer, me } from '../test/server';

const OWNER = ['user.manage', 'device.read', 'policy.read', 'audit.read'];
const NO_SIEM = {
  configured: false, enabled: false, host: null, port: 6514, caCertificate: null, revision: 0, sentTotal: 0,
  lastSentAt: null, lastFailureAt: null, lastFailure: null,
};

const DESCRIPTION: ApiDescription = {
  info: { title: 'ClassGuard console API', version: '1' },
  paths: {
    '/api/v1/devices': {
      get: {
        summary: 'List computers',
        description: 'Computers the user reaches.',
        parameters: [{ $ref: '#/components/parameters/Cursor' },
          { name: 'state', in: 'query', schema: { type: 'string', enum: ['active', 'retired'] }, description: 'Filter.' }],
        responses: {
          '200': { description: 'A page.', content: { 'application/json': { schema: {
            type: 'object', required: ['items'], properties: {
              items: { type: 'array', items: { $ref: '#/components/schemas/Device' } },
              nextCursor: { type: ['string', 'null'] } } } } } },
          '401': { $ref: '#/components/responses/Error' },
        },
        'x-classguard-access': { access: 'permission', permission: 'device.read', verification: false,
          wholeOrganization: false, apiToken: true },
      },
    },
    '/api/v1/rooms': {
      post: {
        summary: 'Create a room',
        requestBody: { content: { 'application/json': { schema: { type: 'object', required: ['name'], properties: {
          name: { type: 'string', description: 'Shown to teachers.' }, capacity: { type: 'integer' } } } } } },
        responses: { '201': { description: 'Created.' } },
        'x-classguard-access': { access: 'permission', permission: 'group.manage', verification: false,
          wholeOrganization: true, apiToken: false },
      },
    },
  },
  components: {
    parameters: { Cursor: { name: 'cursor', in: 'query', schema: { type: 'string' }, description: 'From nextCursor.' } },
    schemas: { Device: { type: 'object', properties: { id: { type: 'string', format: 'uuid' } } } },
    responses: { Error: { description: 'An error.' } },
  },
};

function server() {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(OWNER, 'owner') },
    'GET /api/v1/api-tokens': { status: 200, body: { items: [], permissions: ['device.read'] } },
    'GET /api/v1/webhooks': { status: 200, body: { items: [], events: [] } },
    'GET /api/v1/siem-settings': { status: 200, body: NO_SIEM },
    'GET /api/v1/api-description': { status: 200, body: DESCRIPTION },
  });
}

describe('API documentation (map 18.8)', () => {
  afterEach(() => vi.restoreAllMocks());

  it('explains how another program reads with a token', async () => {
    server();
    renderAt('/integrations');
    expect(await screen.findByRole('heading', { name: 'Getting started with the API' })).toBeInTheDocument();
    expect(screen.getByTestId('api-example')).toHaveTextContent('curl -H "Authorization: Bearer cg_..."');
    expect(screen.getByTestId('api-example')).toHaveTextContent('/api/v1/devices');
    const errors = screen.getByRole('table', { name: 'Common errors' });
    expect(within(errors).getByText('token_refused')).toBeInTheDocument();
    expect(within(errors).getByText('limit_reached')).toBeInTheDocument();
  });

  it('shows the permission of each route and opens its parameters, fields and answers', async () => {
    server();
    renderAt('/integrations');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Show the API reference' }));
    const routes = await screen.findByRole('table', { name: 'API routes' });
    expect(within(routes).getByText('device.read')).toBeInTheDocument();
    expect(within(routes).getByText('group.manage')).toBeInTheDocument();

    await user.click(within(routes).getByRole('button', { name: 'Details of GET /api/v1/devices' }));
    const details = screen.getByTestId('route-details');
    expect(details).toHaveTextContent('Needs the permission device.read');
    expect(details).toHaveTextContent('An API token may call it');
    const params = within(details).getByRole('table', { name: 'Parameters' });
    expect(within(params).getByText('cursor')).toBeInTheDocument();
    expect(within(params).getByText('From nextCursor.')).toBeInTheDocument();
    expect(within(params).getByText('one of active, retired')).toBeInTheDocument();
    expect(details).toHaveTextContent('items: array of Device · nextCursor: string | null');
    expect(details).toHaveTextContent('401 An error.');

    await user.click(within(routes).getByRole('button', { name: 'Details of POST /api/v1/rooms' }));
    const room = screen.getByTestId('route-details');
    expect(room).toHaveTextContent('also needs the whole organization');
    expect(room).toHaveTextContent('Not for API tokens');
    const body = within(room).getByRole('table', { name: 'Request fields (JSON)' });
    expect(within(body).getByText('Shown to teachers.')).toBeInTheDocument();
  });

  it('filters to the routes for tokens and downloads the description', async () => {
    server();
    const created = vi.fn((_: Blob) => 'blob:description');
    Object.assign(URL, { createObjectURL: created, revokeObjectURL: vi.fn() });
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});
    renderAt('/integrations');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Show the API reference' }));
    const routes = await screen.findByRole('table', { name: 'API routes' });
    await user.click(screen.getByLabelText('Only routes for API tokens'));
    expect(within(routes).getByText('List computers')).toBeInTheDocument();
    expect(within(routes).queryByText('Create a room')).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Download the description (JSON)' }));
    expect(click).toHaveBeenCalledTimes(1);
    const blob = created.mock.calls[0]![0];
    expect(JSON.parse(await blob.text())).toEqual(DESCRIPTION);
  });
});
