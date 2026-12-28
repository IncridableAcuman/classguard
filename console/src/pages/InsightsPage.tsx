import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { useAuth } from '../auth/AuthContext';
import { describeError } from '../api/client';
import { insightsApi, type Answer, type Cause, type DeviceHealth, type Finding, type RoomCapacity, type Severity } from '../api/insights';
import { Dialog } from '../components/Dialog';
import { ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { useLoad } from '../components/useLoad';
import { L, t } from '../i18n';
import { FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Input } from '../components/ui/input';
import { PageHeader } from '../components/ui/page-header';

/** One sentence per finding, filled with its values. */
const FINDING: Record<string, string> = {
  disk_failing: L('Disk {disk} reports that it is failing'),
  disk_warning: L('Disk {disk} reports early signs of failure'),
  disk_worn: L('Disk {disk} is {wear}% worn'),
  disk_wearing: L('Disk {disk} is {wear}% worn and wears {perMonth}% a month: 90% in about {days} days'),
  disk_hot: L('Disk {disk} is hot: {temperature} °C'),
  disk_old: L('Disk {disk} has run for {hours} hours'),
  disk_full_soon: L('The disk will be full in about {days} days ({freeGb} GB free, {growthGbPerDay} GB more each day)'),
  disk_low: L('Only {freePercent}% of the disk is free ({freeGb} GB)'),
  battery_worn: L('The battery holds only {health}% of its original charge'),
  memory_pressure: L('Memory is often nearly full ({average}% on average over 30 days)'),
  cpu_sustained: L('The processor is busy for long periods ({average}% on average, peaks {peak}%)'),
  anomaly_cpu: L('Unusual processor load: {recent}% in the last hours, usually {usual}%'),
  anomaly_memory: L('Unusual memory use: {recent}% in the last hours, usually {usual}%'),
  anomaly_network: L('Unusual network traffic: {recentMbPerHour} MB per hour, usually {usualMbPerHour} MB'),
  offline_long: L('Off or disconnected for more than a day'),
  agent_restarts: L('The ClassGuard agent restarted many times'),
  rules_failing: L('Rules cannot be applied on this computer'),
  metrics_missing: L('Online but sends no measurements'),
  // D-281: network quality, programs, errors and updates.
  network_local: L('The local network loses or delays data: {gatewayLoss}% of the checks to the router were lost, {gatewayMs} ms'),
  network_local_lost: L('The local network loses data: {gatewayLoss}% of the checks to the router were lost'),
  network_server: L('The connection to the ClassGuard server is slow: {serverMs} ms ({serverLoss}% failed, usually {usualServerMs} ms)'),
  network_server_plain: L('The connection to the ClassGuard server is slow: {serverMs} ms ({serverLoss}% failed)'),
  network_server_lost: L('The connection to the ClassGuard server fails: {serverLoss}% of attempts failed'),
  heavy_program: L('{program} uses {cpu}% of the processor and {memoryGb} GB of memory'),
  disk_errors: L('The disk failed to read or write {count} times in the last 24 hours'),
  system_crashes: L('The computer stopped unexpectedly {count} times in the last 24 hours'),
  app_crashes: L('Programs crashed {count} times in the last 24 hours'),
  error_burst: L('{count} system errors in the last 24 hours (usually {usualPerDay} a day), most from {source}'),
  recent_update: L('Update {update} was installed {days} days ago; the problems may have started with it'),
};

/** The title of a cause over several computers. */
const CAUSE: Record<string, string> = {
  disk_failing: L('Failing disks'),
  disk_warning: L('Disks with early signs of failure'),
  disk_worn: L('Worn disks'),
  disk_wearing: L('Disks wearing fast'),
  disk_hot: L('Hot disks'),
  disk_old: L('Old disks'),
  disk_full_soon: L('Disks filling up'),
  disk_low: L('Little free disk space'),
  battery_worn: L('Worn batteries'),
  memory_pressure: L('Not enough memory'),
  cpu_sustained: L('Processor busy for long periods'),
  anomaly_cpu: L('Unusual processor load'),
  anomaly_memory: L('Unusual memory use'),
  anomaly_network: L('Unusual network traffic'),
  offline_long: L('Off for a long time'),
  agent_restarts: L('Agent restarts'),
  rules_failing: L('Rules not applied'),
  metrics_missing: L('No measurements'),
  shared_network: L("The room's shared network is busy"),
  room_memory_short: L('Most computers of the room have too little memory'),
  network_local: L('Local network problems'),
  network_server: L('Slow connection to the server'),
  heavy_program: L('Programs that load the computer'),
  disk_errors: L('Disk read and write errors'),
  system_crashes: L('Unexpected stops of the computer'),
  app_crashes: L('Program crashes'),
  error_burst: L('Many system errors'),
  recent_update: L('A recent update'),
  room_network_local: L("The room's network equipment (switch or cable) loses data"),
  room_heavy_program: L('One program loads many computers: {program}'),
  room_recent_update: L('Problems after the same update on many computers: {update}'),
};

const ADVICE: Record<string, string> = {
  back_up: L('Copy important files elsewhere'),
  replace_disk: L('Replace the disk'),
  check_cooling: L('Clean the fans and check the cooling'),
  plan_replacement: L('Plan to replace the disk'),
  free_disk: L('Remove unneeded files and programs'),
  replace_battery: L('Replace the battery'),
  add_ram: L('Add memory (RAM)'),
  close_programs: L('Close programs that are not needed'),
  check_startup: L('Remove programs that start with Windows'),
  check_network: L('Check the network switch and the internet line'),
  check_downloads: L('Look for large downloads or updates in the room'),
  check_power: L('Check that the computer is on and connected'),
  check_cable: L('Check the network cable or the Wi-Fi signal of the computer'),
  check_switch: L('Check the network switch and the router of the room'),
  check_internet: L('Check the internet line and the connection to the server'),
  close_program: L('Close or limit that program'),
  reinstall_program: L('Update or reinstall the program that crashes'),
  check_drivers: L('Check the power supply and update the drivers'),
  check_update: L('Check the update; remove it if the problems started with it'),
};

export const FIX: Record<string, string> = {
  restart: L('Restart the computers'),
  flush_dns: L('Clear the DNS cache'),
  disk_space: L('Check the disk space'),
  clean_temp: L('Remove temporary files older than 7 days'),
  diagnose: L('Run the network and disk checks'),
  inventory: L('Report the inventory again'),
};

const AREA: Record<string, string> = {
  processor: L('processor'),
  memory: L('memory'),
  disk_space: L('disk space'),
  disk_health: L('disk health'),
  battery: L('battery'),
  network_traffic: L('network traffic'),
  agent_problems: L('agent problems'),
  updates: L('recent updates'),
  error_logs: L('error logs'),
  network_quality: L('network speed'),
  processes: L('programs using the most'),
};

const NEED: Record<string, string> = {
  memory: L('more memory'),
  processor: L('faster processors'),
  disk: L('larger or cleaner disks'),
  no_computers: L('no computers yet'),
};

const LEVEL: Record<string, string> = { good: L('Good'), fair: L('Fair'), poor: L('Poor') };

const SEVERITY_VARIANT: Record<Severity, 'danger' | 'warning' | 'info'> = { critical: 'danger', warning: 'warning', info: 'info' };
const SEVERITY: Record<Severity, string> = { critical: L('Critical'), warning: L('Warning'), info: L('Note') };

/** The sentence of a finding. */
export function findingText(f: Finding): string {
  // A network finding without a time (every check lost) or without a usual time has its own sentence.
  let kind = f.kind;
  if (kind === 'network_local' && f.values.gatewayMs === undefined) kind = 'network_local_lost';
  if (kind === 'network_server') {
    kind = f.values.serverMs === undefined ? 'network_server_lost'
      : f.values.usualServerMs === undefined ? 'network_server_plain' : kind;
  }
  const text = FINDING[kind];
  return text ? t(text, strings(f.values)) : f.kind;
}

const strings = (values: Record<string, string | number> | undefined) =>
  Object.fromEntries(Object.entries(values ?? {}).map(([k, v]) => [k, String(v)]));

/** The title of a cause, with the program or update it is about. */
function causeTitle(c: Cause): string {
  const text = CAUSE[c.kind];
  return text ? t(text, strings(c.values)) : c.kind;
}

const label = (table: Record<string, string>, key: string) => (table[key] ? t(table[key]) : key);

export const EXAMPLES = [
  L('Why are the computers in room {room} slow?'),
  L('Which disks may fail soon?'),
  L('Is there unusual activity?'),
  L('Which rooms lack resources?'),
];

/**
 * AI IT operations (map section "AI-powered IT Operations", D-278): an assistant that answers from the computers'
 * own measurements, the causes over all computers, every computer's health and the resources of every room. All of
 * it is computed on this server; a fix runs only after the administrator confirms it.
 */
export function InsightsPage() {
  const { can } = useAuth();
  const manage = can('device.manage');
  const overview = useLoad((signal) => insightsApi.overview(signal), []);
  const capacity = useLoad((signal) => insightsApi.capacity(signal), []);
  const [question, setQuestion] = useState('');
  const [answer, setAnswer] = useState<Answer | null>(null);
  const [asking, setAsking] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);
  const [fixing, setFixing] = useState<{ fix: string; deviceIds: string[] } | null>(null);
  const firstRoom = capacity.data?.rooms[0]?.roomName ?? '203';

  async function ask(e?: FormEvent, text?: string) {
    e?.preventDefault();
    const q = (text ?? question).trim();
    if (!q) return;
    if (text) setQuestion(text);
    setAsking(true);
    setProblem(null);
    try {
      setAnswer(await insightsApi.ask(q));
    } catch (failure) {
      setProblem(describeError(failure));
    } finally {
      setAsking(false);
    }
  }

  const onFix = manage ? (fix: string, deviceIds: string[]) => setFixing({ fix, deviceIds }) : undefined;

  return (
    <section aria-labelledby="insights-title">
      <PageHeader>
        <div>
          <h1 id="insights-title">{t('AI insights')}</h1>
          <p className="text-muted-foreground">
            {t('Computed on this server from the computers\' own measurements; nothing is sent outside. Fixes run only after you confirm them.')}
          </p>
        </div>
      </PageHeader>

      <Card className="mb-5" role="region" aria-labelledby="assistant-title">
        <h2 id="assistant-title">{t('Assistant')}</h2>
        <form className="mt-2 flex flex-wrap gap-2" onSubmit={(e) => void ask(e)}>
          <Input className="min-w-64 flex-1" value={question} maxLength={500} aria-label={t('Your question')}
            placeholder={t('Why are the computers in room {room} slow?', { room: firstRoom })}
            onChange={(e) => setQuestion(e.target.value)} />
          <Button type="submit" disabled={asking || !question.trim()}>{t('Ask')}</Button>
        </form>
        <div className="mt-2 flex flex-wrap gap-2">
          {EXAMPLES.map((example) => {
            const text = t(example, { room: firstRoom });
            return <Button key={example} variant="outline" size="sm" disabled={asking} onClick={() => void ask(undefined, text)}>{text}</Button>;
          })}
        </div>
        {problem && <FormError>{problem}</FormError>}
        {asking && <Loading label={t('Analysing')} />}
        {answer && !asking && <AnswerView answer={answer} onFix={onFix} />}
      </Card>

      <Card className="mb-5" role="region" aria-labelledby="overall-title">
        <h2 id="overall-title">{t('Causes over all computers')}</h2>
        {overview.error ? <ErrorState message={describeError(overview.error)} onRetry={overview.reload} />
          : !overview.data ? <Loading /> : <CauseList causes={overview.data.causes.slice(0, 8)} onFix={onFix} />}
      </Card>

      <Card className="mb-5" role="region" aria-labelledby="health-title">
        <h2 id="health-title">{t('Computer health')}</h2>
        {overview.data && <DeviceList devices={overview.data.devices} />}
      </Card>

      <Card className="mb-5" role="region" aria-labelledby="capacity-title">
        <h2 id="capacity-title">{t('Room resources')}</h2>
        {capacity.error ? <ErrorState message={describeError(capacity.error)} onRetry={capacity.reload} />
          : !capacity.data ? <Loading /> : <CapacityTable rooms={capacity.data.rooms} />}
      </Card>

      {fixing && <FixDialog fix={fixing.fix} deviceIds={fixing.deviceIds} onClose={() => setFixing(null)} />}
    </section>
  );
}

