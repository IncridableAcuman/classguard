import { request } from './client';
import { L, t } from '../i18n';
import type { AuditEvent, Page } from './types';

/**
 * Users, invitations, roles and the own account (map section 4, FR-ORG-002/003, FR-IAM-004, D-184 to D-187).
 * Kept apart from endpoints.ts so the user screens change alone.
 */

export type BuiltInRole = 'owner' | 'it_administrator' | 'read_only_operator';
export type UserRole = BuiltInRole | 'custom';

export interface ScopeEntry {
  id: string;
  name: string;
}

export interface UserScope {
  organizationWide: boolean;
  branches: ScopeEntry[];
  rooms: (ScopeEntry & { branchId: string })[];
}

/** The scope a change or invitation sends: the whole organization, or up to 12 branches and 12 rooms. */
export type ScopeRequest = { organizationWide: true } | { organizationWide: false; branches: string[]; rooms: string[] };

export interface OrgUser {
  id: string;
  name: string;
  email: string;
  role: UserRole;
  customRoleId: string | null;
  customRoleName: string | null;
  scope: UserScope;
  state: 'active' | 'disabled';
  revision: number;
  /** False when the user is beyond the reader's own permissions or scope: show no change controls. */
  manageable: boolean;
  /** D-243: the user confirmed the e-mail address with an e-mailed code. */
  emailVerified: boolean;
}

/** A custom role (D-185); grantable: the reader holds every permission of it, so may give, change or delete it. */
export interface CustomRole {
  id: string;
  name: string;
  permissions: string[];
  users: number;
  revision: number;
  grantable: boolean;
}

export interface Roles {
  builtIn: { role: BuiltInRole; permissions: string[]; grantable: boolean }[];
  custom: CustomRole[];
  permissionCodes: string[];
}

/** A new account and its one-time password, shown once (PO decision 2026-12-26: no sign-up, no invitation link). */
export interface CreatedUser {
  user: OrgUser;
  temporaryPassword: string;
}

export interface OwnSession {
  id: string;
  startedAt: string;
  lastActivityAt: string;
  networkAddress: string | null;
  browser: string | null;
  current: boolean;
}

export interface SignInEntry {
  id: string;
  time: string;
  action: string;
  result: 'success' | 'refused' | 'failed';
  networkAddress: string | null;
  reason: string | null;
}

export type UserChange =
  | { role: BuiltInRole; revision: number }
  | { role: 'custom'; customRoleId: string; revision: number }
  | { state: 'active' | 'disabled'; revision: number }
  | { scope: ScopeRequest; revision: number };

const user = (id: string) => `/api/v1/users/${encodeURIComponent(id)}`;

