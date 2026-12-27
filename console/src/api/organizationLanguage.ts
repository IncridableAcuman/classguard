import { request } from './client';
import type { OrganizationSettings } from './types';

/** D-236 (map 20.16): the Owner sets the language of the texts the server writes for the organization. */
export const changeOrganizationLanguage = (language: OrganizationSettings['language'], revision: number) =>
  request<OrganizationSettings>('/api/v1/organization', { method: 'PATCH', body: { language, revision } });
