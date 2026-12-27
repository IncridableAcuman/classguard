import { useEffect, useState, type FormEvent } from 'react';
import { ApiError, describeError } from '../api/client';
import { api } from '../api/endpoints';
import type { Device } from '../api/types';
import { bellSettings, changeBellSettings, type BellDevice, type BellSettings, type BellSound } from '../api/smartBell';
import { useAuth } from '../auth/AuthContext';
import { ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { useLoad } from '../components/useLoad';
import { FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Checkbox } from '../components/ui/checkbox';
import { Input } from '../components/ui/input';
import { NativeSelect } from '../components/ui/native-select';
import { PageHeader } from '../components/ui/page-header';
import { dateTime } from '../format';
import { L, t } from '../i18n';

const SOUNDS: { value: BellSound; label: string }[] = [
  { value: 'chime', label: L('Chime (three notes)') },
  { value: 'bell', label: L('School bell') },
  { value: 'beep', label: L('Three short beeps') },
];
const WARNINGS = [0, 1, 2, 3, 5, 10, 15];

/**
 * Smart Bell of the AI Smart Classroom (D-275): the chosen computers ring at the start and end of the lessons of
 * their room's timetable, with an optional warning before the end. The computers play the sound themselves.
 */
export function SmartBellPage() {
  const { can } = useAuth();
  const manage = can('policy.manage');
  const load = useLoad((signal) => bellSettings(signal), []);
  return (
    <section aria-labelledby="bell-title">
      <PageHeader>
        <div>
          <h1 id="bell-title">{t('Smart bell')}</h1>
          <p className="text-muted-foreground">
            {t('Chosen computers ring at the start and end of each lesson of their room’s timetable. A teacher’s computer or a corridor computer with speakers works well.')}
          </p>
        </div>
      </PageHeader>
      {load.loading && !load.data ? (
        <Loading label={t('Loading the bell')} />
      ) : load.error ? (
        <ErrorState message={describeError(load.error)} onRetry={load.reload} />
      ) : load.data ? (
        <BellForm settings={load.data} manage={manage} onSaved={load.replace} />
      ) : null}
    </section>
  );
}

function BellForm({ settings, manage, onSaved }: { settings: BellSettings; manage: boolean; onSaved: (s: BellSettings) => void }) {
  const toast = useToast();
  const [enabled, setEnabled] = useState(settings.enabled);
  const [atStart, setAtStart] = useState(settings.atStart);
  const [atEnd, setAtEnd] = useState(settings.atEnd);
  const [warning, setWarning] = useState(settings.warningMinutes);
  const [sound, setSound] = useState<BellSound>(settings.sound);
  const [devices, setDevices] = useState<BellDevice[]>(settings.devices);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    setEnabled(settings.enabled);
    setAtStart(settings.atStart);
    setAtEnd(settings.atEnd);
    setWarning(settings.warningMinutes);
    setSound(settings.sound);
    setDevices(settings.devices);
  }, [settings]);

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      onSaved(await changeBellSettings({ enabled, atStart, atEnd, warningMinutes: warning, sound,
        deviceIds: devices.map((d) => d.id), revision: settings.revision }));
      toast('success', t('Bell saved. The computers take it with their next rules.'));
    } catch (failure) {
      setError(failure instanceof ApiError && failure.code === 'old_revision'
        ? t('Someone else changed the bell. Reload the page.')
        : failure instanceof ApiError && failure.status === 403
          ? t('Only an administrator of the whole organization can change the bell.')
          : failure instanceof ApiError && failure.field?.startsWith('deviceIds')
            ? t('One of the computers no longer exists. Remove it and save again.')
            : describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  const off = !manage || busy;
  return (
    <form onSubmit={onSubmit} className="mt-5 flex flex-col gap-5">
      <Card className="flex flex-col gap-3" aria-label={t('When to ring')}>
        <label className="flex items-center gap-2 text-sm font-medium">
          <Checkbox checked={enabled} disabled={off} onChange={(e) => setEnabled(e.target.checked)} />
          {t('Ring the bell by the timetable')}
        </label>
        <label className="flex items-center gap-2 text-sm">
          <Checkbox checked={atStart} disabled={off} onChange={(e) => setAtStart(e.target.checked)} />
          {t('At the start of each lesson')}
        </label>
        <label className="flex items-center gap-2 text-sm">
          <Checkbox checked={atEnd} disabled={off} onChange={(e) => setAtEnd(e.target.checked)} />
          {t('At the end of each lesson')}
        </label>
        <div className="flex flex-wrap gap-4">
          <label className="flex flex-col gap-1.5 text-sm font-medium">
            {t('Warning before the end')}
            <NativeSelect value={String(warning)} disabled={off} onChange={(e) => setWarning(Number(e.target.value))}>
              {WARNINGS.map((w) => (
                <option key={w} value={w}>{w === 0 ? t('No warning') : t('{count} min before', { count: w })}</option>
              ))}
            </NativeSelect>
          </label>
          <label className="flex flex-col gap-1.5 text-sm font-medium">
            {t('Sound')}
            <NativeSelect value={sound} disabled={off} onChange={(e) => setSound(e.target.value as BellSound)}>
              {SOUNDS.map((s) => <option key={s.value} value={s.value}>{t(s.label)}</option>)}
            </NativeSelect>
          </label>
        </div>
        <p className="text-muted-foreground text-sm">
          {t('When one lesson ends as the next begins, only the start rings. Times come from each room’s timetable, in the organization’s time zone.')}
        </p>
      </Card>
      <Card className="flex flex-col gap-3" aria-label={t('Computers that ring')}>
        <h2 className="font-semibold">{t('Computers that ring')}</h2>
        {devices.length === 0 ? (
          <p className="text-muted-foreground text-sm" data-testid="bell-no-devices">{t('No computer rings yet. Add one below.')}</p>
        ) : (
          <ul className="flex flex-col gap-1" data-testid="bell-devices">
            {devices.map((d) => (
              <li key={d.id} className="flex items-center justify-between gap-2 text-sm">
                <span>
                  <strong>{d.name}</strong>{' · '}
                  {d.roomName ?? <span className="text-destructive">{t('not in a room, so it has no timetable')}</span>}
                </span>
                {manage && (
                  <Button type="button" size="sm" variant="outline" disabled={busy}
                    aria-label={t('Remove {name}', { name: d.name })}
                    onClick={() => setDevices(devices.filter((x) => x.id !== d.id))}>
                    {t('Remove')}
                  </Button>
                )}
              </li>
            ))}
          </ul>
        )}
        {manage && <AddDevice chosen={devices} disabled={busy}
          onAdd={(d) => setDevices([...devices, { id: d.id, name: d.name, roomId: d.room?.id ?? null, roomName: d.room?.name ?? null }])} />}
      </Card>
      {settings.changedAt && (
        <p className="text-muted-foreground text-xs">
          {t('Changed {time} by {name}', { time: dateTime(settings.changedAt), name: settings.changedByName ?? '—' })}
        </p>
      )}
      {error && <FormError>{error}</FormError>}
      {manage && <div><Button type="submit" disabled={busy}>{t('Save')}</Button></div>}
    </form>
  );
}

function AddDevice({ chosen, disabled, onAdd }: { chosen: BellDevice[]; disabled: boolean; onAdd: (d: Device) => void }) {
  const [search, setSearch] = useState('');
  const [found, setFound] = useState<Device[] | null>(null);
  const [problem, setProblem] = useState<string | null>(null);

  async function find() {
    setProblem(null);
    try {
      setFound((await api.devices({ search: search.trim() || undefined })).items);
    } catch (failure) {
      setProblem(describeError(failure));
    }
  }

  const left = (found ?? []).filter((d) => !chosen.some((c) => c.id === d.id));
  return (
    <div className="flex flex-col gap-2">
      <div className="flex gap-2">
        <Input aria-label={t('Find a computer')} placeholder={t('Computer name')} value={search}
          onChange={(e) => setSearch(e.target.value)}
          onKeyDown={(e) => { if (e.key === 'Enter') { e.preventDefault(); void find(); } }} />
        <Button type="button" variant="outline" disabled={disabled} onClick={() => void find()}>{t('Find')}</Button>
      </div>
      {problem && <FormError>{problem}</FormError>}
      {found && (left.length === 0 ? (
        <p className="text-muted-foreground text-sm">{t('No other computer matches.')}</p>
      ) : (
        <ul className="flex flex-col gap-1" data-testid="bell-found">
          {left.slice(0, 20).map((d) => (
            <li key={d.id} className="flex items-center justify-between gap-2 text-sm">
              <span>{d.name}{d.room ? ` · ${d.room.name}` : ''}</span>
              <Button type="button" size="sm" variant="outline" disabled={disabled}
                aria-label={t('Add {name}', { name: d.name })} onClick={() => onAdd(d)}>{t('Add')}</Button>
            </li>
          ))}
        </ul>
      ))}
    </div>
  );
}
