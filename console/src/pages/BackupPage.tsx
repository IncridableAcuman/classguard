import { backupApi, type BackupState, type BackupStep, type BackupWarning } from '../api/backup';
import { describeError } from '../api/client';
import { useLoad } from '../components/useLoad';
import { ErrorState, Loading } from '../components/States';
import { dateTime } from '../format';
import { Alert } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card, CardHeader } from '../components/ui/card';
import { PageActions, PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

const WARNINGS: Record<BackupWarning, { text: string; severe: boolean }> = {
  not_configured: { text: 'The backup is not configured on this server (classguard.backup.state-file is not set). Allowed only on a developer computer.', severe: true },
  state_missing: { text: 'The state file of the backup program cannot be read. Check that classguard-backup is installed and has run.', severe: true },
  base_missing: { text: 'No successful base backup in the last 26 hours.', severe: true },
  base_failed: { text: 'The last base backup failed.', severe: true },
  wal_stale: { text: 'The database log has not been written to the backup folder for more than 5 minutes. A failure now could lose more than 5 minutes of data.', severe: true },
  wal_error: { text: 'The log stream reports an error.', severe: true },
  verify_failed: { text: 'The daily verification found a missing or damaged file. A restore would be refused until this is fixed.', severe: true },
  verify_missing: { text: 'The daily verification has not run in the last 26 hours.', severe: false },
  config_missing: { text: 'No successful configuration backup in the last 26 hours.', severe: false },
  restore_test_failed: { text: 'The last restore test failed.', severe: true },
  restore_test_missing: { text: 'No restore test has passed in the last 35 days. Run one with the offline key.', severe: false },
  space_low: { text: 'Less than 10 % of the backup folder is free.', severe: false },
};

function size(bytes: number | null | undefined): string {
  if (bytes == null) return '—';
  const units = ['B', 'KB', 'MB', 'GB', 'TB'];
  let value = bytes;
  let unit = 0;
  while (value >= 1024 && unit < units.length - 1) {
    value /= 1024;
    unit++;
  }
  return `${value.toFixed(unit === 0 ? 0 : 1)} ${units[unit]}`;
}

function Result({ step, missing = 'Never' }: { step: BackupStep | null | undefined; missing?: string }) {
  if (!step) return <Badge variant="neutral">{missing}</Badge>;
  return step.ok ? <Badge variant="success">OK</Badge> : <Badge variant="danger">Failed</Badge>;
}

/**
 * The state of the database and configuration backup for the Platform Operator (map section 16, D-213 to D-217):
 * the restorable window, the last base backup, the log stream, verification, configuration backup and restore test,
 * with warnings. Read from the state file of classguard-backup; nothing here can start a backup or a restore, which
 * are done on the server with the runbook (docs/operations/BACKUP_AND_RESTORE.md).
 */
export function BackupPage() {
  const load = useLoad((signal) => backupApi.state(signal), []);
  const s = load.data;
  return (
    <section aria-labelledby="backup-title">
      <PageHeader>
        <div>
          <h1 id="backup-title">Backup</h1>
          <p className="text-muted-foreground">
            Encrypted backup of the database and configuration to a folder outside the server. Any point of the last
            30 days can be restored; the private key stays offline.
          </p>
        </div>
        <PageActions>
          <Button variant="outline" onClick={load.reload} disabled={load.loading}>Refresh</Button>
        </PageActions>
      </PageHeader>
      {load.loading && !s ? (
        <Loading label="Loading the backup state" />
      ) : load.error ? (
        <ErrorState message={describeError(load.error)} onRetry={load.reload} />
      ) : s ? (
        <BackupDetails state={s} />
      ) : null}
    </section>
  );
}

function BackupDetails({ state: s }: { state: BackupState }) {
  const warnings = s.warnings;
  return (
    <>
      {warnings.length === 0 ? (
        <Alert variant="info" data-testid="backup-healthy">The backup is working: every check passed.</Alert>
      ) : (
        <div className="flex flex-col gap-2" data-testid="backup-warnings">
          {warnings.map((w) => (
            <Alert key={w} variant={WARNINGS[w]?.severe ? 'destructive' : 'warning'}>{WARNINGS[w]?.text ?? w}</Alert>
          ))}
        </div>
      )}
      {s.configured && s.updatedAt !== undefined && (
        <>
          <div className="mt-5 grid gap-4 sm:grid-cols-3">
            <Card>
              <p className="text-muted-foreground text-sm">Restorable from</p>
              <p className="text-lg font-semibold" data-testid="backup-window">
                {s.oldestPoint ? dateTime(s.oldestPoint) : '—'}
              </p>
              <p className="text-muted-foreground text-xs">
                {s.baseCount ?? 0} base backups · kept {s.retentionDays ?? 30} days
              </p>
            </Card>
            <Card>
              <p className="text-muted-foreground text-sm">Log written to the folder</p>
              <p className="text-lg font-semibold" data-testid="backup-wal">{s.wal?.at ? dateTime(s.wal.at) : 'Never'}</p>
              <p className="text-muted-foreground text-xs">at most 5 minutes of data may be lost</p>
            </Card>
            <Card>
              <p className="text-muted-foreground text-sm">Free in the backup folder</p>
              <p className="text-lg font-semibold">{size(s.freeBytes)}</p>
              <p className="text-muted-foreground text-xs">of {size(s.totalBytes)} · {s.repository ?? '—'}</p>
            </Card>
          </div>
          <Card as="section" className="mt-5" aria-labelledby="backup-steps-title">
            <CardHeader>
              <h2 id="backup-steps-title">Steps</h2>
              <span className="text-muted-foreground text-xs">State written {dateTime(s.updatedAt)}</span>
            </CardHeader>
            <Table data-testid="backup-steps">
              <TableHeader>
                <TableRow>
                  <TableHead>Step</TableHead>
                  <TableHead>Result</TableHead>
                  <TableHead>When</TableHead>
                  <TableHead>Details</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                <StepRow label="Base backup (daily)" step={s.baseRun}
                  details={s.lastBase ? `last good ${dateTime(s.lastBase.at)}, ${size(s.lastBase.bytes)}, ${s.lastBase.seconds ?? 0} s` : null} />
                <StepRow label="Log stream" step={s.walError ?? s.wal}
                  details={s.walError?.message ?? (s.wal?.name ? `segment ${s.wal.name}` : null)} />
                <StepRow label="Verification (daily)" step={s.verify} />
                <StepRow label="Configuration backup" step={s.config}
                  details={s.config ? [size(s.config.bytes), s.config.message].filter(Boolean).join(' · ') : null} />
                <StepRow label="Restore test" step={s.restoreTest} />
              </TableBody>
            </Table>
          </Card>
          <p className="text-muted-foreground mt-4 text-sm">
            A restore and a restore test need the offline private key and are run on the server with
            <code className="mx-1">classguard-backup</code>(runbook: docs/operations/BACKUP_AND_RESTORE.md).
          </p>
        </>
      )}
    </>
  );
}

function StepRow({ label, step, details }: { label: string; step: BackupStep | null | undefined; details?: string | null }) {
  return (
    <TableRow>
      <TableCell className="font-medium">{label}</TableCell>
      <TableCell><Result step={step} /></TableCell>
      <TableCell>{step?.at ? dateTime(step.at) : '—'}</TableCell>
      {/* Text from the backup program: plain text only. */}
      <TableCell className="max-w-md text-sm break-words">{details ?? step?.message ?? '—'}</TableCell>
    </TableRow>
  );
}
