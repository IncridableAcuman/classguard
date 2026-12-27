import { useState } from 'react';
import { RefreshCw } from 'lucide-react';
import { api } from '../api/endpoints';
import { describeError } from '../api/client';
import type { DeviceInventory, DeviceProtection, OnOff } from '../api/types';
import { useLoad } from '../components/useLoad';
import { useEvery } from '../components/useEvery';
import { ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { dateTime } from '../format';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card, CardHeader } from '../components/ui/card';
import { t } from '../i18n';

/**
 * Hardware and system inventory of a device (FR-INV-001, device map 5.12 to 5.14) as the agent reported it. All
 * values come from the device and may be false: React renders them as plain text only. A value the agent could not
 * read is shown as unknown with its reason, never guessed. The protection state (FR-INV-002, FR-INV-004) follows; a
 * holder of device.manage asks for a report now (FR-INV-001 "on request", D-239). Read again every 30 seconds.
 */
export function InventorySection({ deviceId, canRequest = false }: { deviceId: string; canRequest?: boolean }) {
  const toast = useToast();
  const load = useLoad((signal) => api.deviceInventory(deviceId, signal), [deviceId]);
  useEvery(30_000, load.reload);
  const [requesting, setRequesting] = useState(false);
  const inv = load.data?.inventory;

  async function request() {
    setRequesting(true);
    try {
      await api.requestInventory(deviceId);
      toast('success', t('Inventory requested. The computer reports within a few minutes while it is online.'));
    } catch (failure) {
      toast('error', describeError(failure));
    } finally {
      setRequesting(false);
    }
  }

  return (
    <Card as="section" aria-labelledby="inventory-title">
      <CardHeader>
        <h2 id="inventory-title">{t('Hardware and system')}</h2>
        {canRequest && (
          <Button size="sm" variant="outline" onClick={() => void request()} disabled={requesting}>
            <RefreshCw aria-hidden="true" /> {requesting ? t('Requesting…') : t('Collect inventory now')}
          </Button>
        )}
      </CardHeader>
      {load.loading && !load.data ? (
        <Loading label={t('Loading inventory')} />
      ) : load.error ? (
        <ErrorState message={describeError(load.error)} onRetry={load.reload} />
      ) : !inv ? (
        <p className="text-muted-foreground" data-testid="inventory-none">
          {t('Not reported yet. The ClassGuard agent reports hardware and system after it starts and every 24 hours, once the computer is active.')}
        </p>
      ) : (
        <>
          <dl className="details" data-testid="inventory">
            <dt>{t('Device name')}</dt>
            <dd>{value(inv, 'hostName')}</dd>
            <dt>{t('Manufacturer')}</dt>
            <dd>{value(inv, 'manufacturer')}</dd>
            <dt>{t('Model')}</dt>
            <dd>{value(inv, 'model')}</dd>
            <dt>{t('Serial number')}</dt>
            <dd>{value(inv, 'serialNumber')}</dd>
            <dt>{t('Processor')}</dt>
            <dd>
              {value(inv, 'processor')}
              {inv.processorCores !== null && <> · {t('{count} logical cores', { count: inv.processorCores })}</>}
            </dd>
            <dt>{t('Memory')}</dt>
            <dd>{inv.memoryBytes !== null ? bytes(inv.memoryBytes) : unknown(inv, 'memoryBytes')}</dd>
            <dt>{t('System disk')}</dt>
            <dd>
              {inv.diskBytes !== null ? (
                <>
                  {bytes(inv.diskBytes)}
                  {inv.diskFreeBytes !== null && <> · {t('{size} free', { size: bytes(inv.diskFreeBytes) })}</>}
                </>
              ) : unknown(inv, 'diskBytes')}
            </dd>
            <dt>{t('System')}</dt>
            <dd>
              {inv.systemName ?? unknown(inv, 'systemName')}
              {inv.systemVersion && <> {inv.systemVersion}</>}
              {inv.systemBuild && <> {t('(build {build})', { build: inv.systemBuild })}</>}
            </dd>
            <dt>{t('Architecture')}</dt>
            <dd>{value(inv, 'architecture')}</dd>
            {inv.networks && inv.networks.length > 0 && (
              <>
                <dt>{t('Network')}</dt>
                <dd data-testid="inventory-networks">
                  <ul>
                    {inv.networks.map((n) => (
                      <li key={n.name + n.mac}>
                        {n.name}: <span className="font-mono">{n.ipv4.length ? n.ipv4.join(', ') : t('no IPv4 address')}</span>
                        <span className="text-muted-foreground font-mono"> · {n.mac}</span>
                      </li>
                    ))}
                  </ul>
                </dd>
              </>
            )}
          </dl>
          <p className="text-muted-foreground" data-testid="inventory-times">
            {t('Collected {collected} (computer clock) · last confirmed {confirmed}', { collected: dateTime(inv.collectedAt), confirmed: dateTime(inv.confirmedAt) })}
          </p>
        </>
      )}
      {inv && <ProtectionPart protection={inv.protection ?? null} />}
    </Card>
  );
}

