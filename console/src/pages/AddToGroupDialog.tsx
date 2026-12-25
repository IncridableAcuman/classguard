import { useState, type FormEvent } from 'react';
import { api } from '../api/endpoints';
import { describeError } from '../api/client';
import type { DeviceDetails } from '../api/types';
import { Dialog } from '../components/Dialog';
import { useToast } from '../components/Toasts';
import { useLoad } from '../components/useLoad';
import { Loading } from '../components/States';

/** Adds one device to a static group (POST /api/v1/groups/{id}/members). */
export function AddToGroupDialog({
  device,
  onClose,
  onDone,
}: {
  device: DeviceDetails;
  onClose: () => void;
  onDone: () => void;
}) {
  const toast = useToast();
  const groups = useLoad((signal) => api.groups(undefined, signal), []);
  const [groupId, setGroupId] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const member = new Set(device.groups.map((g) => g.id));
  const available = (groups.data?.items ?? []).filter((g) => !member.has(g.id));

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    if (!groupId) {
      setError('Choose a group.');
      return;
    }
    setBusy(true);
    try {
      await api.changeMembers(groupId, { add: [device.id] });
      toast('success', `${device.name} added to the group.`);
      onDone();
      onClose();
    } catch (failure) {
      setError(describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog title="Add to group" onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        {groups.loading ? (
          <Loading label="Loading groups" />
        ) : groups.error ? (
          <p className="form-error" role="alert">{describeError(groups.error)}</p>
        ) : available.length === 0 ? (
          <p className="muted">No other group exists. Create one on the Groups page.</p>
        ) : (
          <label className="field">
            <span>Group</span>
            <select value={groupId} onChange={(e) => setGroupId(e.target.value)}>
              <option value="">Choose a group</option>
              {available.map((g) => (
                <option key={g.id} value={g.id}>{g.name}</option>
              ))}
            </select>
          </label>
        )}
        {error && <p className="form-error" role="alert">{error}</p>}
        <div className="dialog-actions">
          <button type="button" className="button" onClick={onClose} disabled={busy}>Cancel</button>
          <button type="submit" className="button button-primary" disabled={busy || available.length === 0}>
            {busy ? 'Adding…' : 'Add'}
          </button>
        </div>
      </form>
    </Dialog>
  );
}
