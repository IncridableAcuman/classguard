import { ApiError, download, request } from './client';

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

/** Map 6.4: the installers of this server, the Windows MSI (D-177) and the Linux Debian package (D-264). */
export type InstallerSystem = 'windows' | 'linux';

export interface AgentInstaller {
  id: string;
  system: InstallerSystem;
  version: string;
  fileName: string;
  size: number;
  sha256: string | null;
  notes: string | null;
  state: 'uploading' | 'ready';
  createdAt: string;
  createdByName: string;
  readyAt: string | null;
  partsExpected: number;
  partsStored: number;
}

/** What organization users see of the ready installer. */
export interface ReadyInstaller {
  system: InstallerSystem;
  version: string;
  fileName: string;
  size: number;
  sha256: string;
  readyAt: string;
}

/** The command that installs the agent with a room code (D-176). */
export function msiCommand(fileName: string, code: string): string {
  return `msiexec /i ${fileName} /qn ROOMCODE=${code}`;
}

/** The command that installs the Linux package with a room code (D-176, D-264). */
export function debCommand(fileName: string, code: string): string {
  return `sudo CLASSGUARD_ROOM_CODE=${code} apt install ./${fileName}`;
}

/** Windows Installer versions: major and minor at most 255, build at most 65535. */
export function installerVersionOk(version: string): boolean {
  const m = /^(0|[1-9]\d{0,2})\.(0|[1-9]\d{0,2})\.(0|[1-9]\d{0,4})$/.exec(version.trim());
  return !!m && Number(m[1]) <= 255 && Number(m[2]) <= 255 && Number(m[3]) <= 65535;
}

const INSTALLERS = '/api/v1/agent-installers';

export const agentInstallerApi = {
  list: (signal?: AbortSignal) =>
    request<{ items: AgentInstaller[]; partSize: number }>(INSTALLERS, { signal }),
  start: (system: InstallerSystem, version: string, size: number, notes: string) =>
    request<AgentInstaller>(INSTALLERS, { method: 'POST', body: { system, version: version.trim(), size, notes: notes.trim() || null } }),
  part: (id: string, part: number, data: string) =>
    request<void>(`${INSTALLERS}/${id}/parts/${part}`, { method: 'PUT', body: { data } }),
  complete: (id: string) => request<AgentInstaller>(`${INSTALLERS}/${id}/completion`, { method: 'POST' }),
  remove: (id: string) => request<void>(`${INSTALLERS}/${id}`, { method: 'DELETE' }),
  /** The ready installer, or null when none was uploaded. */
  ready: async (system: InstallerSystem, signal?: AbortSignal): Promise<ReadyInstaller | null> => {
    try {
      return await request<ReadyInstaller>(`/api/v1/agent-installer?system=${system}`, { signal });
    } catch (failure) {
      if (failure instanceof ApiError && failure.status === 404) return null;
      throw failure;
    }
  },
  download: (system: InstallerSystem) => download(`/api/v1/agent-installer/file?system=${system}`),
};
