import { useEffect, useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { ApiError, describeError } from '../api/client';
import { roomSensorApi, type RoomAlert, type RoomCondition, type RoomCounts, type RoomLimits, type RoomWarningKind } from '../api/roomSensors';
import { LineChart } from '../components/LineChart';
import { NativeSelect } from '../components/ui/native-select';
import { useAuth } from '../auth/AuthContext';
import { ErrorState, Loading } from '../components/States';
import { useEvery } from '../components/useEvery';
import { useLoad } from '../components/useLoad';
import { useToast } from '../components/Toasts';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { FormError } from '../components/ui/alert';
import { Card } from '../components/ui/card';
import { Input } from '../components/ui/input';
import { PageHeader } from '../components/ui/page-header';
import { dateTime } from '../format';
import { L, locale, t, tc } from '../i18n';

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
        <>
          <RoomAlertsSection />
          <div className="mt-5 grid gap-4 md:grid-cols-2 xl:grid-cols-3">
            {data.items.map((c) => (
              <RoomCard key={c.roomId} room={c} limits={data.limits} manage={can('device.manage')} onChanged={load.reload} />
            ))}
          </div>
        </>
      ) : null}
      {data && data.items.length > 0 && <CountsSection rooms={data.items} />}
      {data && <LimitsSection limits={data.limits} manage={can('device.manage')} onSaved={load.reload} />}
    </section>
  );
}

/**
 * Room alerts (map 22.3, 22.5, D-283): the alert job opens one per room and kind while its warning holds and closes
 * it when it ends; new ones are e-mailed to users with alert e-mails on and sent to webhooks.
 */
function RoomAlertsSection() {
  const [state, setState] = useState<'open' | 'closed'>('open');
  const load = useLoad((signal) => roomSensorApi.alerts(state, signal), [state]);
  useEvery(60_000, load.reload);
  const items: RoomAlert[] = load.data?.items ?? [];
  return (
    <Card as="section" className="mt-5" aria-labelledby="room-alerts-title" data-testid="room-alerts">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 id="room-alerts-title" className="font-semibold">{t('Room alerts')}</h2>
        <div className="flex gap-2" role="group" aria-label={t('Which alerts')}>
          <Button size="sm" variant={state === 'open' ? 'default' : 'outline'} aria-pressed={state === 'open'} onClick={() => setState('open')}>{t('Open')}</Button>
          <Button size="sm" variant={state === 'closed' ? 'default' : 'outline'} aria-pressed={state === 'closed'} onClick={() => setState('closed')}>{t('Closed in 7 days')}</Button>
        </div>
      </div>
      <p className="text-muted-foreground mt-1 text-sm">
        {t('Checked every minute. New alerts are e-mailed to users who turned alert e-mails on (Alerts page) and sent to webhooks that ask for room alerts.')}
      </p>
      {load.loading && !load.data ? (
        <Loading label={t('Loading room alerts')} />
      ) : load.error ? (
        <ErrorState message={describeError(load.error)} onRetry={load.reload} />
      ) : items.length === 0 ? (
        <p className="mt-2 text-sm" data-testid="room-alerts-none">{state === 'open' ? t('No open room alert.') : t('No room alert closed in the last 7 days.')}</p>
      ) : (
        <ul className="mt-2 flex flex-col gap-1 text-sm">
          {items.map((a) => (
            <li key={a.id} className={a.level === 'critical' && !a.closedAt ? 'text-destructive font-medium' : undefined}>
              <Badge variant={a.level === 'critical' ? 'danger' : 'warning'}>{a.level === 'critical' ? t('Critical') : t('Warning')}</Badge>{' '}
              <strong>{a.roomName}</strong> ({a.branchName}): {t(WARNING_TEXT[a.kind])}
              {' · '}{t('since {time}', { time: dateTime(a.openedAt) })}
              {a.closedAt && <>{' · '}{tc('roomAlert', 'closed {time}', { time: dateTime(a.closedAt) })}</>}
            </li>
          ))}
        </ul>
      )}
    </Card>
  );
}

type DayCount = RoomCounts['byDay'][number];

