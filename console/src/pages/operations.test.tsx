import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { OperationsView } from '../api/operations';
import { renderAt } from '../test/render';
import { error, fakeServer, IT_ADMIN, me, page } from '../test/server';

const OPERATOR = { ...me(['org.manage', 'service.view', 'release.manage'], 'platform_operator'), organization: null };
const ORG_ID = '44444444-4444-4444-8444-444444444444';

function view(overrides: Partial<OperationsView> = {}): OperationsView {
  return {
    serverTime: '2026-12-26T10:00:00Z', service: 'ok', database: 'ok', structureVersion: 50,
    jobs: [
      { name: 'alert_check', state: 'ok', nextStartAt: '2026-12-26T10:01:00Z', lastStartedAt: '2026-12-26T10:00:00Z',
        lastFinishedAt: '2026-12-26T10:00:01Z', lastResult: 'success', pausedAt: null, pausedByName: null },
      { name: 'report_schedule', state: 'failed', nextStartAt: '2026-12-26T10:15:00Z',
        lastStartedAt: '2026-12-26T10:00:00Z', lastFinishedAt: '2026-12-26T10:00:02Z', lastResult: 'failed',
        pausedAt: null, pausedByName: null },
      { name: 'audit_anchor', state: 'paused', nextStartAt: null, lastStartedAt: null, lastFinishedAt: null,
        lastResult: null, pausedAt: '2026-12-26T09:00:00Z', pausedByName: 'Olim' },
    ],
    backup: { configured: true, warnings: [] }, logArchive: 'behind', maintenance: null,
    organizations: [{ id: ORG_ID, name: 'School 7', state: 'active', devices: 31, users: 4 }],
    organizationsComplete: true,
    warnings: ['job_failed:report_schedule', 'job_paused:audit_anchor', 'log_archive_behind'],
    requestLimits: [
      { name: 'console', max: 300, windowSeconds: 60, per: 'user', refusedThisHour: 0, refusedLastDay: 2 },
      { name: 'agent', max: 100, windowSeconds: 600, per: 'device', refusedThisHour: 7, refusedLastDay: 9 },
      { name: 'enrollment', max: 10, windowSeconds: 900, per: 'network', refusedThisHour: 0, refusedLastDay: 0 },
      { name: 'inquiry', max: 5, windowSeconds: 3600, per: 'network', refusedThisHour: 0, refusedLastDay: 0 },
    ],
    ...overrides,
  };
}

