import { useState } from 'react';
import { Link, useParams } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { Credential, DeviceDetails } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { ErrorState, Loading } from '../components/States';
import { ConnectionBadge, StateBadge } from '../components/Badges';
import { dateTime, osLabel, ownershipLabel } from '../format';
import { DeviceHistory } from './DeviceHistory';
import { AuditTrail } from '../components/AuditTrail';
import { LifecycleDialog } from './LifecycleDialog';
import { OwnershipDialog } from './OwnershipDialog';
import { AddToGroupDialog } from './AddToGroupDialog';

type Open = null | 'revoke' | 'retire' | 'ownership' | 'group';

/** Device details (FR-ADM-002, GET /api/v1/devices/{id}). Buttons appear only with the permission (criterion 3). */
import { EffectiveRulesSection } from './EffectiveRulesSection';
import { InventorySection } from './InventorySection';
import { MetricsSection } from './MetricsSection';
import { SoftwareSection } from './SoftwareSection';
import { RemoteActionsSection } from './RemoteActionsSection';
import { useFeature } from '../components/ServiceState';
import { Alert } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card, CardHeader } from '../components/ui/card';
import { Breadcrumb, PageActions, PageHeader } from '../components/ui/page-header';
export function DeviceDetailsPage() {
  const { id = '' } = useParams();
  const { can } = useAuth();
  const remoteActions = useFeature('remote_actions');
  const [open, setOpen] = useState<Open>(null);
  const [historyVersion, setHistoryVersion] = useState(0);
  const device = useLoad((signal) => api.device(id, signal), [id]);

  function changed() {
    device.reload();
    setHistoryVersion((n) => n + 1);
  }

  if (device.loading && !device.data) return <Loading label="Loading device" />;
  if (device.error) {
    if (device.error instanceof ApiError && device.error.status === 404) {
      return (
        <ErrorState
          title="Device not found"
          message="This device does not exist or belongs to another organization."
        />
      );
    }
    return <ErrorState message={describeError(device.error)} onRetry={device.reload} />;
  }
  const d = device.data;
  if (!d) return null;

  const manage = can('device.manage');
  const canRevoke = manage && (d.state === 'pending' || d.state === 'active');
  const canRetire = manage && (d.state === 'revoked' || (d.state === 'active' && !d.retirementRequestedAt));

  return (
    <section aria-labelledby="device-title">
      <Breadcrumb>
        <Link to="/devices">Devices</Link> / {d.name}
      </Breadcrumb>
      <PageHeader>
        <div>
          <h1 id="device-title">{d.name}</h1>
          <div className="mt-1.5 inline-flex flex-wrap gap-1.5">
            <StateBadge state={d.state} />
            <ConnectionBadge connection={d.connection} stale={d.stale} />
            {d.retirementRequestedAt && d.state === 'active' && (
              <Badge variant="warning">Retirement requested</Badge>
            )}
          </div>
        </div>
        {(canRevoke || canRetire) && (
          <PageActions>
            {canRetire && (
              <Button variant="outline" onClick={() => setOpen('retire')}>
                Retire…
              </Button>
            )}
            {canRevoke && (
              <Button variant="destructive" onClick={() => setOpen('revoke')}>
                Revoke…
              </Button>
            )}
          </PageActions>
        )}
      </PageHeader>

      {d.suspectedCopy && (
        <Alert variant="warning" role="alert" data-testid="suspected-copy">
          <strong>Suspected copy.</strong> The heartbeat counter of this device went back: two computers may use its
          credential, or a snapshot of the system was restored. ClassGuard cannot tell which computer is the real one,
          so it sends this device no new rules and no tasks. Revoke it and enroll the real computer again.
          {d.possibleEarlierDevice && (
            <> Possible earlier device: <Link to={`/devices/${d.possibleEarlierDevice}`}>open</Link>.</>
          )}
        </Alert>
      )}
      {!d.suspectedCopy && d.possibleEarlierDevice && (
        <Alert role="note" data-testid="earlier-device">
          <strong>Possibly enrolled before.</strong> An older device record reports the same manufacturer, model and
          serial number: <Link to={`/devices/${d.possibleEarlierDevice}`}>open the earlier record</Link>. This is a
          hint only (hardware facts can be faked); nothing was taken over from it. Revoke or retire the old record if
          the computer was enrolled again.
        </Alert>
      )}

      {d.state === 'pending' && (
        <Alert role="note">
          <strong>Enrolled, waiting for the first contact.</strong> This device enrolled with an enrollment token. It
          becomes active with its first heartbeat, which the server does not accept yet (D-157); until then it receives
          no policy and no task.
        </Alert>
      )}

      <div className="grid grid-cols-[repeat(auto-fill,minmax(320px,1fr))] gap-4">
        <Card>
          <h2>Identity</h2>
          <dl className="m-0 grid grid-cols-1 gap-x-4 gap-y-2.5 text-sm sm:grid-cols-[160px_1fr] [&_dd]:m-0 [&_dd]:font-medium [&_dt]:text-muted-foreground">
            <dt>Name</dt><dd>{d.name}</dd>
            <dt>Room</dt>
            <dd>
              {d.room ? (
                <><Link to={`/rooms/${d.room.id}`}>{d.room.name}</Link> <span className="text-muted-foreground">({d.room.branchName})</span></>
              ) : (
                <span className="text-muted-foreground">Not in a room</span>
              )}
            </dd>
            <dt>Device ID</dt><dd className="font-mono text-xs break-all">{d.id}</dd>
            <dt>Operating system</dt><dd>{osLabel(d.os)}{d.osVersion ? ` ${d.osVersion}` : ''}</dd>
            <dt>Agent version</dt><dd>{d.agentVersion ?? <NotReported />}</dd>
            <dt>Key protection</dt><dd>{d.keyProtection ?? <NotReported />}</dd>
          </dl>
        </Card>
        <CredentialCard credential={d.credential} />
        <Card>
          <h2>Connection</h2>
          <dl className="m-0 grid grid-cols-1 gap-x-4 gap-y-2.5 text-sm sm:grid-cols-[160px_1fr] [&_dd]:m-0 [&_dd]:font-medium [&_dt]:text-muted-foreground">
            <dt>State</dt><dd><ConnectionBadge connection={d.connection} stale={d.stale} /></dd>
            <dt>Last seen</dt><dd>{d.lastSeen ? dateTime(d.lastSeen) : 'Never'}</dd>
            <dt>Signed in now</dt>
            <dd>
              {d.session ? (
                <>
                  <span className="font-mono text-xs break-all">{d.session.account}</span>
                  {d.session.administrator && (
                    <>
                      {' '}<Badge variant="warning">Administrator</Badge>
                      <span className="block text-xs text-muted-foreground">An administrator account can stop the agent. Students should use standard accounts.</span>
                    </>
                  )}
                </>
              ) : (
                <span className="text-muted-foreground">Nobody reported</span>
              )}
            </dd>
          </dl>
          <p className="text-muted-foreground text-xs">Online means a heartbeat within the last 90 seconds of server time.</p>
        </Card>
        <Card>
          <h2>Lifecycle</h2>
          <dl className="m-0 grid grid-cols-1 gap-x-4 gap-y-2.5 text-sm sm:grid-cols-[160px_1fr] [&_dd]:m-0 [&_dd]:font-medium [&_dt]:text-muted-foreground">
            <dt>State</dt><dd><StateBadge state={d.state} /></dd>
            <dt>Created</dt><dd>{dateTime(d.createdAt)}</dd>
            <dt>Activated</dt><dd>{dateTime(d.activatedAt)}</dd>
            <dt>Revoked</dt><dd>{dateTime(d.revokedAt)}</dd>
            <dt>Retirement requested</dt><dd>{dateTime(d.retirementRequestedAt)}</dd>
            <dt>Retired</dt><dd>{dateTime(d.retiredAt)}</dd>
            {d.state === 'retired' && (
              <>
                <dt>Removal confirmed</dt>
                <dd>{d.removalConfirmed ? 'Yes, by the agent' : 'No (retired without contact)'}</dd>
              </>
            )}
          </dl>
        </Card>
        <Card>
          <CardHeader>
            <h2>Ownership</h2>
            {manage && (
              <Button variant="outline" size="sm" onClick={() => setOpen('ownership')}>
                Change…
              </Button>
            )}
          </CardHeader>
          <dl className="m-0 grid grid-cols-1 gap-x-4 gap-y-2.5 text-sm sm:grid-cols-[160px_1fr] [&_dd]:m-0 [&_dd]:font-medium [&_dt]:text-muted-foreground">
            <dt>Ownership type</dt><dd>{ownershipLabel(d.ownership)}</dd>
          </dl>
          <p className="text-muted-foreground text-xs">Only organization-owned (corporate) devices are supported in this version.</p>
        </Card>
        <Card>
          <CardHeader>
            <h2>Groups</h2>
            {can('group.manage') && d.state !== 'revoked' && d.state !== 'retired' && (
              <Button variant="outline" size="sm" onClick={() => setOpen('group')}>
                Add to group…
              </Button>
            )}
          </CardHeader>
          {d.groups.length === 0 ? (
            <p className="text-muted-foreground">Not in any group.</p>
          ) : (
            <ul className="m-0 flex list-none flex-wrap gap-1.5 p-0 [&_li]:rounded-full [&_li]:bg-secondary [&_li]:px-2.5 [&_li]:py-0.5 [&_li]:text-xs [&_li]:font-medium">
              {d.groups.map((g) => (
                <li key={g.id}><Link to={`/groups/${g.id}`}>{g.name}</Link></li>
              ))}
            </ul>
          )}
        </Card>
        <InventorySection deviceId={d.id} />
      </div>

      {d.state === 'active' && <MetricsSection deviceId={d.id} />}
      <SoftwareSection deviceId={d.id} />
      {remoteActions && (
        <RemoteActionsSection deviceId={d.id} deviceName={d.name} manage={can('device.manage')}
          active={d.state === 'active' && !d.suspectedCopy} />
      )}
      <DeviceHistory deviceId={d.id} version={historyVersion} />
      {can('policy.read') && <EffectiveRulesSection deviceId={d.id} />}
      {can('audit.read') && <AuditTrail targetId={d.id} version={historyVersion} subject="device" />}

      {(open === 'revoke' || open === 'retire') && (
        <LifecycleDialog kind={open} device={d} onClose={() => setOpen(null)} onDone={changed} />
      )}
      {open === 'ownership' && (
        <OwnershipDialog device={d} onClose={() => setOpen(null)} onDone={changed} onStale={changed} />
      )}
      {open === 'group' && <AddToGroupDialog device={d} onClose={() => setOpen(null)} onDone={changed} />}
    </section>
  );
}

