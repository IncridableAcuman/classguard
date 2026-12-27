import { createContext, useContext, useEffect } from 'react';
import { operationsApi, type Feature, type Maintenance } from '../api/operations';
import { dateTime } from '../format';
import { t } from '../i18n';
import { Alert } from './ui/alert';
import { useLoad } from './useLoad';

/** What the operator set (map 18.10, 18.11) as the console sees it; outside the frame nothing is turned off. */
export interface ServiceStateValue {
  maintenance: Maintenance | null;
  disabled: ReadonlySet<Feature>;
}

const EMPTY: ServiceStateValue = { maintenance: null, disabled: new Set() };
export const ServiceStateContext = createContext<ServiceStateValue>(EMPTY);

export function useServiceState(): ServiceStateValue {
  return useContext(ServiceStateContext);
}

/** Whether a feature is on for the signed-in user's organization. */
export function useFeature(feature: Feature): boolean {
  return !useServiceState().disabled.has(feature);
}

/**
 * Loads the service state for the frame and again every minute; a failed load keeps everything on. The frame puts
 * the result into {@link ServiceStateContext}.
 */
export function useLoadedServiceState(): ServiceStateValue {
  const load = useLoad((signal) => operationsApi.serviceState(signal), []);
  const { reload } = load;
  useEffect(() => {
    const timer = window.setInterval(reload, 60_000);
    return () => window.clearInterval(timer);
  }, [reload]);
  return load.data ? { maintenance: load.data.maintenance, disabled: new Set(load.data.disabledFeatures) } : EMPTY;
}

/** The banner of maintenance mode (D-223): reading works, changes are refused until it ends. */
export function MaintenanceBanner() {
  const { maintenance } = useServiceState();
  if (!maintenance) return null;
  return (
    <Alert variant="warning" className="mb-4" role="status">
      <strong>{t('Maintenance since {time}.', { time: dateTime(maintenance.since) })}</strong> {maintenance.message}{' '}
      {t('You can look at everything, but changes are not possible until it ends.')}
    </Alert>
  );
}