describe('operations view (FR-ADM-004, map 18.3 to 18.6)', () => {
  it('shows the parts, jobs with their state, warnings and totals per organization', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/operations': { status: 200, body: view() },
    });
    renderAt('/operations');
    const warnings = await screen.findByTestId('operations-warnings');
    expect(warnings).toHaveTextContent('job report_schedule failed');
    expect(warnings).toHaveTextContent('the log archive is more than 5 minutes behind');
    const parts = screen.getByTestId('operations-parts');
    expect(within(parts).getByLabelText('Database: OK, structure version 50')).toBeInTheDocument();
    expect(within(parts).getByLabelText('Log archive: More than 5 minutes behind')).toBeInTheDocument();
    const jobs = screen.getByTestId('jobs');
    expect(within(jobs).getByText('Last run failed')).toBeInTheDocument();
    expect(within(jobs).getByText(/by Olim/)).toBeInTheDocument();
    const totals = screen.getByTestId('organization-totals');
    expect(within(totals).getByText('31')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Operations' })).toBeInTheDocument();
  });

  it('shows a key change of the rules signing key and whether every computer trusts the next key (map 7.17)', async () => {
    const status = { signing: true, keyId: '0123456789abcdef', nextKeyId: 'fedcba9876543210', computers: 12,
      trustCurrent: 12, trustNext: 9, notReporting: 1 };
    fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/operations': { status: 200, body: view() },
      'GET /api/v1/platform/rules-key': { status: 200, body: status },
    });
    renderAt('/operations');
    const card = (await screen.findByRole('heading', { name: 'Rules signing key' })).closest('section')!;
    expect(within(card as HTMLElement).getByText('fedcba9876543210')).toBeInTheDocument();
    expect(within(card as HTMLElement).getByTestId('rules-key-trust-next')).toHaveTextContent('9 / 12 not yet');
    expect(card).toHaveTextContent('Wait until every computer trusts the next key.');
  });

  it('runs, pauses and resumes a job', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/operations': { status: 200, body: view() },
      'POST /api/v1/operations/jobs/alert_check/run': { status: 204 },
      'POST /api/v1/operations/jobs/alert_check/pause': { status: 204 },
      'POST /api/v1/operations/jobs/audit_anchor/resume': { status: 204 },
    });
    renderAt('/operations');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Run alert_check now' }));
    expect(await screen.findByText('alert_check starts at its next check.')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Pause alert_check' }));
    await user.click(screen.getByRole('button', { name: 'Resume audit_anchor' }));
    expect(server.callsTo('POST /api/v1/operations/jobs/alert_check/pause')).toHaveLength(1);
    expect(server.callsTo('POST /api/v1/operations/jobs/audit_anchor/resume')).toHaveLength(1);
    expect(screen.queryByRole('button', { name: 'Run audit_anchor now' })).not.toBeInTheDocument();
  });

  it('turns maintenance mode on with a message and off again', async () => {
    let maintenance: OperationsView['maintenance'] = null;
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/operations': () => ({ status: 200, body: view({ maintenance }) }),
      'PUT /api/v1/operations/maintenance': (call) => {
        const body = call.body as { active: boolean; message: string | null };
        maintenance = body.active ? { message: body.message!, since: '2026-12-26T10:00:00Z' } : null;
        return { status: 204 };
      },
    });
    renderAt('/operations');
    const user = userEvent.setup();
    const form = await screen.findByRole('form', { name: 'Maintenance mode' });
    await user.click(within(form).getByRole('button', { name: 'Turn on' }));
    expect(await within(form).findByRole('alert')).toHaveTextContent('Write the message');
    await user.type(within(form).getByLabelText('Message for organization users'), 'Update until 14:00.');
    await user.click(within(form).getByRole('button', { name: 'Turn on' }));
    expect(await screen.findByText(/On since .*: Update until 14:00\./)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Turn off' }));
    await screen.findByRole('button', { name: 'Turn on' });
    expect(server.callsTo('PUT /api/v1/operations/maintenance').map((c) => c.body)).toEqual([
      { active: true, message: 'Update until 14:00.' }, { active: false, message: null },
    ]);
  });

  it('shows every request limit with what it allows and its refusals (map 18.7)', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/operations': { status: 200, body: view() },
    });
    renderAt('/operations');
    const limits = await screen.findByTestId('request-limits');
    const agent = within(limits).getByText('Requests of the agent on each computer').closest('tr')!;
    expect(agent).toHaveTextContent('100 per device per 10 minutes');
    expect(agent).toHaveTextContent('7');
    expect(agent).toHaveTextContent('9');
    expect(within(limits).getByText('300 per user per minute')).toBeInTheDocument();
    expect(within(limits).getByText('5 per network per hour')).toBeInTheDocument();
    expect(within(limits).getByText('10 per network per 15 minutes')).toBeInTheDocument();
  });

  it('shows the TLS certificates, a near end and a refused change (map 13.14, D-255)', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/operations': {
        status: 200,
        body: view({
          serverTime: '2027-01-10T10:00:00Z',
          tlsCertificates: [
            { name: 'console', validUntil: '2027-06-01T00:00:00Z', loadedAt: '2027-01-10T09:00:00Z', refused: null, refusedAt: null },
            { name: 'agent', validUntil: '2027-01-15T00:00:00Z', loadedAt: '2027-01-01T09:00:00Z', refused: 'key_mismatch', refusedAt: '2027-01-10T09:30:00Z' },
          ],
        }),
      },
    });
    renderAt('/operations');
    const card = await screen.findByTestId('tls-certificates');
    expect(within(within(card).getByTestId('tls-console')).getByText('In use')).toBeInTheDocument();
    const agent = within(card).getByTestId('tls-agent');
    expect(within(agent).getByText('4 days left')).toBeInTheDocument();
    expect(within(agent).getByText('Refused: the key does not belong to the certificate')).toBeInTheDocument();
  });

  it('has no TLS card when the server reports no certificates', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/operations': { status: 200, body: view() },
    });
    renderAt('/operations');
    await screen.findByTestId('monitoring');
    expect(screen.queryByTestId('tls-certificates')).toBeNull();
  });

  it('says whether the Prometheus metrics are set up (map 19.8)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/operations': { status: 200, body: view() },
    });
    const first = renderAt('/operations');
    let card = await screen.findByTestId('monitoring');
    expect(within(card).getByText('Off')).toBeInTheDocument();
    expect(card).toHaveTextContent('classguard.monitoring.token-file');
    first.unmount();
    s.set('GET /api/v1/operations', { status: 200, body: view({ monitoring: { prometheus: true } }) });
    renderAt('/operations');
    card = await screen.findByTestId('monitoring');
    expect(within(card).getByText('On')).toBeInTheDocument();
    expect(card).toHaveTextContent('GET /metrics');
  });

  it('shows a failed database as failed', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/operations': { status: 200, body: view({ database: 'failed', warnings: ['database_failed'] }) },
    });
    renderAt('/operations');
    expect(await screen.findByLabelText('Database: Failed')).toBeInTheDocument();
  });
});