function AnswerView({ answer, onFix }: { answer: Answer; onFix?: (fix: string, ids: string[]) => void }) {
  const where = answer.scope === 'room' ? t('in room {room}', { room: answer.name ?? '' })
    : answer.scope === 'device' ? t('on {device}', { device: answer.name ?? '' }) : t('in the whole organization');
  if (answer.intent === 'unknown') {
    return <p className="mt-3" role="status">{t('I could not tell what the question asks. Ask about slow computers, failing disks, unusual activity, health or room resources, and name a room or a computer.')}</p>;
  }
  return (
    <div className="mt-4" role="status" aria-live="polite">
      {answer.intent === 'causes' && answer.causes && (
        <>
          <h3>{t('Likely causes {where} ({count} computers)', { where, count: String(answer.causes.devices) })}</h3>
          <CauseList causes={answer.causes.causes} onFix={onFix} />
          <p className="text-muted-foreground mt-2 text-sm">
            {t('Looked at: {areas}.', { areas: answer.causes.checked.map((a) => label(AREA, a)).join(', ') })}{' '}
            {answer.causes.notCollected.length > 0
              && t('Not collected yet: {areas}.', { areas: answer.causes.notCollected.map((a) => label(AREA, a)).join(', ') })}
          </p>
        </>
      )}
      {(answer.intent === 'health' || answer.intent === 'predictions' || answer.intent === 'anomalies') && answer.devices && (
        <>
          <h3>
            {answer.intent === 'health' ? t('Health {where}', { where })
              : answer.intent === 'predictions' ? t('Possible failures {where}', { where }) : t('Unusual activity {where}', { where })}
          </h3>
          <DeviceList devices={answer.devices} />
        </>
      )}
      {answer.intent === 'capacity' && answer.capacity && (
        <>
          <h3>{t('Room resources {where}', { where })}</h3>
          <CapacityTable rooms={answer.capacity} />
        </>
      )}
    </div>
  );
}

