import { useState } from 'react';
import { Link } from 'react-router';
import { describeError } from '../api/client';
import { roomSensorApi, type RoomCondition, type RoomLimits, type RoomWarningKind } from '../api/roomSensors';
import { useAuth } from '../auth/AuthContext';
import { ErrorState, Loading } from '../components/States';
import { useEvery } from '../components/useEvery';
import { useLoad } from '../components/useLoad';
import { useToast } from '../components/Toasts';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Input } from '../components/ui/input';
import { PageHeader } from '../components/ui/page-header';
import { dateTime } from '../format';
import { L, locale, t } from '../i18n';

export const WARNING_TEXT: Record<RoomWarningKind, string> = {
  safety_event: L('Safety event in the last 24 hours'),
  over_capacity: L('More people than the room is meant for'),
  co2_high: L('CO2 above the limit, air the room'),
  temperature_low: L('Too cold'),
  temperature_high: L('Too warm'),
  humidity_low: L('Air too dry'),
  humidity_high: L('Air too humid'),
};
const EVENT_TEXT = { fall: L('Fall detected'), unusual: L('Unusual event detected') };

function num(v: number, digits = 0): string {
  return v.toLocaleString(locale(), { maximumFractionDigits: digits });
}

/**
 * AI Smart Classroom overview (D-277, D-276): per room what its devices report: people now and the occupancy share,
 * entries and exits today, temperature, humidity, CO2, light, and warnings. Rooms, never people: no picture, face or
 * name exists anywhere in ClassGuard.
 */
export function SmartClassroomPage() {
  const { can } = useAuth();
  const load = useLoad((signal) => roomSensorApi.conditions(signal), []);
  useEvery(60_000, load.reload);
  const data = load.data;
  return (
    <section aria-labelledby="classroom-title">
      <PageHeader>
        <div>
          <h1 id="classroom-title">{t('Rooms now')}</h1>
          <p className="text-muted-foreground">
            {t('What the room devices report: people, occupancy, entries and exits, temperature, humidity, CO2 and light. Devices send only numbers; no video, picture, face or name reaches ClassGuard.')}
          </p>
        </div>
        <Button variant="outline" asChild><Link to="/room-sensors">{t('Room devices')}</Link></Button>
      </PageHeader>
      {load.loading && !data ? (
        <Loading label={t('Loading the rooms')} />
      ) : load.error ? (
        <ErrorState message={describeError(load.error)} onRetry={load.reload} />
      ) : data && data.items.length === 0 ? (
        <Card className="mt-5" data-testid="rooms-none">
          <p>{t('No room has a device yet. Add a people counter, an environment sensor or a camera with its own counting on the Room devices page.')}</p>
        </Card>
      ) : data ? (
        <div className="mt-5 grid gap-4 md:grid-cols-2 xl:grid-cols-3">
          {data.items.map((c) => (
            <RoomCard key={c.roomId} room={c} limits={data.limits} manage={can('device.manage')} onChanged={load.reload} />
          ))}
        </div>
      ) : null}
    </section>
  );
}

