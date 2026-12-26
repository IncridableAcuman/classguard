import { request } from './client';

/** The state of the backup for the Platform Operator (map section 16, D-216; GET /api/v1/platform/backup). */

export interface BackupStep {
  at: string | null;
  ok: boolean;
  message: string | null;
  name: string | null;
  bytes: number | null;
  seconds: number | null;
}

export type BackupWarning =
  | 'not_configured' | 'state_missing' | 'base_missing' | 'base_failed' | 'wal_stale' | 'wal_error'
  | 'verify_failed' | 'verify_missing' | 'config_missing' | 'restore_test_failed' | 'restore_test_missing'
  | 'space_low';

export interface BackupState {
  configured: boolean;
  updatedAt?: string | null;
  repository?: string | null;
  retentionDays?: number | null;
  baseCount?: number;
  oldestPoint?: string | null;
  lastBase?: BackupStep | null;
  baseRun?: BackupStep | null;
  wal?: BackupStep | null;
  walError?: BackupStep | null;
  verify?: BackupStep | null;
  config?: BackupStep | null;
  restoreTest?: BackupStep | null;
  freeBytes?: number | null;
  totalBytes?: number | null;
  warnings: BackupWarning[];
}

export const backupApi = {
  state: (signal?: AbortSignal) => request<BackupState>('/api/v1/platform/backup', { signal }),
};
