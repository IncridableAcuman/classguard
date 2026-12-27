import { useState, type FormEvent } from 'react';
import { api } from '../api/endpoints';
import { describeError } from '../api/client';
import type { DeviceDetails } from '../api/types';
import { Dialog } from '../components/Dialog';
import { useToast } from '../components/Toasts';
import { useLoad } from '../components/useLoad';
import { Loading } from '../components/States';
import { FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Field } from '../components/ui/field';
import { NativeSelect } from '../components/ui/native-select';
import { t } from '../i18n';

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
      setError(t('Choose a group.'));
      return;
    }
    setBusy(true);
    try {
      await api.changeMembers(groupId, { add: [device.id] });
      toast('success', t('{name} added to the group.', { name: device.name }));
      onDone();
      onClose();
    } catch (failure) {
      setError(describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog title={t('Add to group')} onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        {groups.loading ? (
          <Loading label={t('Loading groups')} />
        ) : groups.error ? (
          <FormError>{describeError(groups.error)}</FormError>
        ) : available.length === 0 ? (
          <p className="text-muted-foreground">{t('No other group exists. Create one on the Groups page.')}</p>
        ) : (
          <Field>
            <span>{t('Group')}</span>
            <NativeSelect value={groupId} onChange={(e) => setGroupId(e.target.value)}>
              <option value="">{t('Choose a group')}</option>
              {available.map((g) => (
                <option key={g.id} value={g.id}>{g.name}</option>
              ))}
            </NativeSelect>
          </Field>
        )}
        {error && <FormError>{error}</FormError>}
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <Button variant="outline" onClick={onClose} disabled={busy}>{t('Cancel')}</Button>
          <Button type="submit" disabled={busy || available.length === 0}>
            {busy ? t('Adding…') : t('Add')}
          </Button>
        </div>
      </form>
    </Dialog>
  );
}
