import { request } from './client';

/** Map 6.15 (D-267): the one-time code that allows removing the agent from one computer. */
export interface RemovalCodeState {
  open: boolean;
  expiresAt: string | null;
  createdAt: string | null;
  createdByName: string | null;
}

export interface CreatedRemovalCode {
  code: string;
  expiresAt: string;
}

const path = (deviceId: string) => `/api/v1/devices/${encodeURIComponent(deviceId)}/removal-code`;

export const removalCodeApi = {
  state: (deviceId: string, signal?: AbortSignal) => request<RemovalCodeState>(path(deviceId), { signal }),
  create: (deviceId: string) => request<CreatedRemovalCode>(path(deviceId), { method: 'POST' }),
  cancel: (deviceId: string) => request<void>(path(deviceId), { method: 'DELETE' }),
};

/** The commands that remove the agent with the code. */
export function removalCommands(code: string): { windows: string; linux: string } {
  return {
    windows: `msiexec /x ClassGuardAgent.msi /qn REMOVALCODE=${code}`,
    linux: `sudo CLASSGUARD_REMOVAL_CODE=${code} apt remove classguard-agent`,
  };
}
