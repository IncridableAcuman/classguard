import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { renderAt } from '../test/render';
import { error, fakeServer, IT_ADMIN, me } from '../test/server';
import type { Dashboard, DashboardWidgets } from '../api/types';

const FULL: Dashboard = {
  serverTime: '2026-12-24T10:00:00Z',
  devices: { total: 12, byState: { pending: 2, active: 9, revoked: 1 }, byOs: { windows: 10, linux: 2, macos: 0 },
    byOwnership: { corporate: 12 }, agentVersions: [{ name: '1.0.0', devices: 9 }] },
  organization: { branches: 2, rooms: 5, departments: 1, groups: 3, devicesWithoutRoom: 1 },
  connections: { online: 7, offline: 3, neverConnected: 2, seenLast24Hours: 9, seenLast7Days: 10 },
  security: { suspectedCopies: 1, keyProtection: { tpm: 8, file: 1 }, openCritical: 2, openWarning: 4,
    openAlertsByKind: { disk_low: 2 }, revokedLast30Days: 1, devicesWithUnwanted: 3 },
  applications: { devicesWithInventory: 9, distinctPrograms: 140, topPrograms: [{ name: '<b>Chrome</b>', devices: 9 }],
    unwantedPatterns: 2, devicesWithUnwanted: 3, topUnwanted: [{ name: 'Game', devices: 3 }] },
  compliance: { total: 10, states: { current: 8, outdated: 1, waiting: 1, unsigned: 0 },
    branches: [{ id: 'b-1', name: 'Main', current: 8, total: 10 }] },
  webFiltering: { ruleSets: 3, published: 2, archived: 1, modes: { block: 2, allow_only: 0 }, domains: 40, pages: 2,
    assignments: { organization: 1, branch: 0, room: 4, group: 0, device: 1 }, roomsWithTimetable: 2, lessons: 12,
    devicesWithRules: 9, devicesWithoutRules: 1, topSets: [{ id: 's-1', name: 'Exams', devices: 6 }],
    blockedLast7Days: 57, blockedLast30Days: 321 },
  history: true,
};

const ALL: DashboardWidgets = {
  widgets: ['devices', 'connections', 'security', 'compliance', 'applications', 'web_filtering', 'organization', 'history'],
  available: ['devices', 'connections', 'security', 'compliance', 'applications', 'web_filtering', 'organization', 'history'],
  chosen: false,
  revision: 0,
};

const HISTORY = {
  status: 200,
  body: { days: 30, items: [
    { day: '2026-12-23', devices: 11, active: 9, online: 6, seenLastDay: 9, openCritical: 1, openWarning: 2, devicesUnwanted: 3, rulesCurrent: 7, rulesTotal: 10 },
    { day: '2026-12-24', devices: 12, active: 9, online: 7, seenLastDay: 9, openCritical: 2, openWarning: 4, devicesUnwanted: 3, rulesCurrent: 8, rulesTotal: 10 },
  ] },
};

function serve(dashboard: Dashboard = FULL, widgets: DashboardWidgets = ALL, permissions = IT_ADMIN) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(permissions) },
    'GET /api/v1/dashboard': { status: 200, body: dashboard },
    'GET /api/v1/me/dashboard-widgets': { status: 200, body: widgets },
    'GET /api/v1/dashboard/history': HISTORY,
  });
}

