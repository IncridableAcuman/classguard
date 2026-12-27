import { request } from './client';

/**
 * Map 6.10, 6.11 (FR-AGENT-008, FR-AGENT-009, ADR-016, ADR-019): agent releases of the Platform Operator. A release
 * is signed offline (classguard-release sign); the console sends its signed description, then the program file in
 * parts, then starts the stages 5% → 25% → 100%.
 */

export type ReleaseState = 'uploading' | 'registered' | 'rolling' | 'stopped';
export type KeyId = 'primary' | 'reserve';

export interface ReleaseCounts {
  fetched: number;
  installing: number;
  confirmed: number;
  rolledBack: number;
  refused: number;
  /** Fetched more than an hour ago and no answer yet. */
  noAnswer: number;
}

export interface AgentRelease {
  id: string;
  version: string;
  os: string;
  arch: string;
  keyId: KeyId;
  size: number;
  sha256: string;
  downgradeAllowed: boolean;
  notes: string | null;
  state: ReleaseState;
  stage: 0 | 5 | 25 | 100;
  stageStartedAt: string | null;
  nextStageFrom: string | null;
  repeated: boolean;
  stopReason: string | null;
  stoppedAt: string | null;
  createdAt: string;
  createdByName: string;
  revision: number;
  partsExpected: number;
  partsStored: number;
  stageCounts: ReleaseCounts;
  totalCounts: ReleaseCounts;
}

export interface UpdateKey {
  keyId: KeyId;
  publicKey: string;
  changedAt: string;
  changedByName: string;
}

export interface ReleaseOverview {
  items: AgentRelease[];
  keys: UpdateKey[];
  versionsInUse: { version: string; devices: number }[];
  partSize: number;
}

/** The file classguard-release sign writes. */
export interface SignedRelease {
  keyId: string;
  description: string;
  signature: string;
}

/** Reads release.json; null when it is not one. */
export function parseSignedRelease(text: string): SignedRelease | null {
  try {
    const v = JSON.parse(text) as Record<string, unknown>;
    if (v && typeof v.keyId === 'string' && typeof v.description === 'string' && typeof v.signature === 'string') {
      return { keyId: v.keyId, description: v.description, signature: v.signature };
    }
  } catch {
    // not JSON
  }
  return null;
}

/** The next stage the operator may start, or null. */
export function nextStage(r: AgentRelease): 5 | 25 | 100 | null {
  if (r.state === 'registered') return 5;
  if (r.state !== 'rolling') return null;
  if (r.stage === 5) return 25;
  if (r.stage === 25) return 100;
  return null;
}

/** Base64 of a part of a file. */
export async function partBase64(file: Blob, index: number, size: number): Promise<string> {
  const bytes = new Uint8Array(await file.slice(index * size, (index + 1) * size).arrayBuffer());
  let text = '';
  for (let i = 0; i < bytes.length; i += 0x8000) {
    text += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
  }
  return btoa(text);
}

const BASE = '/api/v1/agent-releases';

export const agentReleaseApi = {
  overview: (signal?: AbortSignal) => request<ReleaseOverview>(BASE, { signal }),
  setKey: (keyId: KeyId, publicKey: string) =>
    request<void>(`/api/v1/agent-update-keys/${keyId}`, { method: 'PUT', body: { publicKey } }),
  register: (signed: SignedRelease, notes: string) =>
    request<AgentRelease>(BASE, { method: 'POST', body: { ...signed, notes: notes.trim() || null } }),
  part: (id: string, part: number, data: string) =>
    request<void>(`${BASE}/${id}/parts/${part}`, { method: 'PUT', body: { data } }),
  complete: (id: string) => request<AgentRelease>(`${BASE}/${id}/completion`, { method: 'POST' }),
  remove: (id: string) => request<void>(`${BASE}/${id}`, { method: 'DELETE' }),
  stage: (id: string, stage: number, revision: number, confirmedNoAnswer?: number) =>
    request<AgentRelease>(`${BASE}/${id}/stage`, { method: 'POST', body: { stage, revision, confirmedNoAnswer } }),
  stop: (id: string, reason: string, revision: number) =>
    request<AgentRelease>(`${BASE}/${id}/stop`, { method: 'POST', body: { reason, revision } }),
  repeat: (id: string, reason: string, revision: number) =>
    request<AgentRelease>(`${BASE}/${id}/repeat`, { method: 'POST', body: { reason, revision } }),
};
