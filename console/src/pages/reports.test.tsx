import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { renderAt } from '../test/render';
import { fakeServer, IT_ADMIN, me, READ_ONLY } from '../test/server';

const OWNER = [...IT_ADMIN, 'data.export', 'user.manage'];

const DEVICES = { id: 'devices', title: 'Devices', description: 'Every computer.', permission: 'device.read', periodic: false };
const SECURITY = { id: 'security', title: 'Security', description: 'Failed sign-ins.', permission: 'audit.read', periodic: true };

function serve(permissions: string[], catalog: object, extra: Parameters<typeof fakeServer>[0] = {}) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(permissions) },
    'GET /api/v1/alerts': { status: 200, body: { items: [], fresh: 0 } },
    'GET /api/v1/reports': { status: 200, body: catalog },
    'GET /api/v1/reports/devices': { status: 200, body: { ...DEVICES, from: null, to: null,
      generatedAt: '2026-12-26T10:00:00Z',
      sections: [{ title: 'Devices', columns: ['Name', 'Connection'], rows: [['Lab-PC-01', 'online'], ['Lab-PC-02', null]] }] } },
    'GET /api/v1/reports/security': (call) => ({ status: 200, body: { ...SECURITY, from: call.query.get('from'),
      to: call.query.get('to'), generatedAt: '2026-12-26T10:00:00Z',
      sections: [{ title: 'Summary', columns: ['Event', 'Records'], rows: [['signin.failed', '3']] }] } }),
    ...extra,
  });
}

