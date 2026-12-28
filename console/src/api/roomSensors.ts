import { request } from './client';

/** Room-device API of the AI Smart Classroom (D-277): sensors send only numbers; no video, faces or names (D-276). */
export type SensorKind = 'people_counter' | 'environment' | 'camera' | 'gateway';
export interface RoomSensor {
  id: string;
  roomId: string;
  roomName: string;
  name: string;
  kind: SensorKind;
  prefix: string;
  createdAt: string;
  createdByName: string;
  lastSeenAt: string | null;
  revokedAt: string | null;
}
export type RoomWarningKind = 'safety_event' | 'over_capacity' | 'co2_high' | 'temperature_low' | 'temperature_high'
  | 'humidity_low' | 'humidity_high';
export interface RoomCondition {
  roomId: string;
  roomName: string;
  branchId: string;
  branchName: string;
  capacity: number | null;
  people: number | null;
  occupancy: number | null;
  peopleAt: string | null;
  entriesToday: number;
  exitsToday: number;
  temperature: number | null;
  humidity: number | null;
  co2: number | null;
  light: number | null;
  environmentAt: string | null;
  warnings: { kind: RoomWarningKind; level: 'warning' | 'critical' }[];
  events: { kind: 'fall' | 'unusual'; at: string }[];
  sensors: number;
  lastSeenAt: string | null;
}
export interface RoomLimits {
  co2Warning: number;
  co2Critical: number;
  temperatureMin: number;
  temperatureMax: number;
  humidityMin: number;
  humidityMax: number;
  revision: number;
  changedAt: string | null;
  changedByName: string | null;
}
/** A room alert opened by the alert job (map 22.3, 22.5, D-283); e-mailed and sent to webhooks. */
export interface RoomAlert {
  id: string;
  roomId: string;
  roomName: string;
  branchName: string;
  kind: RoomWarningKind;
  level: 'warning' | 'critical';
  openedAt: string;
  seenAt: string;
  closedAt: string | null;
}
/** Entries and exits per day and room (map 22.4). */
export interface RoomCounts {
  from: string;
  to: string;
  byDay: { day: string; entries: number; exits: number }[];
  byRoom: { roomId: string; roomName: string; branchName: string; entries: number; exits: number }[];
}
export type RoomLimitsChange = Omit<RoomLimits, 'changedAt' | 'changedByName'>;

export const roomSensorApi = {
  sensors: (signal?: AbortSignal) => request<{ items: RoomSensor[] }>('/api/v1/room-sensors', { signal }),
  create: (roomId: string, name: string, kind: SensorKind) =>
    request<RoomSensor & { key: string }>('/api/v1/room-sensors', { method: 'POST', body: { roomId, name, kind } }),
  revoke: (id: string) => request<void>(`/api/v1/room-sensors/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  conditions: (signal?: AbortSignal) =>
    request<{ items: RoomCondition[]; limits: RoomLimits }>('/api/v1/room-conditions', { signal }),
  counts: (days: number, roomId: string | null, signal?: AbortSignal) =>
    request<RoomCounts>(`/api/v1/room-counts?days=${days}${roomId ? `&roomId=${encodeURIComponent(roomId)}` : ''}`, { signal }),
  alerts: (state: 'open' | 'closed', signal?: AbortSignal) =>
    request<{ items: RoomAlert[] }>(`/api/v1/room-alerts?state=${state}`, { signal }),
  changeLimits: (limits: RoomLimitsChange) =>
    request<RoomLimits>('/api/v1/room-alert-limits', { method: 'PUT', body: limits }),
  capacity: (roomId: string, capacity: number | null) =>
    request<void>(`/api/v1/room-conditions/${encodeURIComponent(roomId)}/capacity`, { method: 'PUT', body: { capacity } }),
};
