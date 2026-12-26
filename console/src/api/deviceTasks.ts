import { request } from './client';

/**
 * Remote actions on devices (map section 11, D-200, D-201): typed tasks the agent fetches and runs once. Kept apart
 * from endpoints.ts so this screen changes alone.
 */

export type TaskKind = 'lock' | 'restart' | 'shutdown' | 'sign_out' | 'diagnose' | 'command';
export type RoomTaskKind = 'lock' | 'restart' | 'shutdown' | 'sign_out';
export type TaskState = 'waiting' | 'delivered' | 'succeeded' | 'failed' | 'cancelled' | 'expired';

export interface DeviceTask {
  id: string;
  deviceId: string;
  batchId: string | null;
  kind: TaskKind;
  command: string | null;
  state: TaskState;
  createdAt: string;
  createdBy: string;
  expiresAt: string;
  deliveredAt: string | null;
  finishedAt: string | null;
  message: string | null;
  output: string | null;
}

export const tasksApi = {
  list: (deviceId: string, signal?: AbortSignal) =>
    request<{ items: DeviceTask[]; catalog: string[] }>(`/api/v1/devices/${encodeURIComponent(deviceId)}/tasks`, {
      signal,
    }),
  create: (deviceId: string, kind: TaskKind, command?: string) =>
    request<DeviceTask>(`/api/v1/devices/${encodeURIComponent(deviceId)}/tasks`, {
      method: 'POST',
      body: command ? { kind, command } : { kind },
    }),
  createForRoom: (roomId: string, kind: RoomTaskKind) =>
    request<{ items: DeviceTask[]; skipped: number }>(`/api/v1/rooms/${encodeURIComponent(roomId)}/tasks`, {
      method: 'POST',
      body: { kind },
    }),
  cancel: (taskId: string) =>
    request<DeviceTask>(`/api/v1/device-tasks/${encodeURIComponent(taskId)}/cancel`, { method: 'POST' }),
};

/** Labels of the kinds and catalog commands. */
export const KIND_LABEL: Record<TaskKind, string> = {
  lock: 'Lock',
  restart: 'Restart',
  shutdown: 'Shut down',
  sign_out: 'Sign out',
  diagnose: 'Diagnose',
  command: 'Command',
};

export const COMMAND_LABEL: Record<string, string> = {
  network_config: 'Network configuration',
  route_table: 'Route table',
  server_connection: 'Connection to the server',
  disk_space: 'Disk space',
  running_services: 'Running services',
  flush_dns: 'Clear the DNS cache',
};

/** What the person confirms for each action. */
export const KIND_CONSEQUENCE: Record<TaskKind, string> = {
  lock: 'The screen locks. Open programs keep running; the user signs in again to continue.',
  restart: 'The user sees a warning and the computer restarts 60 seconds later. Unsaved work may be lost.',
  shutdown: 'The user sees a warning and the computer shuts down 60 seconds later. Unsaved work may be lost.',
  sign_out: 'The signed-in user is signed out at once. Unsaved work is lost.',
  diagnose: 'Read-only checks: network addresses, the connection to the server and the disks. Nothing changes.',
  command: 'A fixed read-only command of the catalog. No free command or script can be run.',
};