describe('reports', () => {
  it('shows the reports of the role as tables, without export or schedules for a read-only user', async () => {
    serve(READ_ONLY, { items: [DEVICES], canExport: false, canSchedule: false });
    renderAt('/reports');
    const table = await screen.findByRole('table', { name: 'Devices' });
    expect(within(table).getByRole('cell', { name: 'Lab-PC-01' })).toBeInTheDocument();
    expect(within(table).getByRole('cell', { name: '—' })).toBeInTheDocument();
    expect(screen.getByText(/State now/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Export CSV' })).not.toBeInTheDocument();
    expect(screen.queryByRole('region', { name: 'Scheduled reports' })).not.toBeInTheDocument();
  });

  it('asks a periodic report for the chosen days and manages schedules', async () => {
    const server = serve(IT_ADMIN, { items: [DEVICES, SECURITY], canExport: true, canSchedule: true }, {
      'GET /api/v1/report-schedules': { status: 200, body: { items: [{ id: 's-1', reportId: 'security',
        frequency: 'weekly', periodDays: 7, nextRunAt: '2026-12-27T10:00:00Z', createdAt: '2026-12-20T10:00:00Z',
        createdByName: 'Aziza Admin' }] } },
      'GET /api/v1/report-runs': { status: 200, body: { items: [{ id: 'r-1', scheduleId: 's-1', reportId: 'security',
        title: 'Security', from: '2026-12-19T10:00:00Z', to: '2026-12-26T10:00:00Z', generatedAt: '2026-12-26T10:00:00Z',
        rows: 4 }] } },
      'POST /api/v1/report-schedules': { status: 201, body: { id: 's-2', reportId: 'devices', frequency: 'daily',
        periodDays: 1, nextRunAt: '2026-12-26T10:00:00Z', createdAt: '2026-12-26T10:00:00Z', createdByName: 'Me' } },
      'DELETE /api/v1/report-schedules/s-1': { status: 204 },
      'GET /api/v1/report-recipients': { status: 200, body: { emailAvailable: false, users: [] } },
    });
    renderAt('/reports');
    const user = userEvent.setup();
    expect(await screen.findByRole('button', { name: 'Export CSV' })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Security' }));
    const form = await screen.findByRole('form', { name: 'Period' });
    await user.clear(within(form).getByLabelText('From'));
    await user.type(within(form).getByLabelText('From'), '2026-12-01');
    await user.clear(within(form).getByLabelText('To'));
    await user.type(within(form).getByLabelText('To'), '2026-12-10');
    await user.click(within(form).getByRole('button', { name: 'Show' }));
    expect(await screen.findByRole('cell', { name: 'signin.failed' })).toBeInTheDocument();
    const last = server.callsTo('GET /api/v1/reports/security').at(-1)!;
    expect(last.query.get('from')).toBe('2026-12-01T00:00:00Z');
    expect(last.query.get('to')).toBe('2026-12-11T00:00:00Z');

    const schedules = screen.getByRole('region', { name: 'Scheduled reports' });
    expect(within(schedules).getByRole('cell', { name: 'Aziza Admin' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Download Security of/ })).toBeInTheDocument();
    await user.selectOptions(within(schedules).getByLabelText('Report'), 'devices');
    await user.selectOptions(within(schedules).getByLabelText('Every'), 'daily');
    await user.click(within(schedules).getByRole('button', { name: 'Add schedule' }));
    expect(await screen.findByText('Devices will be built every day.')).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/report-schedules')[0]?.body).toEqual({ reportId: 'devices', frequency: 'daily' });
    await user.click(within(schedules).getByRole('button', { name: 'Remove schedule of Security' }));
    expect(await screen.findByText('Schedule of Security removed.')).toBeInTheDocument();
  });

  it('finds rows, asks a quick period and prints the report for PDF', async () => {
    const server = serve(IT_ADMIN, { items: [DEVICES, SECURITY], canExport: false, canSchedule: false });
    const print = vi.spyOn(window, 'print').mockImplementation(() => {});
    renderAt('/reports');
    const user = userEvent.setup();
    const table = await screen.findByRole('table', { name: 'Devices' });
    expect(screen.getByText('2 rows')).toBeInTheDocument();
    await user.type(screen.getByLabelText('Find in this report'), 'pc-02');
    expect(within(table).queryByRole('cell', { name: 'Lab-PC-01' })).not.toBeInTheDocument();
    expect(within(table).getByRole('cell', { name: 'Lab-PC-02' })).toBeInTheDocument();
    expect(screen.getByText('1 of 2 rows')).toBeInTheDocument();
    await user.clear(screen.getByLabelText('Find in this report'));
    await user.type(screen.getByLabelText('Find in this report'), 'nothing-like-this');
    expect(screen.getByText('No row contains “nothing-like-this”.')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Print or save as PDF' }));
    expect(print).toHaveBeenCalledOnce();

    await user.click(screen.getByRole('button', { name: 'Security' }));
    await screen.findByRole('cell', { name: 'signin.failed' });
    const before = server.callsTo('GET /api/v1/reports/security').length;
    await user.click(within(screen.getByRole('group', { name: 'Quick period' })).getByRole('button', { name: '7 days' }));
    await vi.waitFor(() => expect(server.callsTo('GET /api/v1/reports/security').length).toBe(before + 1),
      { timeout: 10_000 });
    const last = server.callsTo('GET /api/v1/reports/security').at(-1)!;
    const days = (Date.parse(last.query.get('to')!) - Date.parse(last.query.get('from')!)) / 86_400_000;
    expect(days).toBe(8);
    print.mockRestore();
  });

  it('e-mails a schedule to chosen users and changes who gets it', async () => {
    const schedule = { id: 's-1', reportId: 'devices', frequency: 'weekly', periodDays: 7,
      nextRunAt: '2026-12-27T10:00:00Z', createdAt: '2026-12-20T10:00:00Z', createdByName: 'Aziza Admin',
      recipients: [{ id: 'u-1', name: 'Bobur Owner', receives: true }, { id: 'u-2', name: 'Dilnoza', receives: false }] };
    const server = serve(OWNER, { items: [DEVICES], canExport: true, canSchedule: true }, {
      'GET /api/v1/report-schedules': { status: 200, body: { items: [schedule] } },
      'GET /api/v1/report-runs': { status: 200, body: { items: [] } },
      'GET /api/v1/report-recipients': { status: 200, body: { emailAvailable: true,
        users: [{ id: 'u-1', name: 'Bobur Owner' }, { id: 'u-3', name: 'Kamola Export' }] } },
      'POST /api/v1/report-schedules': { status: 201, body: { ...schedule, id: 's-2' } },
      'PATCH /api/v1/report-schedules/s-1': { status: 200, body: { ...schedule, recipients: [] } },
    });
    renderAt('/reports');
    const user = userEvent.setup();
    const schedules = await screen.findByRole('region', { name: 'Scheduled reports' });
    const table = await within(schedules).findByRole('table', { name: 'Schedules' });
    expect(within(table).getByText('Bobur Owner')).toBeInTheDocument();
    expect(within(table).getByText(/No longer allowed to get this report/)).toBeInTheDocument();

    const picker = await within(schedules).findByRole('group', { name: 'E-mail each run to' });
    await user.click(within(picker).getByLabelText('Kamola Export'));
    await user.click(within(schedules).getByRole('button', { name: 'Add schedule' }));
    expect(await screen.findByText('Devices will be built every week.')).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/report-schedules')[0]?.body).toEqual({ reportId: 'devices',
      frequency: 'weekly', recipients: ['u-3'] });

    await user.click(within(table).getByRole('button', { name: 'Change who gets Devices by e-mail' }));
    const dialog = await screen.findByRole('dialog', { name: 'Who gets Devices by e-mail' });
    const box = await within(dialog).findByLabelText('Bobur Owner');
    expect(box).toBeChecked();
    await user.click(box);
    await user.click(within(dialog).getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('Devices is no longer e-mailed.')).toBeInTheDocument();
    expect(server.callsTo('PATCH /api/v1/report-schedules/s-1')[0]?.body).toEqual({ recipients: [] });
  });

  it('points to the e-mail settings when the organization has no e-mail', async () => {
    serve(OWNER, { items: [DEVICES], canExport: true, canSchedule: true }, {
      'GET /api/v1/report-schedules': { status: 200, body: { items: [] } },
      'GET /api/v1/report-runs': { status: 200, body: { items: [] } },
      'GET /api/v1/report-recipients': { status: 200, body: { emailAvailable: false, users: [] } },
    });
    renderAt('/reports');
    expect(await screen.findByText("To e-mail reports, set up the organization's e-mail on the Alerts page."))
      .toBeInTheDocument();
  });
});
