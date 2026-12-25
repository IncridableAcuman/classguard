import { useState, type FormEvent } from 'react';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { DeviceDetails, Ownership } from '../api/types';
import { Dialog } from '../components/Dialog';
import { useToast } from '../components/Toasts';
import { ownershipLabel } from '../format';

const TYPES: Ownership[] = ['corporate', 'byod', 'shared', 'kiosk'];

/**
 * Ownership type (FR-DEV-006, PATCH /api/v1/devices/{id}): the data model has four types, only corporate can be
 * selected in the MVP. The revision protects against a change made by someone else in the meantime (409).
 */
export function OwnershipDialog({
  device,
  onClose,
  onDone,
  onStale,
}: {
  device: DeviceDetails;
  onClose: () => void;
  onDone: () => void;
  onStale: () => void;
}) {
  const toast = useToast();
  const [value, setValue] = useState<Ownership>(device.ownership);
  const [confirming, setConfirming] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const unchanged = value === device.ownership;

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    if (value !== 'corporate') {
      setError('Only corporate can be selected in this version.');
      return;
    }
    if (!confirming) {
      setConfirming(true);
      return;
    }
    setBusy(true);
    try {
      await api.changeOwnership(device.id, value, device.revision);
      toast('success', `Ownership of ${device.name} saved.`);
      onDone();
      onClose();
    } catch (failure) {
      setConfirming(false);
      setError(describeError(failure));
      if (failure instanceof ApiError && failure.code === 'old_revision') onStale();
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog title="Ownership type" onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        <fieldset className="radios">
          <legend>Ownership type of {device.name}</legend>
          {TYPES.map((t) => (
            <label key={t} className={t !== 'corporate' ? 'disabled' : undefined}>
              <input
                type="radio"
                name="ownership"
                value={t}
                checked={value === t}
                disabled={t !== 'corporate'}
                onChange={() => {
                  setValue(t);
                  setConfirming(false);
                }}
              />
              {ownershipLabel(t)}
              {t !== 'corporate' && <span className="muted small"> — not supported in this version</span>}
            </label>
          ))}
        </fieldset>
        {unchanged && <p className="muted small">The device already has this ownership type.</p>}
        {confirming && (
          <p className="notice" role="status">
            Save ownership type <strong>{ownershipLabel(value)}</strong> for {device.name}? Press Save again to confirm.
          </p>
        )}
        {error && (
          <p className="form-error" role="alert">
            {error}
          </p>
        )}
        <div className="dialog-actions">
          <button type="button" className="button" onClick={onClose} disabled={busy}>
            Cancel
          </button>
          <button type="submit" className="button button-primary" disabled={busy}>
            {busy ? 'Saving…' : confirming ? 'Save' : 'Continue'}
          </button>
        </div>
      </form>
    </Dialog>
  );
}
