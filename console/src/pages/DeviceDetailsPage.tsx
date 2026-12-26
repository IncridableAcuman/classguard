import { useState } from 'react';
import { Link, useParams } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { DeviceDetails } from '../api/types';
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
export function DeviceDetailsPage() {
  const { id = '' } = useParams();
  const { can } = useAuth();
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
      <p className="breadcrumb">
        <Link to="/devices">Devices</Link> / {d.name}
      </p>
      <div className="page-head">
        <div>
          <h1 id="device-title">{d.name}</h1>
          <div className="badge-row">
            <StateBadge state={d.state} />
            <ConnectionBadge connection={d.connection} stale={d.stale} />
            {d.retirementRequestedAt && d.state === 'active' && (
              <span className="badge badge-warning">Retirement requested</span>
            )}
          </div>
        </div>
        {(canRevoke || canRetire) && (
          <div className="actions">
            {canRetire && (
              <button type="button" className="button" onClick={() => setOpen('retire')}>
                Retire…
              </button>
            )}
            {canRevoke && (
              <button type="button" className="button button-danger" onClick={() => setOpen('revoke')}>
                Revoke…
              </button>
            )}
          </div>
        )}
      </div>

      {d.state === 'pending' && (
        <div className="notice" role="status">
          <strong>Waiting for the first heartbeat.</strong> The agent enrolled this device with an enrollment token. It
          becomes active when the server accepts its first heartbeat.
        </div>
      )}

      {d.suspectedCopy && (
        <div className="notice notice-warning" role="alert">
          <strong>Possible copy.</strong> The server saw signs that this device's credential is used by a copied
          system.
          {d.possibleEarlierDevice && (
            <> Possible earlier device: <Link to={`/devices/${d.possibleEarlierDevice}`}>open</Link>.</>
          )}
        </div>
      )}

      <div className="grid">
        <div className="card">
          <h2>Identity</h2>
          <dl className="facts">
            <dt>Name</dt><dd>{d.name}</dd>
            <dt>Device ID</dt><dd className="mono">{d.id}</dd>
            <dt>Operating system</dt><dd>{osLabel(d.os)}{d.osVersion ? ` ${d.osVersion}` : ''}</dd>
            <dt>Agent version</dt><dd>{d.agentVersion ?? <NotReported />}</dd>
          </dl>
        </div>
        <CredentialCard device={d} />
        <div className="card">
          <h2>Connection</h2>
          <dl className="facts">
            <dt>State</dt><dd><ConnectionBadge connection={d.connection} stale={d.stale} /></dd>
            <dt>Last seen</dt><dd>{d.lastSeen ? dateTime(d.lastSeen) : 'Never'}</dd>
          </dl>
          <p className="muted small">Online means a heartbeat within the last 180 seconds of server time.</p>
        </div>
        <div className="card">
          <h2>Lifecycle</h2>
          <dl className="facts">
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
        </div>
        <div className="card">
          <div className="card-head">
            <h2>Ownership</h2>
            {manage && (
              <button type="button" className="button button-small" onClick={() => setOpen('ownership')}>
                Change…
              </button>
            )}
          </div>
          <dl className="facts">
            <dt>Ownership type</dt><dd>{ownershipLabel(d.ownership)}</dd>
          </dl>
          <p className="muted small">Only organization-owned (corporate) devices are supported in this version.</p>
        </div>
        <div className="card">
          <div className="card-head">
            <h2>Groups</h2>
            {can('group.manage') && d.state !== 'revoked' && d.state !== 'retired' && (
              <button type="button" className="button button-small" onClick={() => setOpen('group')}>
                Add to group…
              </button>
            )}
          </div>
          {d.groups.length === 0 ? (
            <p className="muted">Not in any group.</p>
          ) : (
            <ul className="chips">
              {d.groups.map((g) => (
                <li key={g.id}><Link to={`/groups/${g.id}`}>{g.name}</Link></li>
              ))}
            </ul>
          )}
        </div>
        <div className="card">
          <h2>Inventory, health and policies</h2>
          <p className="muted">
            Not reported yet. Facts, health and policy results are collected by the ClassGuard agent, whose
            integration is not available yet (blocker B-11). Nothing is shown rather than guessed.
          </p>
        </div>
      </div>

      <DeviceHistory deviceId={d.id} version={historyVersion} />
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

/** Credential status (FR-AGENT-002/3, FR-AGENT-004): the device's own key, known to the server only by fingerprint. */
export function credentialStatus(d: DeviceDetails, now: Date = new Date()): { label: string; tone: string } {
  if (d.state === 'revoked' || d.state === 'retired') return { label: 'Ended', tone: 'badge-muted' };
  if (!d.keyFingerprint || !d.credentialExpiresAt) return { label: 'None', tone: 'badge-muted' };
  if (new Date(d.credentialExpiresAt).getTime() <= now.getTime()) return { label: 'Expired', tone: 'badge-warning' };
  return { label: 'Valid', tone: 'badge-success' };
}

/** The fingerprint in groups of four, so that it can be compared with the agent's status output. */
export function groupedFingerprint(fingerprint: string): string {
  return fingerprint.match(/.{1,4}/g)?.join(' ') ?? fingerprint;
}

function CredentialCard({ device: d }: { device: DeviceDetails }) {
  const status = credentialStatus(d);
  return (
    <div className="card">
      <h2>Credential</h2>
      <dl className="facts">
        <dt>Status</dt><dd><span className={`badge ${status.tone}`}>{status.label}</span></dd>
        <dt>Key protection</dt><dd>{d.keyProtection ?? <NotReported />}</dd>
        <dt>Key fingerprint</dt>
        <dd className="mono small" aria-label="Key fingerprint">
          {d.keyFingerprint ? groupedFingerprint(d.keyFingerprint) : <span className="muted">None</span>}
        </dd>
        <dt>Issued</dt><dd>{dateTime(d.credentialStartedAt)}</dd>
        <dt>Valid until</dt><dd>{dateTime(d.credentialExpiresAt)}</dd>
      </dl>
      <p className="muted small">
        The device proves its identity with its own private key, which never leaves the device. The server keeps only
        the SHA-256 fingerprint of the public key. After the credential ends, the device must enroll again.
      </p>
    </div>
  );
}

function NotReported() {
  return <span className="muted">Not reported</span>;
}

export type { DeviceDetails };
