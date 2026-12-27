import { screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import type { BackupState } from '../api/backup';
import { renderAt } from '../test/render';
import { fakeServer, IT_ADMIN, me, page } from '../test/server';

const OPERATOR = { ...me(['org.manage', 'service.view', 'release.manage'], 'platform_operator'), organization: null };

function step(at: string, ok = true, extra: Record<string, unknown> = {}) {
  return { at, ok, message: null, name: null, bytes: null, seconds: null, ...extra };
}

function healthy(overrides: Partial<BackupState> = {}): BackupState {
  return {
    configured: true, updatedAt: '2026-12-26T11:59:40Z', repository: '/mnt/backup/classguard', retentionDays: 30,
    baseCount: 31, oldestPoint: '2026-11-25T02:00:00Z',
    lastBase: step('2026-12-26T02:00:00Z', true, { bytes: 734003200, seconds: 95, name: '20261226T020000Z' }),
    baseRun: step('2026-12-26T02:00:00Z', true, { bytes: 734003200, seconds: 95 }),
    wal: step('2026-12-26T11:59:30Z', true, { name: '00000001000000000000004A' }), walError: null,
    verify: step('2026-12-26T02:10:00Z'), config: step('2026-12-26T02:05:00Z', true, { bytes: 20480 }),
    restoreTest: step('2026-12-01T09:00:00Z', true, { message: 'restored to …: structure version 44' }),
    freeBytes: 400 * 1024 ** 3, totalBytes: 1024 ** 4, warnings: [], ...overrides,
  };
}

function serve(state: BackupState) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: OPERATOR },
    'GET /api/v1/platform/backup': { status: 200, body: state },
  });
}

describe('backup page', () => {
  it('shows a healthy backup with the window, steps and free space, in the Platform menu', async () => {
    serve(healthy());
    renderAt('/backup');
    expect(await screen.findByTestId('backup-healthy')).toBeInTheDocument();
    expect(screen.getByText(/31 base backups · kept 30 days/)).toBeInTheDocument();
    expect(screen.getByText('400.0 GB')).toBeInTheDocument();
    const steps = screen.getByTestId('backup-steps');
    expect(within(steps).getByText('Log stream').closest('tr')).toHaveTextContent('segment 00000001000000000000004A');
    expect(within(steps).getByText('Base backup (daily)').closest('tr')).toHaveTextContent('700.0 MB');
    expect(within(steps).getAllByText('OK')).toHaveLength(5);
    const nav = screen.getByRole('navigation', { name: 'Main' });
    expect(within(nav).getByRole('link', { name: /Backup/ })).toHaveAttribute('href', '/backup');
    expect(within(nav).getByRole('link', { name: /Organizations/ })).toHaveAttribute('href', '/organizations');
  });

  it('lists the warnings, the failed steps and never-run steps', async () => {
    serve(healthy({
      wal: step('2026-12-26T11:40:00Z'), walError: step('2026-12-26T11:45:00Z', false, { message: 'log stream stopped: connection refused' }),
      verify: step('2026-12-26T02:10:00Z', false, { message: 'segment 7 of timeline 1 is missing' }), restoreTest: null,
      warnings: ['wal_stale', 'wal_error', 'verify_failed', 'restore_test_missing'],
    }));
    renderAt('/backup');
    const warnings = await screen.findByTestId('backup-warnings');
    expect(warnings).toHaveTextContent('more than 5 minutes');
    expect(warnings).toHaveTextContent('A restore would be refused');
    expect(warnings).toHaveTextContent('No restore test has passed in the last 35 days');
    const steps = screen.getByTestId('backup-steps');
    expect(within(steps).getByText('Log stream').closest('tr')).toHaveTextContent('connection refused');
    expect(within(steps).getByText('Verification (daily)').closest('tr')).toHaveTextContent('Failed');
    expect(within(steps).getByText('Restore test').closest('tr')).toHaveTextContent('Never');
  });

  it('explains a server without a configured backup', async () => {
    serve({ configured: false, warnings: ['not_configured'] });
    renderAt('/backup');
    expect(await screen.findByText(/classguard.backup.state-file is not set/)).toBeInTheDocument();
    expect(screen.queryByTestId('backup-steps')).not.toBeInTheDocument();
  });

  it('is not shown to an organization administrator', async () => {
    fakeServer({ 'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) }, 'GET /api/v1/organizations': page([]) });
    renderAt('/backup');
    expect(await screen.findByText('Platform Operator page')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Backup/ })).not.toBeInTheDocument();
  });
});
