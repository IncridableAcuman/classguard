import { request } from './client';
import { partBase64 } from './agentReleases';

/** Software deployment (map 9.7 to 9.12, D-258). */
export type SilentKind = 'msi' | 'nsis' | 'inno' | 'quiet';
export type DeployLevel = 'device' | 'room' | 'branch' | 'organization';
export type DeployKind = 'install' | 'uninstall';

export interface SoftwarePackage {
  id: string;
  name: string;
  version: string;
  fileType: 'msi' | 'exe';
  fileName: string;
  silent: SilentKind;
  programName: string | null;
  size: number;
  sha256: string | null;
  state: 'uploading' | 'ready';
  createdAt: string;
  createdByName: string | null;
  readyAt: string | null;
  archivedAt: string | null;
  partsExpected: number;
  partsStored: number;
}

export interface PackageList {
  items: SoftwarePackage[];
  partSize: number;
  maxSize: number;
}

export interface Deployment {
  batchId: string;
  kind: DeployKind;
  packageId: string | null;
  programName: string | null;
  createdAt: string;
  createdBy: string | null;
  states: Record<string, number>;
}

export interface DeploymentDevice {
  deviceId: string;
  deviceName: string;
  task: { id: string; state: string; message: string | null; finishedAt: string | null };
}

export interface DeployRequest {
  kind: DeployKind;
  packageId?: string;
  programName?: string;
  level: DeployLevel;
  targetId?: string;
}

const PACKAGES = '/api/v1/software-packages';
const DEPLOYMENTS = '/api/v1/software-deployments';

export const softwareApi = {
  packages: (signal?: AbortSignal) => request<PackageList>(PACKAGES, { signal }),
  start: (body: { name: string; version: string; fileName: string; silent?: SilentKind; programName?: string; size: number }) =>
    request<SoftwarePackage>(PACKAGES, { method: 'POST', body }),
  part: (id: string, part: number, data: string) =>
    request<void>(`${PACKAGES}/${encodeURIComponent(id)}/parts/${part}`, { method: 'PUT', body: { data } }),
  complete: (id: string) => request<SoftwarePackage>(`${PACKAGES}/${encodeURIComponent(id)}/completion`, { method: 'POST' }),
  archive: (id: string) => request<void>(`${PACKAGES}/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  deploy: (body: DeployRequest) =>
    request<{ batchId: string; tasks: number; skipped: number }>(DEPLOYMENTS, { method: 'POST', body }),
  deployments: (packageId?: string, signal?: AbortSignal) =>
    request<{ items: Deployment[] }>(DEPLOYMENTS, { query: packageId ? { packageId } : {}, signal }),
  deployment: (batch: string, signal?: AbortSignal) =>
    request<{ items: DeploymentDevice[] }>(`${DEPLOYMENTS}/${encodeURIComponent(batch)}`, { signal }),
};

/** Uploads a file in parts and completes the package. */
export async function uploadPackage(pkg: SoftwarePackage, file: Blob, partSize: number, progress: (done: number) => void) {
  const parts = Math.max(1, Math.ceil(file.size / partSize));
  for (let i = pkg.partsStored; i < parts; i++) {
    await softwareApi.part(pkg.id, i, await partBase64(file, i, partSize));
    progress(i + 1);
  }
  return softwareApi.complete(pkg.id);
}

/** The silent kind an installer file suggests: msi for .msi files, otherwise none until the person chooses. */
export function fileTypeOf(name: string): 'msi' | 'exe' | null {
  const lower = name.toLowerCase();
  if (lower.endsWith('.msi')) return 'msi';
  if (lower.endsWith('.exe')) return 'exe';
  return null;
}
