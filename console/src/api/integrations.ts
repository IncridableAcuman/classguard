import { request } from './client';

/** Map section 19 (D-227 and later): API tokens, the API description, webhooks and SIEM export of an organization. */

export type TokenPermission = 'device.read' | 'policy.read' | 'audit.read' | 'data.export';

export interface ApiToken {
  id: string;
  name: string;
  prefix: string;
  permissions: TokenPermission[];
  createdAt: string;
  createdByName: string;
  expiresAt: string;
  lastUsedAt: string | null;
  revokedAt: string | null;
  revokedByName: string | null;
}

export interface CreatedApiToken extends ApiToken {
  /** Shown once; the server keeps only its SHA-256. */
  value: string;
}

export interface ApiDescription {
  info?: { title?: string; version?: string; description?: string };
  paths?: Record<string, Record<string, { summary?: string; description?: string; tags?: string[] }>>;
}

export const integrations = {
  apiTokens: (signal?: AbortSignal) =>
    request<{ items: ApiToken[]; permissions: TokenPermission[] }>('/api/v1/api-tokens', { signal }),
  createApiToken: (name: string, permissions: TokenPermission[], days: number) =>
    request<CreatedApiToken>('/api/v1/api-tokens', { method: 'POST', body: { name, permissions, days } }),
  revokeApiToken: (id: string) =>
    request<void>(`/api/v1/api-tokens/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  apiDescription: (signal?: AbortSignal) => request<ApiDescription>('/api/v1/api-description', { signal }),
};
