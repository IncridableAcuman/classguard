import { request } from './client';

/** Security incidents of the organization (device map 13.15), for users with audit.read. */

export type IncidentState = 'open' | 'investigating' | 'closed';
export type IncidentSeverity = 'low' | 'medium' | 'high';

export interface Incident {
  id: string;
  title: string;
  description: string | null;
  severity: IncidentSeverity;
  state: IncidentState;
  sourceEventId: string | null;
  sourceAction: string | null;
  sourceTime: string | null;
  openedAt: string;
  openedByName: string;
  changedAt: string;
  changedByName: string;
  closedAt: string | null;
  revision: number;
}

export interface IncidentNote {
  id: string;
  writtenAt: string;
  authorName: string;
  text: string;
}

export interface IncidentDetail extends Incident {
  notes: IncidentNote[];
}

export const incidentsApi = {
  list: (state: IncidentState | 'unresolved' | undefined, signal?: AbortSignal) =>
    request<{ items: Incident[]; unresolved: number }>('/api/v1/security-incidents', { query: { state }, signal }),
  get: (id: string, signal?: AbortSignal) =>
    request<IncidentDetail>(`/api/v1/security-incidents/${encodeURIComponent(id)}`, { signal }),
  open: (body: { title: string; description: string | null; severity: IncidentSeverity; sourceEventId: string | null }) =>
    request<IncidentDetail>('/api/v1/security-incidents', { method: 'POST', body }),
  change: (id: string, change: { state?: IncidentState; severity?: IncidentSeverity }, revision: number) =>
    request<IncidentDetail>(`/api/v1/security-incidents/${encodeURIComponent(id)}`, {
      method: 'PATCH',
      body: { ...change, revision },
    }),
  addNote: (id: string, text: string) =>
    request<IncidentDetail>(`/api/v1/security-incidents/${encodeURIComponent(id)}/notes`, {
      method: 'POST',
      body: { text },
    }),
};
