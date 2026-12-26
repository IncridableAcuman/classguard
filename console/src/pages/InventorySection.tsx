import { api } from '../api/endpoints';
import { describeError } from '../api/client';
import type { DeviceInventory } from '../api/types';
import { useLoad } from '../components/useLoad';
import { ErrorState, Loading } from '../components/States';
import { dateTime } from '../format';
import { Card } from '../components/ui/card';

/**
 * Hardware and system inventory of a device (FR-INV-001, device map 5.12 to 5.14) as the agent reported it. All
 * values come from the device and may be false: React renders them as plain text only. A value the agent could not
 * read is shown as unknown with its reason, never guessed.
 */
export function InventorySection({ deviceId }: { deviceId: string }) {
  const load = useLoad((signal) => api.deviceInventory(deviceId, signal), [deviceId]);
  const inv = load.data?.inventory;

  return (
    <Card as="section" aria-labelledby="inventory-title">
      <h2 id="inventory-title">Hardware and system</h2>
      {load.loading && !load.data ? (
        <Loading label="Loading inventory" />
      ) : load.error ? (
        <ErrorState message={describeError(load.error)} onRetry={load.reload} />
      ) : !inv ? (
        <p className="text-muted-foreground" data-testid="inventory-none">
          Not reported yet. The ClassGuard agent reports hardware and system after it starts and every 24 hours,
          once the computer is active.
        </p>
      ) : (
        <>
          <dl className="details" data-testid="inventory">
            <dt>Device name</dt>
            <dd>{value(inv, 'hostName')}</dd>
            <dt>Manufacturer</dt>
            <dd>{value(inv, 'manufacturer')}</dd>
            <dt>Model</dt>
            <dd>{value(inv, 'model')}</dd>
            <dt>Serial number</dt>
            <dd>{value(inv, 'serialNumber')}</dd>
            <dt>Processor</dt>
            <dd>
              {value(inv, 'processor')}
              {inv.processorCores !== null && <> · {inv.processorCores} logical cores</>}
            </dd>
            <dt>Memory</dt>
            <dd>{inv.memoryBytes !== null ? bytes(inv.memoryBytes) : unknown(inv, 'memoryBytes')}</dd>
            <dt>System disk</dt>
            <dd>
              {inv.diskBytes !== null ? (
                <>
                  {bytes(inv.diskBytes)}
                  {inv.diskFreeBytes !== null && <> · {bytes(inv.diskFreeBytes)} free</>}
                </>
              ) : unknown(inv, 'diskBytes')}
            </dd>
            <dt>System</dt>
            <dd>
              {inv.systemName ?? unknown(inv, 'systemName')}
              {inv.systemVersion && <> {inv.systemVersion}</>}
              {inv.systemBuild && <> (build {inv.systemBuild})</>}
            </dd>
            <dt>Architecture</dt>
            <dd>{value(inv, 'architecture')}</dd>
          </dl>
          <p className="text-muted-foreground" data-testid="inventory-times">
            Collected {dateTime(inv.collectedAt)} (computer clock) · last confirmed {dateTime(inv.confirmedAt)}
          </p>
        </>
      )}
      <p className="text-muted-foreground">
        Installed software, health (disk encryption, firewall, screen lock) and policy results are not collected yet.
      </p>
    </Card>
  );
}

type TextField = 'hostName' | 'manufacturer' | 'model' | 'serialNumber' | 'processor' | 'architecture';

function value(inv: DeviceInventory, field: TextField) {
  return inv[field] ?? unknown(inv, field);
}

function unknown(inv: DeviceInventory, field: string) {
  const reason = inv.unknown[field];
  return <span className="text-muted-foreground">Unknown{reason ? ` (${reason})` : ''}</span>;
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