function CauseList({ causes, onFix }: { causes: Cause[]; onFix?: (fix: string, ids: string[]) => void }) {
  if (causes.length === 0) return <p className="text-muted-foreground mt-2">{t('No problems found in the measurements.')}</p>;
  return (
    <ol className="mt-2 space-y-3">
      {causes.map((c) => (
        <li key={c.kind} className="rounded-lg border p-3">
          <div className="flex flex-wrap items-center gap-2">
            <Badge variant={SEVERITY_VARIANT[c.severity]}>{t(SEVERITY[c.severity])}</Badge>
            <strong>{causeTitle(c)}</strong>
            <span className="text-muted-foreground text-sm">
              {t('{count} of {total} computers', { count: String(c.devices), total: String(c.of) })}: {c.examples.join(', ')}
              {c.devices > c.examples.length ? ' …' : ''}
            </span>
          </div>
          {c.advice.length > 0 && (
            <ul className="mt-1 list-disc ps-5 text-sm">{c.advice.map((a) => <li key={a}>{label(ADVICE, a)}</li>)}</ul>
          )}
          {onFix && c.fixes.length > 0 && (
            <div className="mt-2 flex flex-wrap gap-2">
              {c.fixes.map((f) => (
                <Button key={f} size="sm" variant="outline" onClick={() => onFix(f, c.deviceIds)}>{label(FIX, f)}</Button>
              ))}
            </div>
          )}
        </li>
      ))}
    </ol>
  );
}