describe('features per organization (map 18.11)', () => {
  it('lets the operator turn a feature of an organization off', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/organizations': page([{ id: ORG_ID, name: 'School 7', signInName: 'school-7', state: 'active',
        deviceCount: 31 }]),
      'GET /api/v1/platform/audit-check': { status: 200, body: { checkedAt: null, result: null, details: {},
        lastOutsideSaveAt: null, lastOutsideSaveResult: null, warnings: [] } },
      [`GET /api/v1/organizations/${ORG_ID}/features`]: { status: 200, body: { features: [
        { feature: 'room_live', enabled: true }, { feature: 'unwanted_software', enabled: true },
        { feature: 'reports', enabled: true }, { feature: 'remote_actions', enabled: true },
        { feature: 'email_alerts', enabled: true }] } },
      [`PUT /api/v1/organizations/${ORG_ID}/features/reports`]: { status: 204 },
    });
    renderAt('/organizations');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Features of School 7' }));
    await user.click(await screen.findByRole('checkbox', { name: /Reports/ }));
    expect(await screen.findByText('Reports: off for School 7.')).toBeInTheDocument();
    expect(server.callsTo(`PUT /api/v1/organizations/${ORG_ID}/features/reports`)[0]!.body).toEqual({ enabled: false });
  });

  it('hides turned-off areas from organization users and shows maintenance', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me([...IT_ADMIN, 'data.export']) },
      'GET /api/v1/service-state': { status: 200, body: {
        maintenance: { message: 'Update until 14:00.', since: '2026-12-26T09:00:00Z' },
        disabledFeatures: ['unwanted_software', 'reports'] } },
      'GET /api/v1/profile': { status: 200, body: {} },
    });
    renderAt('/profile');
    expect(await screen.findByText(/Update until 14:00\./)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Devices' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Unwanted software' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Reports' })).not.toBeInTheDocument();
  });

  it('explains a refusal of maintenance and of a turned-off feature', async () => {
    const { describeError, ApiError } = await import('../api/client');
    expect(describeError(new ApiError(503, error(503, 'maintenance').body as never))).toMatch(/in maintenance/);
    expect(describeError(new ApiError(403, error(403, 'feature_disabled').body as never))).toMatch(/turned off/);
  });
});
