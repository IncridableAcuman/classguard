import { request } from './client';
import type { OrganizationSettings } from './types';

/** What the Owner may change in one request; a value left out stays as it is. */
export type OrganizationChange = Partial<Pick<OrganizationSettings, 'name' | 'language' | 'kind'>>;

/**
 * The Owner changes the organization's settings with its revision: the language of the texts the server writes
 * (D-236, map 20.16) or the kind of organization (D-288).
 */
export const changeOrganization = (change: OrganizationChange, revision: number) =>
  request<OrganizationSettings>('/api/v1/organization', { method: 'PATCH', body: { ...change, revision } });
