import { request } from './client';
import { L } from '../i18n';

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
  /** Map 19.8 (D-230): whether GET /metrics is set up. */
  monitoring?: { prometheus: boolean };
  /** Map 13.14 (D-255): the server's TLS certificates, loaded again while running when their files change. */
  tlsCertificates?: TlsCertificateStatus[];
}

export interface TlsCertificateStatus {
  name: 'console' | 'agent';
  validUntil: string | null;
  loadedAt: string | null;
  refused: string | null;
  refusedAt: string | null;
}

/** Map 18.9 (D-266): one line of this server's log, as the host log has it. */
export interface ServerLogLine {
  number: number;
  time: string;
  level: string;
  logger: string;
  message: string | null;
  request: string | null;
  organization: string | null;
  failure: boolean;
  json: string;
}

export interface ServerLogPage {
  lines: ServerLogLine[];
  more: boolean;
  kept: number;
  capacity: number;
  keptSince: string | null;
  startedAt: string | null;
}

export interface ServerLogFilter {
  level?: string;
  text?: string;
  request?: string;
  before?: number;
  limit?: number;
}

/** Map 18.1 (D-268): whom users contact for help; every part may be missing. */
export interface SupportContact {
  name: string | null;
  email: string | null;
  phone: string | null;
  link: string | null;
}

export interface Announcement {
  message: string;
  level: 'info' | 'warning';
  until: string | null;
}

export type Language = 'uz' | 'ru' | 'en';

export interface StartupSetting {
  key: string;
  value: string | null;
  set: boolean;
  secret: boolean;
}

export interface ServiceSettings {
  support: SupportContact;
  announcement: Announcement | null;
  defaultLanguage: Language;
  revision: number;
  changedAt: string | null;
  changedByName: string | null;
  startup: StartupSetting[];
}

export interface ServiceSettingsChange {
  support: SupportContact;
  announcement: { message: string | null; level: string | null; until: string | null } | null;
  defaultLanguage: Language;
  revision: number;
}

export interface PublicSettings {
  support: SupportContact;
  defaultLanguage: Language;
}

export interface ServiceStateAnswer {
  maintenance: Maintenance | null;
  disabledFeatures: Feature[];
  /** Map 18.1 (D-268); older servers do not send them. */
  announcement?: Announcement | null;
  support?: SupportContact;
}

export const FEATURES: { value: Feature; label: string; hint: string }[] = [
  { value: 'room_live', label: L('Classroom live view'), hint: L('Who is signed in on each computer of a room, live') },
  { value: 'unwanted_software', label: L('Unwanted software'), hint: L('Lists of program names and the computers that have them') },
  { value: 'reports', label: L('Reports'), hint: L('Report pages, exports and scheduled reports') },
  { value: 'remote_actions', label: L('Remote actions'), hint: L('Lock, restart, shut down and other tasks for computers') },
  { value: 'email_alerts', label: L('E-mail alerts'), hint: L('Alert e-mails and their settings') },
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
  settings: (signal?: AbortSignal) => request<ServiceSettings>('/api/v1/operations/settings', { signal }),
  changeSettings: (change: ServiceSettingsChange) =>
    request<void>('/api/v1/operations/settings', { method: 'PUT', body: change }),
  publicSettings: (signal?: AbortSignal) => request<PublicSettings>('/api/v1/public-settings', { signal }),
  log: (filter: ServerLogFilter, signal?: AbortSignal) => {
    const query = new URLSearchParams();
    for (const [key, value] of Object.entries(filter)) {
      if (value !== undefined && value !== '') query.set(key, String(value));
    }
    const suffix = query.toString();
    return request<ServerLogPage>(`/api/v1/operations/log${suffix ? `?${suffix}` : ''}`, { signal });
  },
};
