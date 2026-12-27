import { useState, type FormEvent } from 'react';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { DeviceDetails, Ownership } from '../api/types';
import { Dialog } from '../components/Dialog';
import { useToast } from '../components/Toasts';
import { ownershipLabel } from '../format';
import { Alert, FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Checkbox } from '../components/ui/checkbox';
import { t } from '../i18n';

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
      setError(t('Only corporate can be selected in this version.'));
      return;
    }
    if (!confirming) {
      setConfirming(true);
      return;
    }
    setBusy(true);
    try {
      await api.changeOwnership(device.id, value, device.revision);
      toast('success', t('Ownership of {name} saved.', { name: device.name }));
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
    <Dialog title={t('Ownership type')} onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        <fieldset className="m-0 mb-3 flex flex-col gap-2 border-0 p-0 [&_legend]:mb-2 [&_legend]:text-sm [&_legend]:font-medium [&>label]:inline-flex [&>label]:items-center [&>label]:gap-2 [&>label]:text-sm">
          <legend>{t('Ownership type of {name}', { name: device.name })}</legend>
          {TYPES.map((type) => (
            <label key={type} className={type !== 'corporate' ? 'text-muted-foreground' : undefined}>
              <Checkbox
                type="radio"
                name="ownership"
                value={type}
                checked={value === type}
                disabled={type !== 'corporate'}
                onChange={() => {
                  setValue(type);
                  setConfirming(false);
                }}
              />
              {ownershipLabel(type)}
              {type !== 'corporate' && <span className="text-muted-foreground text-xs"> — {t('not supported in this version')}</span>}
            </label>
          ))}
        </fieldset>
        {unchanged && <p className="text-muted-foreground text-xs">{t('The device already has this ownership type.')}</p>}
        {confirming && (
          <Alert as="p" role="status">
            {t('Save ownership type')} <strong>{ownershipLabel(value)}</strong>{' '}
            {t('for {name}? Press Save again to confirm.', { name: device.name })}
          </Alert>
        )}
        {error && (
          <FormError>
            {error}
          </FormError>
        )}
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <Button variant="outline" onClick={onClose} disabled={busy}>
            {t('Cancel')}
          </Button>
          <Button type="submit" disabled={busy}>
            {busy ? t('Saving…') : confirming ? t('Save') : t('Continue')}
          </Button>
        </div>
      </form>
    </Dialog>
  );
}
