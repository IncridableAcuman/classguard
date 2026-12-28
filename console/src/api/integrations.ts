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

/** A schema of the OpenAPI description, as far as the console reads it. */
export interface OpenApiSchema {
  $ref?: string;
  type?: string | string[];
  format?: string;
  enum?: unknown[];
  items?: OpenApiSchema;
  properties?: Record<string, OpenApiSchema>;
  required?: string[];
  description?: string;
  oneOf?: OpenApiSchema[];
  anyOf?: OpenApiSchema[];
}

/** Map 18.8 (D-234): what a route needs, added by the server from the route rules it enforces. */
export interface RouteAccess {
  access: 'open' | 'session' | 'permission' | 'device_key';
  permission: string | null;
  verification: boolean;
  wholeOrganization: boolean;
  apiToken: boolean;
}

export interface OpenApiOperation {
  summary?: string;
  description?: string;
  tags?: string[];
  parameters?: { $ref?: string; name?: string; in?: string; required?: boolean; description?: string; schema?: OpenApiSchema }[];
  requestBody?: { $ref?: string; content?: Record<string, { schema?: OpenApiSchema }> };
  responses?: Record<string, { $ref?: string; description?: string; content?: Record<string, { schema?: OpenApiSchema }> }>;
  'x-classguard-access'?: RouteAccess;
}

export interface ApiDescription {
  info?: { title?: string; version?: string; description?: string };
  paths?: Record<string, Record<string, OpenApiOperation>>;
  components?: Record<string, unknown>;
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

export type WebhookEvent = 'alert.opened' | 'alert.escalated' | 'alert.closed' | 'room_alert.opened' | 'room_alert.closed' | 'audit.recorded';

export interface Webhook {
  id: string;
  name: string;
  url: string;
  events: WebhookEvent[];
  enabled: boolean;
  createdAt: string;
  createdByName: string;
  changedAt: string;
  revision: number;
  failuresInRow: number;
  lastSuccessAt: string | null;
  lastFailureAt: string | null;
  lastFailure: string | null;
}

export interface WebhookWithSecret extends Webhook {
  /** Shown once; the server derives it again only to sign. */
  secret: string;
}

export interface WebhookDelivery {
  id: string;
  eventType: string;
  eventKey: string;
  createdAt: string;
  state: 'queued' | 'sent' | 'failed';
  attempts: number;
  nextAttemptAt: string | null;
  finishedAt: string | null;
  responseStatus: number | null;
  failure: string | null;
}

export interface WebhookChange {
  name?: string;
  url?: string;
  events?: WebhookEvent[];
  enabled?: boolean;
  revision?: number;
}

export interface SiemSettings {
  configured: boolean;
  enabled: boolean;
  host: string | null;
  port: number;
  caCertificate: string | null;
  revision: number;
  sentTotal: number;
  lastSentAt: string | null;
  lastFailureAt: string | null;
  lastFailure: string | null;
}

export const hooks = {
  webhooks: (signal?: AbortSignal) =>
    request<{ items: Webhook[]; events: WebhookEvent[] }>('/api/v1/webhooks', { signal }),
  createWebhook: (change: WebhookChange) =>
    request<WebhookWithSecret>('/api/v1/webhooks', { method: 'POST', body: change }),
  changeWebhook: (id: string, change: WebhookChange) =>
    request<Webhook>(`/api/v1/webhooks/${encodeURIComponent(id)}`, { method: 'PATCH', body: change }),
  deleteWebhook: (id: string) => request<void>(`/api/v1/webhooks/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  renewWebhookSecret: (id: string) =>
    request<WebhookWithSecret>(`/api/v1/webhooks/${encodeURIComponent(id)}/secret`, { method: 'POST' }),
  testWebhook: (id: string) =>
    request<{ delivered: boolean; responseStatus: number | null; failure: string | null }>(
      `/api/v1/webhooks/${encodeURIComponent(id)}/test`, { method: 'POST' }),
  webhookDeliveries: (id: string, signal?: AbortSignal) =>
    request<{ items: WebhookDelivery[] }>(`/api/v1/webhooks/${encodeURIComponent(id)}/deliveries`, { signal }),
  siemSettings: (signal?: AbortSignal) => request<SiemSettings>('/api/v1/siem-settings', { signal }),
  saveSiemSettings: (body: { enabled: boolean; host: string; port: number; caCertificate: string | null; revision: number }) =>
    request<SiemSettings>('/api/v1/siem-settings', { method: 'PUT', body }),
  testSiem: () => request<{ delivered: boolean; failure: string | null }>('/api/v1/siem-settings/test', { method: 'POST' }),
};
