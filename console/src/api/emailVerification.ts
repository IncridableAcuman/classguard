import { request } from './client';

/** D-243 (map 1.16): the state of the own e-mail address. */
export interface EmailVerificationState {
  verified: boolean;
  verifiedAt: string | null;
  /** Whether the organization's e-mail is set up and on; without it no code can be sent. */
  emailAvailable: boolean;
  codeSentAt: string | null;
  codeExpiresAt: string | null;
}

export const emailVerificationApi = {
  state: (signal?: AbortSignal) =>
    request<EmailVerificationState>('/api/v1/me/email-verification', { signal }),
  /** E-mails a new 6-digit code (202); 429 too_soon within a minute of the last one. */
  send: () => request<{ expiresAt: string }>('/api/v1/me/email-verification', { method: 'POST' }),
  /** 204 verified; 422 wrong_code; 410 no_code (ask for a new one). */
  confirm: (code: string) =>
    request<void>('/api/v1/me/email-verification/confirm', { method: 'POST', body: { code } }),
};