function NotReported() {
  return <span className="text-muted-foreground">Not reported</span>;
}

export type { DeviceDetails };

const CREDENTIAL_TONE: Record<Credential['state'], 'success' | 'neutral' | 'danger'> = {
  valid: 'success',
  expired: 'neutral',
  ended: 'danger',
};

const CREDENTIAL_STATES: Record<Credential['state'], string> = {
  valid: 'Valid',
  expired: 'Expired',
  ended: 'Ended',
};

/**
 * Metadata of the device credential (SRS §7.1 DeviceCredential, FR-AGENT-002/3): the SHA-256 fingerprint of the
 * device key, never the key; the private key never leaves the device (AC-05.2).
 */
function CredentialCard({ credential }: { credential: Credential | null }) {
  return (
    <Card>
      <h2>Credential</h2>
      {credential ? (
        <dl className="m-0 grid grid-cols-1 gap-x-4 gap-y-2.5 text-sm sm:grid-cols-[160px_1fr] [&_dd]:m-0 [&_dd]:font-medium [&_dt]:text-muted-foreground">
          <dt>State</dt>
          <dd>
            <Badge variant={CREDENTIAL_TONE[credential.state]} className={`badge-credential-${credential.state}`}>
              {CREDENTIAL_STATES[credential.state]}
            </Badge>
          </dd>
          <dt>Key fingerprint (SHA-256)</dt>
          <dd className="font-mono text-xs break-all" aria-label="Key fingerprint">{credential.fingerprint}</dd>
          <dt>Key protection</dt><dd>{credential.keyProtection ?? <NotReported />}</dd>
          <dt>Issued</dt><dd>{dateTime(credential.startedAt)}</dd>
          <dt>Expires</dt><dd>{dateTime(credential.expiresAt)}</dd>
          <dt>First used</dt><dd>{credential.firstUsedAt ? dateTime(credential.firstUsedAt) : 'Not yet'}</dd>
          {credential.endedAt && (
            <>
              <dt>Ended</dt>
              <dd>{dateTime(credential.endedAt)}{credential.endReason ? ` (${credential.endReason})` : ''}</dd>
            </>
          )}
        </dl>
      ) : (
        <p className="text-muted-foreground">No credential recorded.</p>
      )}
    </Card>
  );
}
