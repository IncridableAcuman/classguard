import { ApiError, request } from './client';
import { t } from '../i18n';

/** Screen viewing only with consent (map 11.7 and 11.8, D-270). */
export type ScreenState = 'requested' | 'active' | 'refused' | 'ended' | 'expired';
export type ScreenEndReason = 'viewer' | 'user' | 'refused' | 'no_answer' | 'idle' | 'time_limit' | 'agent_lost'
  | 'not_supported' | 'failed';

export interface ScreenSession {
  id: string;
  deviceId: string;
  deviceName: string;
  requestedByName: string;
  state: ScreenState;
  createdAt: string;
  answeredAt: string | null;
  endedAt: string | null;
  endReason: ScreenEndReason | null;
  /** D-272: the session also asked for mouse and keyboard; inputs counts what was sent (never what). */
  control: boolean;
  inputs: number;
}

/** One input of the viewer (D-272); x and y are a share of the picture. */
export type ScreenInput =
  | { type: 'click'; x: number; y: number; button: 'left' | 'right'; count: 1 | 2 }
  | { type: 'scroll'; x: number; y: number; dy: number }
  | { type: 'text'; text: string }
  | { type: 'key'; key: string };

/** The keys the computer accepts; the same list as the server and the agent. */
export const SCREEN_KEYS = new Set(['enter', 'tab', 'backspace', 'escape', 'delete', 'space', 'up', 'down', 'left',
  'right', 'home', 'end', 'pageup', 'pagedown', 'f5', 'ctrl+a', 'ctrl+c', 'ctrl+v', 'ctrl+x', 'ctrl+z', 'ctrl+y',
  'ctrl+s', 'ctrl+f', 'alt+tab', 'alt+f4', 'shift+tab']);

/** The latest picture: a blob, nothing yet (waiting), or the session has ended. */
export type ScreenFrame = { kind: 'picture'; blob: Blob; at: string | null } | { kind: 'waiting' } | { kind: 'ended' };

export const screenApi = {
  request: (deviceId: string, control = false) =>
    request<ScreenSession>(`/api/v1/devices/${encodeURIComponent(deviceId)}/screen-sessions`,
      { method: 'POST', body: { control } }),
  input: (id: string, events: ScreenInput[]) =>
    request<{ sent: number }>(`/api/v1/screen-sessions/${encodeURIComponent(id)}/input`,
      { method: 'POST', body: { events } }),
  history: (deviceId: string, signal?: AbortSignal) =>
    request<{ items: ScreenSession[] }>(`/api/v1/devices/${encodeURIComponent(deviceId)}/screen-sessions`, { signal }),
  get: (id: string, signal?: AbortSignal) =>
    request<ScreenSession>(`/api/v1/screen-sessions/${encodeURIComponent(id)}`, { signal }),
  end: (id: string) => request<ScreenSession>(`/api/v1/screen-sessions/${encodeURIComponent(id)}/end`, { method: 'POST' }),
  frame: async (id: string, signal?: AbortSignal): Promise<ScreenFrame> => {
    let response: Response;
    try {
      response = await fetch(`/api/v1/screen-sessions/${encodeURIComponent(id)}/frame`,
        { credentials: 'same-origin', cache: 'no-store', signal });
    } catch (failure) {
      if (signal?.aborted) throw failure;
      throw new ApiError(0, { code: 'network', message: t('The server cannot be reached.') });
    }
    if (response.status === 204) return { kind: 'waiting' };
    if (response.status === 409) return { kind: 'ended' };
    if (!response.ok) {
      let body: unknown = null;
      try {
        body = await response.json();
      } catch {
        body = null;
      }
      throw new ApiError(response.status, body as never, null);
    }
    return { kind: 'picture', blob: await response.blob(), at: response.headers.get('X-Frame-Time') };
  },
};

/** Whether the session may still show pictures. */
export const screenOpen = (s: ScreenSession) => s.state === 'requested' || s.state === 'active';
