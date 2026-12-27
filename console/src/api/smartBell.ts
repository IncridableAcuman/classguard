import { request } from './client';

/** Smart Bell of the AI Smart Classroom (D-275); revision 0 while never changed. */
export type BellSound = 'chime' | 'bell' | 'beep';
export interface BellDevice {
  id: string;
  name: string;
  roomId: string | null;
  roomName: string | null;
}
export interface BellSettings {
  enabled: boolean;
  atStart: boolean;
  atEnd: boolean;
  warningMinutes: number;
  sound: BellSound;
  devices: BellDevice[];
  revision: number;
  changedAt: string | null;
  changedByName: string | null;
}
export interface BellChange {
  enabled: boolean;
  atStart: boolean;
  atEnd: boolean;
  warningMinutes: number;
  sound: BellSound;
  deviceIds: string[];
  revision: number;
}

export const bellSettings = (signal?: AbortSignal) => request<BellSettings>('/api/v1/bell-settings', { signal });

export const changeBellSettings = (change: BellChange) =>
  request<BellSettings>('/api/v1/bell-settings', { method: 'PUT', body: change });
