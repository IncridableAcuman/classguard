import { request } from './client';

/** AI IT operations, part 1 (D-278): computed on the server from the computers' own measurements. */
export type Severity = 'critical' | 'warning' | 'info';

export interface Finding {
  kind: string;
  severity: Severity;
  weight: number;
  values: Record<string, string | number>;
  fixes: string[];
  advice: string[];
}

export interface DeviceHealth {
  id: string;
  name: string;
  roomId: string | null;
  roomName: string | null;
  score: number;
  level: 'good' | 'fair' | 'poor';
  findings: Finding[];
}

export interface Cause {
  kind: string;
  severity: Severity;
  devices: number;
  of: number;
  examples: string[];
  deviceIds: string[];
  fixes: string[];
  advice: string[];
  /** D-281: the program or update a room cause is about; a single computer's finding values. */
  values?: Record<string, string | number>;
}

export interface Causes {
  scope: 'organization' | 'room' | 'device';
  id: string | null;
  name: string | null;
  devices: number;
  causes: Cause[];
  checked: string[];
  notCollected: string[];
}

export interface RoomCapacity {
  roomId: string;
  roomName: string;
  devices: number;
  measured: number;
  cpu30: number | null;
  memory30: number | null;
  memoryPressureShare: number | null;
  diskShortShare: number | null;
  cpuLimitInDays: number | null;
  seats: number | null;
  missingComputers: number | null;
  needs: string[];
}

export interface Answer {
  intent: 'causes' | 'health' | 'predictions' | 'anomalies' | 'capacity' | 'unknown';
  scope: 'organization' | 'room' | 'device';
  id: string | null;
  name: string | null;
  causes: Causes | null;
  devices: DeviceHealth[] | null;
  capacity: RoomCapacity[] | null;
}

export const insightsApi = {
  overview: (signal?: AbortSignal) =>
    request<{ devices: DeviceHealth[]; causes: Cause[] }>('/api/v1/insights', { signal }),
  capacity: (signal?: AbortSignal) => request<{ rooms: RoomCapacity[] }>('/api/v1/insights/capacity', { signal }),
  ask: (question: string) => request<Answer>('/api/v1/insights/ask', { method: 'POST', body: { question } }),
  fix: (fix: string, deviceIds: string[]) =>
    request<{ fix: string; created: number; skipped: number }>('/api/v1/insights/fixes',
      { method: 'POST', body: { fix, deviceIds } }),
};
