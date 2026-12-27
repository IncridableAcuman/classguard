import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router';
import { TriangleAlert } from 'lucide-react';
import { api } from '../api/endpoints';
import { t } from '../i18n';

const REFRESH_MS = 60_000;

/**
 * The number of new device alerts in the header (map section 12): open, not acknowledged and not muted by the user.
 * Quiet when there are none or they cannot be loaded.
 */
export function AlertIndicator() {
  const [fresh, setFresh] = useState(0);
  const load = useCallback(() => {
    api.alerts('open').then((answer) => setFresh(answer.fresh)).catch(() => undefined);
  }, []);

  useEffect(() => {
    load();
    const timer = window.setInterval(load, REFRESH_MS);
    return () => window.clearInterval(timer);
  }, [load]);

  if (fresh === 0) return null;
  return (
    <Link to="/alerts" className="inline-flex items-center gap-1.5 rounded-full bg-warning/10 px-2.5 py-1 text-xs font-medium text-warning ring-1 ring-warning/25"
      aria-label={fresh === 1 ? t('1 new alert') : t('{count} new alerts', { count: fresh })} data-testid="alert-indicator">
      <TriangleAlert className="size-3.5" />
      {fresh}
    </Link>
  );
}
