import { request } from './client';

/** Map section 18: operations view, jobs, maintenance mode and features (FR-ADM-004, D-222 to D-224). */

export type Feature = 'room_live' | 'unwanted_software' | 'reports' | 'remote_actions' | 'email_alerts';
export type JobState = 'ok' | 'running' | 'late' | 'failed' | 'paused';

export interface Maintenance {
  message: string;
  since: string;
}

export interface OperationsJob {
  name: string;
  state: JobState;
  nextStartAt: string | null;
  lastStartedAt: string | null;
  lastFinishedAt: string | null;
  lastResult: 'success' | 'failed' | null;
  pausedAt: string | null;
  pausedByName: string | null;
}

/** Map 18.7 (D-233): a request limit and the requests it refused, counted in memory since the server started. */
export interface RequestLimitStatus {
  name: 'console' | 'agent' | 'enrollment' | 'inquiry';
  max: number;
  windowSeconds: number;
  per: 'user' | 'device' | 'network';
  refusedThisHour: number;
  refusedLastDay: number;
}

export interface OperationsView {
  serverTime: string;
  service: 'ok';
  database: 'ok' | 'failed';
  structureVersion: number;
  jobs: OperationsJob[];
  backup: { configured?: boolean; warnings?: string[] } & Record<string, unknown>;
  logArchive: 'ok' | 'behind' | 'failed' | 'off';
  maintenance: Maintenance | null;
  organizations: { id: string; name: string; state: string; devices: number; users: number }[];
  organizationsComplete: boolean;
  warnings: string[];
  requestLimits: RequestLimitStatus[];
}

export interface ServiceStateAnswer {
  maintenance: Maintenance | null;
  disabledFeatures: Feature[];
}

export const FEATURES: { value: Feature; label: string; hint: string }[] = [
  { value: 'room_live', label: 'Classroom live view', hint: 'Who is signed in on each computer of a room, live' },
  { value: 'unwanted_software', label: 'Unwanted software', hint: 'Lists of program names and the computers that have them' },
  { value: 'reports', label: 'Reports', hint: 'Report pages, exports and scheduled reports' },
  { value: 'remote_actions', label: 'Remote actions', hint: 'Lock, restart, shut down and other tasks for computers' },
  { value: 'email_alerts', label: 'E-mail alerts', hint: 'Alert e-mails and their settings' },
];

export const operationsApi = {
  view: (signal?: AbortSignal) => request<OperationsView>('/api/v1/operations', { signal }),
  job: (name: string, action: 'run' | 'pause' | 'resume') =>
    request<void>(`/api/v1/operations/jobs/${encodeURIComponent(name)}/${action}`, { method: 'POST' }),
  maintenance: (active: boolean, message: string | null) =>
    request<void>('/api/v1/operations/maintenance', { method: 'PUT', body: { active, message } }),
  features: (organization: string, signal?: AbortSignal) =>
    request<{ features: { feature: Feature; enabled: boolean }[] }>(
      `/api/v1/organizations/${encodeURIComponent(organization)}/features`, { signal }),
  setFeature: (organization: string, feature: Feature, enabled: boolean) =>
    request<void>(`/api/v1/organizations/${encodeURIComponent(organization)}/features/${feature}`, {
      method: 'PUT',
      body: { enabled },
    }),
  serviceState: (signal?: AbortSignal) => request<ServiceStateAnswer>('/api/v1/service-state', { signal }),
};
