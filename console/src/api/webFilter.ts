import { request } from './client';

/** The organization's DNS filter switch (map 8.13, D-261); revision 0 while never changed. */
export interface WebFilterSettings {
  dnsFilter: boolean;
  revision: number;
  changedAt: string | null;
  changedByName: string | null;
}

/** Blocked lookups of the agents' DNS filters (map 8.14, 8.15, D-262): counts only, never a site. */
export interface WebBlocks {
  days: number;
  dnsFilter: boolean;
  total: number;
  devices: number;
  byDay: { day: string; count: number }[];
  byRuleSet: { id: string; name: string; count: number }[];
  byRoom: { id: string | null; name: string | null; branchId: string | null; count: number }[];
}

export type BlockRange = 7 | 30 | 90;

export const webFilterSettings = (signal?: AbortSignal) =>
  request<WebFilterSettings>('/api/v1/web-filter-settings', { signal });

export const changeWebFilterSettings = (dnsFilter: boolean, revision: number) =>
  request<WebFilterSettings>('/api/v1/web-filter-settings', { method: 'PUT', body: { dnsFilter, revision } });

export const webBlocks = (days: BlockRange, signal?: AbortSignal) =>
  request<WebBlocks>(`/api/v1/web-blocks?days=${days}`, { signal });
