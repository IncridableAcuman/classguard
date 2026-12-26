import { request } from './client';

/** Inquiries from the contact form of the landing page, for the Platform Operator (org.manage). */

export type InquiryState = 'new' | 'contacted' | 'closed';

export interface Inquiry {
  id: string;
  createdAt: string;
  name: string;
  organization: string | null;
  phone: string;
  computers: number | null;
  message: string | null;
  language: 'uz' | 'ru' | 'en';
  state: InquiryState;
  changedAt: string | null;
  changedByName: string | null;
  revision: number;
}

export interface InquiryPage {
  items: Inquiry[];
  nextCursor: string | null;
  open: number;
}

export const inquiriesApi = {
  list: (state: InquiryState | undefined, cursor: string | undefined, signal?: AbortSignal) => {
    const query = new URLSearchParams();
    if (state) query.set('state', state);
    if (cursor) query.set('cursor', cursor);
    const q = query.toString();
    return request<InquiryPage>(`/api/v1/inquiries${q ? `?${q}` : ''}`, { signal });
  },
  change: (id: string, state: InquiryState, revision: number) =>
    request<Inquiry>(`/api/v1/inquiries/${encodeURIComponent(id)}`, { method: 'PATCH', body: { state, revision } }),
};
