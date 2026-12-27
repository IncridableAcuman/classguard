import { Link } from 'react-router';
import { useAuth } from '../auth/AuthContext';
import { subscriptionApi } from '../api/subscriptions';
import { dateTime } from '../format';
import { t } from '../i18n';
import { useLoad } from './useLoad';

/**
 * D-220: users of an organization see when its subscription ends soon, is in its grace period or has made the
 * console read-only, and when the computers reach the limit. The owner gets a link to the subscription page.
 */
export function SubscriptionBanner() {
  const { me, can } = useAuth();
  const member = !!me?.organization;
  const status = useLoad((signal) => (member ? subscriptionApi.own(signal).catch(() => null) : Promise.resolve(null)),
    [member]);
  const s = status.data;
  if (!s || s.state === 'none') return null;
  const full = s.deviceLimit != null && s.devicesUsed >= s.deviceLimit;
  let text: string | null = null;
  let danger = false;
  if (s.state === 'read_only') {
    text = t('The subscription has ended. The console is read-only and no new computer can enroll; enrolled computers keep their rules.');
    danger = true;
  } else if (s.state === 'grace') {
    text = t('The subscription ended on {end}. The console becomes read-only on {readOnly}.',
      { end: dateTime(s.endsAt), readOnly: dateTime(s.readOnlyFrom) });
    danger = true;
  } else if (s.state === 'expiring') {
    text = t('The subscription ends on {end} ({count} days left).', { end: dateTime(s.endsAt), count: s.daysLeft ?? 0 });
  } else if (full) {
    text = t('All {limit} computers of the plan are in use. A new computer cannot enroll.', { limit: s.deviceLimit ?? 0 });
  }
  if (!text) return null;
  return (
    <div role={danger ? 'alert' : 'status'} data-print-hide data-testid="subscription-banner"
      className={`mb-4 rounded-lg border px-4 py-3 text-sm ${danger
        ? 'border-destructive/30 bg-destructive/10 text-destructive'
        : 'border-warning/30 bg-warning/10 text-foreground'}`}>
      {text}{' '}
      {can('organization.manage') && (
        <Link to="/subscription" className="font-medium underline">{t('Renew or enter a code')}</Link>
      )}
    </div>
  );
}