/** Entries and exits per day for 7, 30 or 90 days, all rooms or one (map 22.4); the report "Entries and exits" too. */
function CountsSection({ rooms }: { rooms: RoomCondition[] }) {
  const [days, setDays] = useState(30);
  const [room, setRoom] = useState('');
  const load = useLoad((signal) => roomSensorApi.counts(days, room || null, signal), [days, room]);
  const at = (p: DayCount) => Date.parse(`${p.day}T00:00:00Z`);
  const dayLabel = (p: DayCount) => new Date(at(p)).toLocaleDateString(locale(), { day: 'numeric', month: 'short', timeZone: 'UTC' });
  const c = load.data;
  const total = c ? c.byDay.reduce((n, d) => n + d.entries, 0) : 0;
  return (
    <Card as="section" className="mt-5" aria-labelledby="room-counts-title" data-testid="room-counts">
      <h2 id="room-counts-title" className="font-semibold">{t('Entries and exits')}</h2>
      <div className="mt-2 flex flex-wrap items-end gap-3">
        <div role="group" aria-label={t('Period')} className="flex gap-1">
          {[7, 30, 90].map((n) => (
            <Button key={n} size="sm" variant={n === days ? 'default' : 'outline'} aria-pressed={n === days} onClick={() => setDays(n)}>
              {t('{count} days', { count: n })}
            </Button>
          ))}
        </div>
        <label className="flex flex-col gap-1 text-sm">
          {t('Room')}
          <NativeSelect value={room} onChange={(e) => setRoom(e.target.value)}>
            <option value="">{t('All rooms')}</option>
            {rooms.map((r) => <option key={r.roomId} value={r.roomId}>{r.roomName} ({r.branchName})</option>)}
          </NativeSelect>
        </label>
      </div>
      {load.loading && !c ? (
        <Loading label={t('Loading entries and exits')} />
      ) : load.error ? (
        <ErrorState message={describeError(load.error)} onRetry={load.reload} />
      ) : c && total === 0 && c.byDay.every((d) => d.exits === 0) ? (
        <p className="mt-3 text-sm" data-testid="room-counts-none">{t('No entries or exits were counted in this period.')}</p>
      ) : c ? (
        <>
          <div className="mt-3">
            <LineChart title={t('Entries and exits per day')} points={c.byDay} at={at} label={dayLabel}
              format={(v) => num(Math.round(v))}
              series={[
                { name: t('Entries'), color: 'var(--series-1)', value: (p) => p.entries },
                { name: t('Exits'), color: 'var(--series-2)', value: (p) => p.exits },
              ]} />
          </div>
          {!room && c.byRoom.length > 1 && (
            <ul className="mt-3 text-sm" data-testid="room-counts-rooms">
              {c.byRoom.map((r) => (
                <li key={r.roomId}>{t('{room}: {entries} in, {exits} out', { room: r.roomName, entries: num(r.entries), exits: num(r.exits) })}</li>
              ))}
            </ul>
          )}
          <p className="text-muted-foreground mt-2 text-xs">{t('For any period as a file: Reports, "Entries and exits".')}</p>
        </>
      ) : null}
    </Card>
  );
}

const LIMIT_FIELDS = [
  ['co2Warning', L('CO2 warning above (ppm)')],
  ['co2Critical', L('CO2 critical above (ppm)')],
  ['temperatureMin', L('Lowest temperature (°C)')],
  ['temperatureMax', L('Highest temperature (°C)')],
  ['humidityMin', L('Lowest humidity (%)')],
  ['humidityMax', L('Highest humidity (%)')],
] as const;
type LimitField = (typeof LIMIT_FIELDS)[number][0];

function texts(limits: RoomLimits): Record<LimitField, string> {
  return Object.fromEntries(LIMIT_FIELDS.map(([k]) => [k, String(limits[k])])) as Record<LimitField, string>;
}

/** The organization's limits of a healthy room (D-283): changed by an administrator of the whole organization. */
function LimitsSection({ limits, manage, onSaved }: { limits: RoomLimits; manage: boolean; onSaved: () => void }) {
  const toast = useToast();
  const [values, setValues] = useState<Record<LimitField, string>>(() => texts(limits));
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => setValues(texts(limits)), [limits]);
  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    const numbers = Object.fromEntries(LIMIT_FIELDS.map(([k]) => [k, Number(values[k])])) as Record<LimitField, number>;
    if (LIMIT_FIELDS.some(([k]) => values[k].trim() === '' || !Number.isInteger(numbers[k]))) {
      setError(t('Every limit is a whole number.'));
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await roomSensorApi.changeLimits({ ...numbers, revision: limits.revision });
      toast('success', t('Limits saved. The next check uses them.'));
      onSaved();
    } catch (failure) {
      setError(failure instanceof ApiError && failure.code === 'old_revision'
        ? t('Someone else changed the limits. Reload the page.')
        : failure instanceof ApiError && failure.status === 403
          ? t('Only an administrator of the whole organization can change the limits.')
          : failure instanceof ApiError && failure.code === 'invalid_value'
            ? t('A limit is out of range, or a highest value is not above its lowest one.')
            : describeError(failure));
    } finally {
      setBusy(false);
    }
  }
  return (
    <Card as="section" className="mt-5" aria-labelledby="room-limits-title">
      <h2 id="room-limits-title" className="font-semibold">{t('Limits of a healthy room')}</h2>
      <p className="text-muted-foreground mt-1 text-sm">
        {limits.changedAt
          ? t('Changed {time} by {name}', { time: dateTime(limits.changedAt), name: limits.changedByName ?? '' })
          : t('The recommended values are in use.')}
      </p>
      <form onSubmit={onSubmit} className="mt-3 flex flex-col gap-3">
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {LIMIT_FIELDS.map(([k, label]) => (
            <label key={k} className="flex flex-col gap-1 text-sm">
              {t(label)}
              <Input inputMode="numeric" value={values[k]} disabled={!manage || busy}
                onChange={(e) => setValues({ ...values, [k]: e.target.value })} />
            </label>
          ))}
        </div>
        {error && <FormError>{error}</FormError>}
        {manage && <div><Button type="submit" disabled={busy}>{t('Save limits')}</Button></div>}
      </form>
    </Card>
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
