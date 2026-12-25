import { request } from './client';
import type {
  AuditEvent,
  Device,
  DeviceChange,
  DeviceDetails,
  DeviceEvent,
  DeviceFilter,
  Group,
  Me,
  MemberChange,
  Page,
  SignInAnswer,
} from './types';

/** Every route the console uses, once (api/openapi.yaml). */
export const api = {
  signIn: (signInName: string, email: string, password: string) =>
    request<SignInAnswer>('/api/v1/session', { method: 'POST', body: { signInName, email, password } }),
  signOut: () => request<void>('/api/v1/session', { method: 'DELETE' }),
  me: (signal?: AbortSignal) => request<Me>('/api/v1/me', { signal }),

  devices: (filter: DeviceFilter, signal?: AbortSignal) =>
    request<Page<Device>>('/api/v1/devices', { query: { ...filter }, signal }),
  device: (id: string, signal?: AbortSignal) =>
    request<DeviceDetails>(`/api/v1/devices/${encodeURIComponent(id)}`, { signal }),
  deviceEvents: (id: string, query: { type?: string; cursor?: string; limit?: number }, signal?: AbortSignal) =>
    request<Page<DeviceEvent>>(`/api/v1/devices/${encodeURIComponent(id)}/events`, { query, signal }),
  changeOwnership: (id: string, ownership: 'corporate', revision: number) =>
    request<DeviceDetails>(`/api/v1/devices/${encodeURIComponent(id)}`, {
      method: 'PATCH',
      body: { ownership, revision },
    }),
  revoke: (id: string, reason: string) =>
    request<DeviceChange>(`/api/v1/devices/${encodeURIComponent(id)}/revoke`, { method: 'POST', body: { reason } }),
  retire: (id: string, reason: string) =>
    request<DeviceChange>(`/api/v1/devices/${encodeURIComponent(id)}/retire`, { method: 'POST', body: { reason } }),

  groups: (cursor?: string, signal?: AbortSignal) =>
    request<Page<Group>>('/api/v1/groups', { query: { cursor, limit: 200 }, signal }),
  createGroup: (name: string) => request<Group>('/api/v1/groups', { method: 'POST', body: { name } }),
  renameGroup: (id: string, name: string, revision: number) =>
    request<Group>(`/api/v1/groups/${encodeURIComponent(id)}`, { method: 'PATCH', body: { name, revision } }),
  deleteGroup: (id: string) => request<void>(`/api/v1/groups/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  changeMembers: (id: string, change: { add?: string[]; remove?: string[]; previewOnly?: boolean }) =>
    request<MemberChange>(`/api/v1/groups/${encodeURIComponent(id)}/members`, { method: 'POST', body: change }),

  auditForTarget: (target: string, signal?: AbortSignal) =>
    request<Page<AuditEvent>>('/api/v1/audit-events', { query: { target, limit: 50 }, signal }),
};
