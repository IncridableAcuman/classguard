import { request } from './client';

/** Map 8.6 (D-263): a site category a rule set can block; domains is null while its list is not loaded. */
export interface SiteCategory {
  id: string;
  name: string;
  domains: number | null;
  importedAt: string | null;
}

export interface SiteCategoryCatalog {
  items: SiteCategory[];
  /** The source of the lists, shown with them (CC BY-SA). */
  attribution: string;
}

export interface SiteCategoryList {
  domains: number;
  size: number;
  sha256: string;
  importedAt: string;
  importedByName: string;
}

export interface SiteCategoryUpload {
  id: string;
  category: string;
  size: number;
  partsExpected: number;
  partsStored: number;
  createdAt: string;
  createdByName: string;
}

/** What the Platform Operator sees of a category: the UT1 folder, its list and an unfinished upload. */
export interface SiteCategoryEntry {
  id: string;
  name: string;
  source: string;
  list: SiteCategoryList | null;
  upload: SiteCategoryUpload | null;
}

export interface SiteCategoryLists {
  items: SiteCategoryEntry[];
  partSize: number;
  maxSize: number;
  attribution: string;
}

export const siteCategoryApi = {
  catalog: (signal?: AbortSignal) => request<SiteCategoryCatalog>('/api/v1/site-categories', { signal }),
  lists: (signal?: AbortSignal) => request<SiteCategoryLists>('/api/v1/site-category-lists', { signal }),
  start: (category: string, size: number) =>
    request<SiteCategoryUpload>('/api/v1/site-category-uploads', { method: 'POST', body: { category, size } }),
  part: (id: string, part: number, data: string) =>
    request<void>(`/api/v1/site-category-uploads/${id}/parts/${part}`, { method: 'PUT', body: { data } }),
  complete: (id: string) =>
    request<SiteCategoryList>(`/api/v1/site-category-uploads/${id}/completion`, { method: 'POST' }),
  remove: (category: string) =>
    request<void>(`/api/v1/site-category-lists/${encodeURIComponent(category)}`, { method: 'DELETE' }),
};