function DeviceList({ devices }: { devices: DeviceHealth[] }) {
  if (devices.length === 0) return <p className="text-muted-foreground mt-2">{t('Nothing found.')}</p>;
  return (
    <ul className="mt-2 divide-y">
      {devices.map((d) => (
        <li key={d.id} className="py-2">
          <div className="flex flex-wrap items-center gap-2">
            <Link to={`/devices/${d.id}`} className="font-medium underline-offset-2 hover:underline">{d.name}</Link>
            {d.roomName && <span className="text-muted-foreground text-sm">{t('Room {room}', { room: d.roomName })}</span>}
            <Badge variant={d.level === 'good' ? 'success' : d.level === 'fair' ? 'warning' : 'danger'}>
              {t('{level}: {score} of 100', { level: label(LEVEL, d.level), score: String(d.score) })}
            </Badge>
          </div>
          {d.findings.length > 0 && (
            <ul className="mt-1 list-disc ps-5 text-sm">{d.findings.map((f) => <li key={f.kind + JSON.stringify(f.values)}>{findingText(f)}</li>)}</ul>
          )}
        </li>
      ))}
    </ul>
  );
}

function CapacityTable({ rooms }: { rooms: RoomCapacity[] }) {
  if (rooms.length === 0) return <p className="text-muted-foreground mt-2">{t('Nothing found.')}</p>;
  return (
    <div className="mt-2 overflow-x-auto">
      <table className="w-full text-sm">
        <thead>
          <tr className="text-start">
            <th className="text-start">{t('Room')}</th>
            <th className="text-start">{t('Computers')}</th>
            <th className="text-start">{t('Processor, 30 days')}</th>
            <th className="text-start">{t('Memory, 30 days')}</th>
            <th className="text-start">{t('What it needs')}</th>
          </tr>
        </thead>
        <tbody>
          {rooms.map((r) => (
            <tr key={r.roomId} className="border-t">
              <td className="py-2">{r.roomName}</td>
              <td>{r.seats == null ? r.devices : t('{devices} of {seats} seats', { devices: String(r.devices), seats: String(r.seats) })}</td>
              <td>{r.cpu30 == null ? '—' : `${r.cpu30}%`}</td>
              <td>{r.memory30 == null ? '—' : `${r.memory30}%`}</td>
              <td>
                {r.needs.length === 0 ? t('Enough for now') : r.needs.map((n) => (n === 'growing'
                  ? t('load is growing: the processor limit in about {days} days', { days: String(r.cpuLimitInDays ?? '') })
                  : n === 'computers'
                    ? t('{missing} more computers: {seats} seats, {devices} computers', { missing: String(r.missingComputers ?? ''), seats: String(r.seats ?? ''), devices: String(r.devices) })
                    : label(NEED, n))).join('; ')}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function FixDialog({ fix, deviceIds, onClose }: { fix: string; deviceIds: string[]; onClose: () => void }) {
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);
  const toast = useToast();

  async function confirm() {
    setBusy(true);
    setProblem(null);
    try {
      const done = await insightsApi.fix(fix, deviceIds);
      toast('success', t('Tasks created: {created}; skipped: {skipped}.', { created: String(done.created), skipped: String(done.skipped) }));
      onClose();
    } catch (failure) {
      setProblem(describeError(failure));
      setBusy(false);
    }
  }

  return (
    <Dialog title={t('Confirm: {fix}', { fix: label(FIX, fix) })} onClose={onClose} busy={busy}>
      <p>{t('This creates a task for {count} computers. It is written to the audit log.', { count: String(deviceIds.length) })}</p>
      {fix === 'restart' && <p className="mt-2">{t('The person at each computer is warned 60 seconds before the restart; unsaved work may be lost.')}</p>}
      {problem && <FormError>{problem}</FormError>}
      <div className="mt-6 flex justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy}>{t('Cancel')}</Button>
        <Button onClick={confirm} disabled={busy}>{t('Confirm')}</Button>
      </div>
    </Dialog>
  );
}