export const usersApi = {
  users: (cursor?: string, signal?: AbortSignal) =>
    request<Page<OrgUser>>('/api/v1/users', { query: { cursor, limit: 50 }, signal }),
  changeUser: (id: string, change: UserChange) => request<OrgUser>(user(id), { method: 'PATCH', body: change }),
  createUser: (body: { email: string; name: string; role: UserRole; customRoleId?: string; scope?: ScopeRequest }) =>
    request<CreatedUser>('/api/v1/users', { method: 'POST', body }),
  endSessionsOf: (id: string) => request<{ ended: number }>(`${user(id)}/sessions`, { method: 'DELETE' }),
  /**
   * A new one-time password for another user; every session of that user ends. effectiveAt is null when it works at
   * once, else the time it starts to work (FR-IAM-009/4: the second factor was reset within 7 days).
   */
  resetPassword: (id: string, reason: string) =>
    request<{ userId: string; temporaryPassword: string; effectiveAt: string | null }>(`${user(id)}/password-reset`,
      { method: 'POST', body: { reason } }),
  /** FR-IAM-009/4: the waiting second reset of a user, for the user or anyone who may manage the user. */
  pendingReset: (id: string, signal?: AbortSignal) =>
    request<{ pending: PendingReset | null }>(`${user(id)}/pending-reset`, { signal }),
  stopPendingReset: (id: string) => request<void>(`${user(id)}/pending-reset`, { method: 'DELETE' }),
  /** The first own password after a one-time password; this session stays. */
  setInitialPassword: (currentPassword: string, newPassword: string) =>
    request<void>('/api/v1/me/initial-password', { method: 'PUT', body: { currentPassword, newPassword } }),
  activityOf: (actor: string, cursor?: string, signal?: AbortSignal) =>
    request<Page<AuditEvent>>('/api/v1/audit-events', { query: { actor, cursor, limit: 50 }, signal }),
  roles: (signal?: AbortSignal) => request<Roles>('/api/v1/roles', { signal }),
  createRole: (name: string, permissions: string[]) =>
    request<CustomRole>('/api/v1/roles', { method: 'POST', body: { name, permissions } }),
  changeRole: (id: string, name: string, permissions: string[], revision: number) =>
    request<CustomRole>(`/api/v1/roles/${encodeURIComponent(id)}`, { method: 'PATCH', body: { name, permissions, revision } }),
  deleteRole: (id: string) => request<void>(`/api/v1/roles/${encodeURIComponent(id)}`, { method: 'DELETE' }),

  ownSessions: (signal?: AbortSignal) => request<{ items: OwnSession[] }>('/api/v1/me/sessions', { signal }),
  endOwnSession: (id: string) => request<void>(`/api/v1/me/sessions/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  endOtherSessions: () => request<{ ended: number }>('/api/v1/me/sessions', { method: 'DELETE' }),
  signIns: (signal?: AbortSignal) => request<{ items: SignInEntry[] }>('/api/v1/me/sign-ins', { signal }),
  changePassword: (currentPassword: string, newPassword: string) =>
    request<void>('/api/v1/me/password', { method: 'PUT', body: { currentPassword, newPassword } }),
};

export const ROLE_LABEL: Record<string, string> = {
  owner: L('Owner'),
  it_administrator: L('IT Administrator'),
  read_only_operator: L('Read-only Operator'),
  platform_operator: L('Platform Operator'),
};

/** One person of the employee directory (map 4.12): work details only, no state, revision or controls. */
export interface DirectoryPerson {
  id: string;
  name: string;
  email: string;
  jobTitle: string | null;
  workPhone: string | null;
  role: UserRole;
  customRoleName: string | null;
  department: { id: string; name: string } | null;
  scope: UserScope;
}

export interface DirectoryFilter {
  search?: string;
  department?: string;
  branch?: string;
}

/** Work details of a user (D-194); `revision` is the user's revision, which a change of details also raises. */
export interface WorkDetails {
  jobTitle: string | null;
  workPhone: string | null;
  revision: number;
}

export const detailsApi = {
  own: (signal?: AbortSignal) => request<WorkDetails>('/api/v1/me/details', { signal }),
  changeOwn: (jobTitle: string, workPhone: string) =>
    request<WorkDetails>('/api/v1/me/details', { method: 'PUT', body: { jobTitle, workPhone } }),
  of: (id: string, signal?: AbortSignal) =>
    request<WorkDetails>(`/api/v1/users/${encodeURIComponent(id)}/details`, { signal }),
  change: (id: string, jobTitle: string, workPhone: string, revision: number) =>
    request<WorkDetails>(`/api/v1/users/${encodeURIComponent(id)}/details`, {
      method: 'PUT',
      body: { jobTitle, workPhone, revision },
    }),
};

export const directoryApi = {
  people: (filter: DirectoryFilter, cursor?: string, signal?: AbortSignal) =>
    request<Page<DirectoryPerson>>('/api/v1/directory', {
      query: { search: filter.search, department: filter.department, branch: filter.branch, cursor, limit: 50 },
      signal,
    }),
};

export function roleName(u: Pick<OrgUser, 'role' | 'customRoleName'>): string {
  return u.role === 'custom' ? (u.customRoleName ?? t('Custom role')) : t(ROLE_LABEL[u.role] ?? u.role);
}

export function scopeSummary(scope: UserScope): string {
  if (scope.organizationWide) return t('Whole organization');
  const parts = [...scope.branches.map((b) => b.name), ...scope.rooms.map((r) => r.name)];
  return parts.length === 0 ? t('Nothing') : parts.join(', ');
}

/** A second reset that waits 24 hours (FR-IAM-009/4). */
export interface PendingReset {
  id: string;
  kind: 'password' | 'factor';
  requestedAt: string;
  effectiveAt: string;
  requestedByName: string | null;
}
