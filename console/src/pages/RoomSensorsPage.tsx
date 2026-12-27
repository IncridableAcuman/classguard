import { useState, type FormEvent } from 'react';
import { ApiError, describeError } from '../api/client';
import { api } from '../api/endpoints';
import { roomSensorApi, type RoomSensor, type SensorKind } from '../api/roomSensors';
import { useAuth } from '../auth/AuthContext';
import { Dialog } from '../components/Dialog';
import { ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { useLoad } from '../components/useLoad';
import { FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { NativeSelect } from '../components/ui/native-select';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { dateTime } from '../format';
import { L, t } from '../i18n';

export const KIND_TEXT: Record<SensorKind, string> = {
  people_counter: L('People counter'),
  environment: L('Environment sensor'),
  camera: L('Camera with its own counting'),
  gateway: L('Gateway'),
};
const KIND_SENDS: Record<SensorKind, string> = {
  people_counter: L('people now, entries and exits'),
  environment: L('temperature, humidity, CO2 and light'),
  camera: L('people now, entries and exits, safety events'),
  gateway: L('all values of the room'),
};

/**
 * Room devices of the AI Smart Classroom (D-277): each gets its own key, shown once, to send readings to
 * PUT /room-devices/v1/readings. Revoking a key stops the device at once.
 */
export function RoomSensorsPage() {
  const { can } = useAuth();
  const manage = can('device.manage');
  const toast = useToast();
  const list = useLoad((signal) => roomSensorApi.sensors(signal), []);
  const [adding, setAdding] = useState(false);
  const [created, setCreated] = useState<(RoomSensor & { key: string }) | null>(null);

  async function revoke(s: RoomSensor) {
    try {
      await roomSensorApi.revoke(s.id);
      toast('success', t('Key of {name} revoked. The device can no longer send readings.', { name: s.name }));
      list.reload();
    } catch (failure) {
      toast('error', describeError(failure));
    }
  }

  return (
    <section aria-labelledby="sensors-title">
      <PageHeader>
        <div>
          <h1 id="sensors-title">{t('Room devices')}</h1>
          <p className="text-muted-foreground">
            {t('People counters, environment sensors and cameras that count on their own. Each device sends only numbers with its own key; there is no way to send a picture, video, face or name.')}
          </p>
        </div>
        {manage && <Button onClick={() => setAdding(true)}>{t('Add device')}</Button>}
      </PageHeader>
      {list.loading && !list.data ? (
        <Loading label={t('Loading the devices')} />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : list.data && list.data.items.length === 0 ? (
        <p className="mt-5 text-muted-foreground" data-testid="sensors-none">{t('No room device yet.')}</p>
      ) : list.data ? (
        <Table className="mt-5">
          <TableHeader>
            <TableRow>
              <TableHead scope="col">{t('Device')}</TableHead>
              <TableHead scope="col">{t('Room')}</TableHead>
              <TableHead scope="col">{t('Kind')}</TableHead>
              <TableHead scope="col">{t('Key')}</TableHead>
              <TableHead scope="col">{t('Last reading')}</TableHead>
              {manage && <TableHead scope="col"><span className="sr-only">{t('Actions')}</span></TableHead>}
            </TableRow>
          </TableHeader>
          <TableBody>
            {list.data.items.map((s) => (
              <TableRow key={s.id}>
                <TableCell>{s.name}</TableCell>
                <TableCell>{s.roomName}</TableCell>
                <TableCell>{t(KIND_TEXT[s.kind])}</TableCell>
                <TableCell><code>{s.prefix}…</code>{s.revokedAt && <> <Badge variant="neutral">{t('Revoked')}</Badge></>}</TableCell>
                <TableCell>{s.lastSeenAt ? dateTime(s.lastSeenAt) : t('Never')}</TableCell>
                {manage && (
                  <TableCell>
                    {!s.revokedAt && (
                      <Button size="sm" variant="outline" onClick={() => void revoke(s)}
                        aria-label={t('Revoke the key of {name}', { name: s.name })}>{t('Revoke')}</Button>
                    )}
                  </TableCell>
                )}
              </TableRow>
            ))}
          </TableBody>
        </Table>
      ) : null}
      {adding && <AddDialog onClose={() => setAdding(false)}
        onCreated={(s) => { setAdding(false); setCreated(s); list.reload(); }} />}
      {created && <KeyDialog sensor={created} onClose={() => setCreated(null)} />}
    </section>
  );
}

function AddDialog({ onClose, onCreated }: { onClose: () => void; onCreated: (s: RoomSensor & { key: string }) => void }) {
  const branches = useLoad((signal) => api.branches(signal), []);
  const [roomId, setRoomId] = useState('');
  const [name, setName] = useState('');
  const [kind, setKind] = useState<SensorKind>('people_counter');
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    if (!roomId) {
      setProblem(t('Choose the room.'));
      return;
    }
    setBusy(true);
    setProblem(null);
    try {
      onCreated(await roomSensorApi.create(roomId, name, kind));
    } catch (failure) {
      setProblem(failure instanceof ApiError && failure.field === 'name' ? t('Give the device a name of up to 100 characters.')
        : failure instanceof ApiError && failure.code === 'too_many' ? t('An organization can have at most 500 active room devices.')
          : describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog title={t('Add a room device')} onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate className="flex flex-col gap-3">
        <Field>
          <span>{t('Room')}</span>
          <NativeSelect value={roomId} onChange={(e) => setRoomId(e.target.value)}>
            <option value="">{t('Choose…')}</option>
            {(branches.data?.items ?? []).map((b) => (
              <optgroup key={b.id} label={b.name}>
                {b.rooms.map((r) => <option key={r.id} value={r.id}>{r.name}</option>)}
              </optgroup>
            ))}
          </NativeSelect>
        </Field>
        <Field>
          <span>{t('Name')}</span>
          <Input value={name} onChange={(e) => setName(e.target.value)} placeholder={t('For example: door counter')} />
        </Field>
        <Field>
          <span>{t('Kind')}</span>
          <NativeSelect value={kind} onChange={(e) => setKind(e.target.value as SensorKind)}>
            {(Object.keys(KIND_TEXT) as SensorKind[]).map((k) => <option key={k} value={k}>{t(KIND_TEXT[k])}</option>)}
          </NativeSelect>
        </Field>
        <p className="text-muted-foreground text-sm">{t('This kind sends: {values}.', { values: t(KIND_SENDS[kind]) })}</p>
        {problem && <FormError>{problem}</FormError>}
        <div className="mt-4 flex justify-end gap-2">
          <Button variant="outline" onClick={onClose} disabled={busy}>{t('Cancel')}</Button>
          <Button type="submit" disabled={busy}>{t('Add')}</Button>
        </div>
      </form>
    </Dialog>
  );
}

function KeyDialog({ sensor, onClose }: { sensor: RoomSensor & { key: string }; onClose: () => void }) {
  const example = `curl -X PUT https://<server>/room-devices/v1/readings -H "Authorization: Bearer ${sensor.key}" -H "Content-Type: application/json" -d '{"people": 24, "entries": 3, "exits": 1}'`;
  return (
    <Dialog title={t('Key of {name}', { name: sensor.name })} onClose={onClose} size="lg">
      <p className="text-sm">{t('Copy the key into the device or its gateway now. It is shown only once; ClassGuard keeps only a fingerprint of it.')}</p>
      <pre className="mt-3 overflow-x-auto rounded bg-muted p-3 text-sm" data-testid="sensor-key">{sensor.key}</pre>
      <p className="text-muted-foreground mt-3 text-sm">{t('The device sends its readings like this:')}</p>
      <pre className="mt-1 overflow-x-auto rounded bg-muted p-3 text-xs">{example}</pre>
      <div className="mt-4 flex justify-end"><Button onClick={onClose}>{t('Done')}</Button></div>
    </Dialog>
  );
}
