import type { ErrorBody } from './types';
import { t } from '../i18n';

/**
 * The one HTTP client of the console. The session is the server's own HttpOnly cookie (ADR-010): the console
 * never sees, stores or sends a session value itself, and keeps nothing in localStorage or sessionStorage.
 * Forged requests are refused by the server through the exact Origin, which the browser sets on every changing
 * request of this same-origin page, and by JSON-only bodies (SECURITY_ARCHITECTURE §2).
 */
export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly field: string | null;
  readonly requestId: string | null;
  /** Seconds from the Retry-After header of a 429 or 503 answer (D-159), else null. */
  readonly retryAfter: number | null;

  constructor(status: number, body: Partial<ErrorBody> | null, retryAfter: number | null = null) {
    super(body?.message ?? t('Request failed ({status})', { status }));
    this.name = 'ApiError';
    this.status = status;
    this.code = body?.code ?? (status === 0 ? 'network' : 'unexpected');
    this.field = body?.field ?? null;
    this.requestId = body?.requestId ?? null;
    this.retryAfter = retryAfter;
  }
}

/** Called once for every 401 session_ended, so the console can return to sign-in. */
let sessionEndedListener: (() => void) | null = null;

export function onSessionEnded(listener: (() => void) | null): void {
  sessionEndedListener = listener;
}

/**
 * Asks the person for a second-factor code when a route needs a fresh verification (403 verification_required,
 * FR-IAM-005, D-181). Resolves true when the session was verified; the request is then sent once more.
 */
let verificationHandler: (() => Promise<boolean>) | null = null;

export function onVerificationRequired(handler: (() => Promise<boolean>) | null): void {
  verificationHandler = handler;
}

type Query = Record<string, string | number | boolean | undefined | null>;

export function withQuery(path: string, query?: Query): string {
  if (!query) return path;
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(query)) {
    if (value !== undefined && value !== null && value !== '') params.set(key, String(value));
  }
  const text = params.toString();
  return text ? `${path}?${text}` : path;
}

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PATCH' | 'PUT' | 'DELETE';
  body?: unknown;
  query?: Query;
  signal?: AbortSignal;
}

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  try {
    return await send<T>(path, options);
  } catch (failure) {
    if (failure instanceof ApiError && failure.status === 403 && failure.code === 'verification_required'
      && verificationHandler && !path.startsWith('/api/v1/session')) {
      if (await verificationHandler()) return send<T>(path, options);
    }
    throw failure;
  }
}

async function send<T>(path: string, options: RequestOptions): Promise<T> {
  const method = options.method ?? 'GET';
  const headers: Record<string, string> = { Accept: 'application/json' };
  if (options.body !== undefined) headers['Content-Type'] = 'application/json';
  let response: Response;
  try {
    response = await fetch(withQuery(path, options.query), {
      method,
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
      credentials: 'same-origin',
      cache: 'no-store',
      signal: options.signal,
    });
  } catch (failure) {
    if (failure instanceof DOMException && failure.name === 'AbortError') throw failure;
    throw new ApiError(0, { code: 'network', message: t('The server cannot be reached.') });
  }
  if (response.status === 204) return undefined as T;
  const text = await response.text();
  let body: unknown = null;
  if (text) {
    try {
      body = JSON.parse(text);
    } catch {
      body = null;
    }
  }
  if (!response.ok) {
    const wait = Number(response.headers.get('Retry-After'));
    const error = new ApiError(response.status, body as Partial<ErrorBody> | null,
      Number.isInteger(wait) && wait > 0 ? wait : null);
    if (response.status === 401 && error.code === 'session_ended' && !path.endsWith('/session')) {
      sessionEndedListener?.();
    }
    throw error;
  }
  return body as T;
}

/**
 * Downloads a file of a GET route (exports): the browser saves it under the server's file name. An error answer is
 * thrown as ApiError like any request.
 */
export async function download(path: string, query?: Query): Promise<void> {
  let response: Response;
  try {
    response = await fetch(withQuery(path, query), { credentials: 'same-origin', cache: 'no-store' });
  } catch {
    throw new ApiError(0, { code: 'network', message: t('The server cannot be reached.') });
  }
  if (!response.ok) {
    let body: unknown = null;
    try {
      body = await response.json();
    } catch {
      body = null;
    }
    throw new ApiError(response.status, body as Partial<ErrorBody> | null, null);
  }
  const blob = await response.blob();
  const name = /filename="([^"]+)"/.exec(response.headers.get('Content-Disposition') ?? '')?.[1] ?? 'export.csv';
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = name;
  document.body.appendChild(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(url);
}

/** A user-facing sentence for an error code of SRS §6.1. */
export function describeError(error: unknown): string {
  if (!(error instanceof ApiError)) return t('Something went wrong. Try again.');
  switch (error.code) {
    case 'network':
      return t('The server cannot be reached. Check the connection and try again.');
    case 'session_ended':
      return t('Your session has ended. Sign in again.');
    case 'permission_missing':
      return t('Your role does not permit this action.');
    case 'export_too_large':
      return t('Too many records for one file. Choose a shorter time range or an action.');
    case 'verification_required':
      return t('This action needs a recent second-factor verification. Enter a code from your authenticator app and try again.');
    case 'code_refused':
      return t('The code was not accepted. Wait for the next code in your authenticator app and try again.');
    case 'organization_suspended':
      return t('Your organization is suspended. Contact ClassGuard support or your organization owner.');
    case 'not_found':
      return t('Not found. It may have been removed, or it belongs to another organization.');
    case 'subscription_expired':
      return t('The subscription of your organization has ended: the console is read-only. The owner can renew it on the Subscription page.');
    case 'device_limit_reached':
      return t('All computers of the plan are in use. Retire a computer or move to a larger plan.');
    case 'revision_conflict':
    case 'old_revision':
      return t('Someone else changed this in the meantime. The latest data has been loaded; check it and try again.');
    case 'email_not_available':
      return t('The organization\'s e-mail is not set up or is turned off. Set it up on the Alerts page.');
    case 'state_conflict':
      return t('The current state does not permit this action.');
    case 'already_exists':
      return t('This name is already used.');
    case 'invalid_value':
      return error.field ? t('Invalid value: {field}.', { field: error.field }) : t('Invalid value.');
    case 'limit_reached':
      return error.retryAfter
        ? t('Too many requests. Try again in {count} seconds.', { count: error.retryAfter })
        : t('Too many requests. Try again later.');
    case 'maintenance':
      return t('ClassGuard is in maintenance. You can look at everything, but changes are not possible right now.');
    case 'feature_disabled':
      return t('This part of ClassGuard is turned off for your organization.');
    case 'overloaded':
      return t('The server is busy or storage is full. Nothing was changed. Try again later.');
    case 'already_online':
      return t('The computer is already on.');
    case 'no_hardware_address':
      return t('The computer has not reported its network card yet, so it cannot be turned on remotely. It needs a recent agent and one connection.');
    case 'no_relay':
      return t('No computer is on in the same network or room to send the signal. Turn on one computer there first.');
    case 'nothing_to_wake':
      return t('Every computer of the room is already on.');
    case 'origin_refused':
      return t('The request was refused because it did not come from the console address.');
    default:
      return error.message || t('Something went wrong. Try again.');
  }
}