function RoomCard({ room, limits, manage, onChanged }: { room: RoomCondition; limits: RoomLimits; manage: boolean; onChanged: () => void }) {
  const critical = room.warnings.some((w) => w.level === 'critical');
  return (
    <Card as="section" aria-label={t('Room {name}', { name: room.roomName })} data-testid={`room-${room.roomId}`}
      className={critical ? 'ring-2 ring-destructive' : undefined}>
      <div className="flex items-start justify-between gap-2">
        <div>
          <h2 className="font-semibold">{room.roomName}</h2>
          <p className="text-muted-foreground text-xs">{room.branchName}</p>
        </div>
        {room.warnings.length === 0
          ? <Badge variant="success">{t('All normal')}</Badge>
          : <Badge variant={critical ? 'danger' : 'warning'}>{t('{count} warnings', { count: room.warnings.length })}</Badge>}
      </div>
      {room.warnings.length > 0 && (
        <ul className="mt-2 text-sm" data-testid="room-warnings">
          {room.warnings.map((w) => (
            <li key={w.kind} className={w.level === 'critical' ? 'text-destructive font-medium' : undefined}>{t(WARNING_TEXT[w.kind])}</li>
          ))}
        </ul>
      )}
      {room.events.length > 0 && (
        <ul className="mt-1 text-sm" data-testid="room-events">
          {room.events.slice(0, 3).map((e) => <li key={e.at + e.kind}>{t(EVENT_TEXT[e.kind])} · {dateTime(e.at)}</li>)}
        </ul>
      )}
      <dl className="details mt-3 text-sm" data-testid="room-values">
        <dt>{t('People now')}</dt>
        <dd>
          {room.people === null ? '—' : room.capacity === null
            ? num(room.people)
            : t('{people} of {capacity} ({share} %)', { people: num(room.people), capacity: num(room.capacity), share: room.occupancy ?? 0 })}
        </dd>
        <dt>{t('Entries and exits today')}</dt>
        <dd>{t('{entries} in, {exits} out', { entries: num(room.entriesToday), exits: num(room.exitsToday) })}</dd>
        <dt>{t('Temperature')}</dt>
        <dd>{room.temperature === null ? '—' : t('{value} °C', { value: num(room.temperature, 1) })}</dd>
        <dt>{t('Humidity')}</dt>
        <dd>{room.humidity === null ? '—' : `${num(room.humidity, 1)} %`}</dd>
        <dt>{t('CO2')}</dt>
        <dd>{room.co2 === null ? '—' : t('{value} ppm (limit {limit})', { value: num(room.co2), limit: num(limits.co2Warning) })}</dd>
        <dt>{t('Light')}</dt>
        <dd>{room.light === null ? '—' : t('{value} lux', { value: num(room.light) })}</dd>
      </dl>
      <p className="text-muted-foreground mt-2 text-xs">
        {room.lastSeenAt ? t('Last reading {time}', { time: dateTime(room.lastSeenAt) }) : t('No reading yet')}
        {' · '}{t('{count} devices', { count: room.sensors })}
      </p>
      {manage && <CapacityEditor room={room} onChanged={onChanged} />}
    </Card>
  );
}

function CapacityEditor({ room, onChanged }: { room: RoomCondition; onChanged: () => void }) {
  const toast = useToast();
  const [open, setOpen] = useState(false);
  const [value, setValue] = useState(room.capacity === null ? '' : String(room.capacity));
  const [busy, setBusy] = useState(false);
  if (!open) {
    return (
      <Button size="sm" variant="outline" className="mt-2" onClick={() => setOpen(true)}
        aria-label={t('Set the capacity of {name}', { name: room.roomName })}>
        {t('Capacity')}
      </Button>
    );
  }
  async function save() {
    const n = value.trim() === '' ? null : Number(value);
    if (n !== null && (!Number.isInteger(n) || n < 1 || n > 2000)) {
      toast('error', t('Capacity is a whole number from 1 to 2000, or empty.'));
      return;
    }
    setBusy(true);
    try {
      await roomSensorApi.capacity(room.roomId, n);
      setOpen(false);
      onChanged();
    } catch (failure) {
      toast('error', describeError(failure));
    } finally {
      setBusy(false);
    }
  }
  return (
    <div className="mt-2 flex items-end gap-2">
      <label className="flex flex-col gap-1 text-sm">
        {t('People the room is meant for')}
        <Input inputMode="numeric" value={value} onChange={(e) => setValue(e.target.value)} className="w-28" />
      </label>
      <Button size="sm" disabled={busy} onClick={() => void save()}>{t('Save')}</Button>
      <Button size="sm" variant="outline" disabled={busy} onClick={() => setOpen(false)}>{t('Cancel')}</Button>
    </div>
  );
}