const PARTS: { key: 'diskEncryption' | 'firewall' | 'screenLock'; label: string }[] = [
  { key: 'diskEncryption', label: 'Disk encryption' },
  { key: 'firewall', label: 'Firewall' },
  { key: 'screenLock', label: 'Screen lock' },
];

function State({ value, reason }: { value: OnOff | null; reason?: string }) {
  if (value === 'on') return <Badge variant="success">{t('On')}</Badge>;
  if (value === 'off') return <Badge variant="danger">{t('Off')}</Badge>;
  return <span className="text-muted-foreground">{reason ? t('Unknown ({reason})', { reason }) : t('Unknown')}</span>;
}

/** FR-INV-002, FR-INV-004: a false "on" is never shown; what the agent could not read is unknown with its reason. */
function ProtectionPart({ protection: p }: { protection: DeviceProtection | null }) {
  return (
    <div className="mt-4 border-t pt-4" data-testid="protection">
      <h3 className="mb-2 text-sm font-semibold">{t('Protection')}</h3>
      {!p ? (
        <p className="text-muted-foreground">{t('Not reported yet. Agents of this version report it with the inventory.')}</p>
      ) : (
        <>
          <dl className="details">
            {PARTS.map(({ key, label }) => (
              <div key={key} className="contents">
                <dt>{t(label)}</dt>
                <dd><State value={p[key]} reason={p.unknown[key]} /></dd>
              </div>
            ))}
            <dt>{t('Missing system updates')}</dt>
            <dd>
              {p.updatesMissing === null ? (
                <State value={null} reason={p.unknown.updates} />
              ) : (
                <>
                  <Badge variant={p.updatesMissing === 0 ? 'success' : 'warning'}>{p.updatesMissing}</Badge>
                  {p.updatesCheckedAt && (
                    <span className="ml-2 text-muted-foreground">
                      {t('checked {time}', { time: dateTime(p.updatesCheckedAt) })}
                    </span>
                  )}
                </>
              )}
            </dd>
          </dl>
          <p className="text-muted-foreground">{t('Reported {time}', { time: dateTime(p.receivedAt) })}</p>
        </>
      )}
    </div>
  );
}

type TextField = 'hostName' | 'manufacturer' | 'model' | 'serialNumber' | 'processor' | 'architecture';

function value(inv: DeviceInventory, field: TextField) {
  return inv[field] ?? unknown(inv, field);
}

function unknown(inv: DeviceInventory, field: string) {
  const reason = inv.unknown[field];
  return <span className="text-muted-foreground">{reason ? t('Unknown ({reason})', { reason }) : t('Unknown')}</span>;
}

/** Binary units, as systems show memory and disks. */
export function bytes(n: number): string {
  const units = ['B', 'KiB', 'MiB', 'GiB', 'TiB', 'PiB'];
  let v = n;
  let i = 0;
  while (v >= 1024 && i < units.length - 1) {
    v /= 1024;
    i++;
  }
  return `${i === 0 ? v : v.toFixed(1)} ${units[i]}`;
}