describe('dashboard', () => {
  it('narrows to a branch or room and links numbers to the lists they count (map 20.2)', async () => {
    const server = serve();
    server.set('GET /api/v1/branches', { status: 200, body: { items: [
      { id: '11111111-1111-4111-8111-111111111111', name: 'North', revision: 1, rooms: [
        { id: '22222222-2222-4222-8222-222222222222', branchId: '11111111-1111-4111-8111-111111111111', name: 'N1', revision: 1 }] },
      { id: '33333333-3333-4333-8333-333333333333', name: 'South', revision: 1, rooms: [] },
    ] } });
    renderAt('/');
    const devices = await screen.findByTestId('widget-devices');
    expect(within(devices).getByRole('link', { name: 'Active: 9' })).toHaveAttribute('href', '/devices?state=active');
    expect(within(screen.getByTestId('widget-connections')).getByRole('link', { name: 'Offline: 3' }))
      .toHaveAttribute('href', '/devices?connection=offline');
    expect(within(devices).getByRole('link', { name: 'Windows' })).toHaveAttribute('href', '/devices?os=windows');
    expect(within(screen.getByTestId('widget-compliance')).getByRole('link', { name: 'Main' }))
      .toHaveAttribute('href', '/site-rule-compliance?branchId=b-1');

    const place = await screen.findByTestId('dashboard-place');
    await userEvent.selectOptions(within(place).getByLabelText('Branch'), 'North');
    await waitFor(() => expect(server.callsTo('GET /api/v1/dashboard').at(-1)?.query.get('branchId'))
      .toBe('11111111-1111-4111-8111-111111111111'));
    expect(within(await screen.findByTestId('widget-devices')).getByRole('link', { name: 'Active: 9' }))
      .toHaveAttribute('href', '/devices?branchId=11111111-1111-4111-8111-111111111111&state=active');
    await userEvent.selectOptions(within(place).getByLabelText('Room'), 'N1');
    await waitFor(() => expect(server.callsTo('GET /api/v1/dashboard').at(-1)?.query.get('roomId'))
      .toBe('22222222-2222-4222-8222-222222222222'));
    expect(server.callsTo('GET /api/v1/dashboard').at(-1)?.query.get('branchId')).toBeNull();
    expect(place).toHaveTextContent('the history are those of the whole organization');
  });

  it('opens at the root and shows every widget with its numbers as plain text', async () => {
    serve();
    renderAt('/');
    expect(await screen.findByRole('heading', { name: 'Dashboard', level: 1 })).toBeInTheDocument();
    const devices = await screen.findByTestId('widget-devices');
    expect(devices).toHaveTextContent('12Computers');
    expect(within(devices).getByText('Windows')).toBeInTheDocument();
    expect(screen.getByTestId('widget-connections')).toHaveTextContent('7Online');
    expect(screen.getByTestId('widget-security')).toHaveTextContent('System disk almost full');
    expect(screen.getByTestId('widget-compliance')).toHaveTextContent('80%Apply current rules');
    expect(screen.getByTestId('widget-compliance')).toHaveTextContent('8 of 10');
    expect(within(screen.getByTestId('widget-applications')).getByText('<b>Chrome</b>')).toBeInTheDocument();
    expect(screen.getByTestId('widget-web_filtering')).toHaveTextContent('visited sites are not collected');
    expect(screen.getByTestId('widget-web_filtering')).toHaveTextContent('321Blocked in 30 days');
    expect(screen.getByTestId('widget-organization')).toHaveTextContent('5Rooms');
    expect(await screen.findByRole('img', { name: 'Apply current rules' })).toBeInTheDocument();
  });

  it('hides widgets the user may not see and follows the saved order', async () => {
    serve({ ...FULL, compliance: null, webFiltering: null },
      { ...ALL, widgets: ['security', 'devices', 'compliance'], chosen: true, revision: 2 });
    renderAt('/dashboard');
    await screen.findByTestId('widget-security');
    const ids = screen.getAllByTestId(/^widget-/).map((w) => w.dataset.testid);
    expect(ids).toEqual(['widget-security', 'widget-devices']);
  });

  it('saves the chosen widgets with the revision', async () => {
    const server = serve();
    server.set('PUT /api/v1/me/dashboard-widgets', (call) => ({ status: 200, body: { ...ALL, widgets: (call.body as { widgets: string[] }).widgets, chosen: true, revision: 1 } }));
    renderAt('/dashboard');
    await userEvent.click(await screen.findByRole('button', { name: /Customize/ }));
    const editor = screen.getByRole('region', { name: 'Customize the dashboard' });
    await userEvent.click(within(editor).getByLabelText('History'));
    await userEvent.click(within(editor).getByRole('button', { name: 'Move Online and offline up' }));
    await userEvent.click(within(editor).getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(server.callsTo('PUT /api/v1/me/dashboard-widgets')).toHaveLength(1));
    expect(server.callsTo('PUT /api/v1/me/dashboard-widgets').at(0)?.body).toEqual({
      widgets: ['connections', 'devices', 'security', 'compliance', 'applications', 'web_filtering', 'organization'],
      revision: 0,
    });
  });

  it('downloads a widget as CSV and prints for PDF', async () => {
    const server = serve();
    server.set('GET /api/v1/dashboard/export', { status: 200, body: 'Measure,Devices' });
    const print = vi.spyOn(window, 'print').mockImplementation(() => {});
    URL.createObjectURL = vi.fn(() => 'blob:x');
    URL.revokeObjectURL = vi.fn();
    renderAt('/dashboard');
    await userEvent.click(await screen.findByRole('button', { name: 'Download Online and offline as CSV' }));
    await waitFor(() => expect(server.callsTo('GET /api/v1/dashboard/export').at(0)?.query.get('report')).toBe('connections'));
    await userEvent.click(screen.getByRole('button', { name: /Print or save as PDF/ }));
    expect(print).toHaveBeenCalled();
  });

  it('switches the history period, and the CSV export uses the same period (D-211, D-212)', async () => {
    const server = serve();
    server.set('GET /api/v1/dashboard/export', { status: 200, body: 'Day,Devices' });
    URL.createObjectURL = vi.fn(() => 'blob:x');
    URL.revokeObjectURL = vi.fn();
    renderAt('/dashboard');
    const history = await screen.findByTestId('widget-history');
    await userEvent.click(within(history).getByRole('button', { name: '90 days' }));
    await waitFor(() => expect(server.callsTo('GET /api/v1/dashboard/history').at(-1)?.query.get('days')).toBe('90'));
    await userEvent.click(screen.getByRole('button', { name: 'Download History as CSV' }));
    await waitFor(() => expect(server.callsTo('GET /api/v1/dashboard/export').at(0)?.query.get('days')).toBe('90'));
  });

  it('charts active, online and computers with unwanted software in the history (D-211)', async () => {
    serve();
    renderAt('/dashboard');
    const history = await screen.findByTestId('widget-history');
    expect(await within(history).findByRole('figure', { name: 'Active and online' })).toBeInTheDocument();
    expect(within(history).getByRole('figure', { name: 'Computers with unwanted software' })).toBeInTheDocument();
  });

  it('shows an error state', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
      'GET /api/v1/dashboard': error(503, 'unavailable'),
      'GET /api/v1/me/dashboard-widgets': { status: 200, body: ALL },
    });
    renderAt('/dashboard');
    expect(await screen.findByRole('alert')).toHaveTextContent('Could not load');
  });
});
