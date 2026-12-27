import { useState } from 'react';
import { describeError } from '../api/client';
import { FEATURES, operationsApi, type Feature } from '../api/operations';
import { Dialog } from '../components/Dialog';
import { ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { useLoad } from '../components/useLoad';
import { Button } from '../components/ui/button';
import { Checkbox } from '../components/ui/checkbox';
import { t } from '../i18n';

/**
 * Map 18.11 (D-224): the product areas of one organization, each turned on or off at once. A turned-off area
 * disappears from the organization's console and its routes answer 403. Every change is in the platform log.
 */
export function OrganizationFeaturesDialog({ organization, onClose }: {
  organization: { id: string; name: string };
  onClose: () => void;
}) {
  const toast = useToast();
  const load = useLoad((signal) => operationsApi.features(organization.id, signal), [organization.id]);
  const [busy, setBusy] = useState<Feature | null>(null);
  const enabled = new Map((load.data?.features ?? []).map((f) => [f.feature, f.enabled]));

  async function toggle(feature: Feature, on: boolean) {
    setBusy(feature);
    try {
      await operationsApi.setFeature(organization.id, feature, on);
      const label = FEATURES.find((f) => f.value === feature)?.label ?? feature;
      const vars = { feature: t(label), name: organization.name };
      toast('success', on ? t('{feature}: on for {name}.', vars) : t('{feature}: off for {name}.', vars));
    } catch (failure) {
      toast('error', describeError(failure));
    } finally {
      setBusy(null);
      load.reload();
    }
  }

  return (
    <Dialog title={t('Features of {name}', { name: organization.name })} onClose={onClose} busy={busy !== null}>
      {load.loading && !load.data ? (
        <Loading label={t('Loading features')} />
      ) : load.error ? (
        <ErrorState message={describeError(load.error)} onRetry={load.reload} />
      ) : (
        <ul className="space-y-3" aria-label={t('Features')}>
          {FEATURES.map((f) => (
            <li key={f.value}>
              <label className="flex items-start gap-3">
                <Checkbox
                  checked={enabled.get(f.value) ?? true}
                  disabled={busy !== null}
                  onChange={(e) => toggle(f.value, e.target.checked)}
                />
                <span>
                  <span className="font-medium">{t(f.label)}</span>
                  <span className="block text-sm text-muted-foreground">{t(f.hint)}</span>
                </span>
              </label>
            </li>
          ))}
        </ul>
      )}
      <div className="mt-6 flex justify-end">
        <Button variant="outline" onClick={onClose}>{t('Close')}</Button>
      </div>
    </Dialog>
  );
}
