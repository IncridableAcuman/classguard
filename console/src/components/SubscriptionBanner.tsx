import { Link } from 'react-router';
import { useAuth } from '../auth/AuthContext';
import { type SubscriptionStatus } from '../api/subscriptions';
import { dateTime } from '../format';
import { t } from '../i18n';
import { Button } from './ui/button';
import { Card } from './ui/card';

/**
 * D-285: users of an organization see when its subscription ends soon or is in its 3 days of grace, and when the
 * computers reach the limit. The owner gets a link to the subscription page. The closed console is
 * {@link SubscriptionBlocked}.
 */
export function SubscriptionBanner({ status }: { status: SubscriptionStatus | null }) {
  const { can } = useAuth();
  const s = status;
  if (!s || s.state === 'none' || s.state === 'blocked') return null;
  const full = s.deviceLimit != null && s.devicesUsed >= s.deviceLimit;
  let text: string | null = null;
  let danger = false;
  if (s.state === 'grace') {
    text = t('The subscription ended on {end}. Pay before {blocked}, otherwise the console closes until it is paid.',
      { end: dateTime(s.endsAt), blocked: dateTime(s.blockedFrom) });
    danger = true;
  } else if (s.state === 'expiring') {
    text = t('The subscription ends on {end} ({count} days left).', { end: dateTime(s.endsAt), count: s.daysLeft ?? 0 });
  } else if (full) {
    text = t('All {limit} computers of the subscription are in use. A new computer cannot enroll.', { limit: s.deviceLimit ?? 0 });
  }
  if (!text) return null;
  return (
    <div role={danger ? 'alert' : 'status'} data-print-hide data-testid="subscription-banner"
      className={`mb-4 rounded-lg border px-4 py-3 text-sm ${danger
        ? 'border-destructive/30 bg-destructive/10 text-destructive'
        : 'border-warning/30 bg-warning/10 text-foreground'}`}>
      {text}{' '}
      {can('organization.manage') && (
        <Link to="/subscription" className="font-medium underline">{t('Pay the subscription')}</Link>
      )}
    </div>
  );
}

/**
 * D-285: after the end and the 3 days of grace the console is closed for the organization's users; only the
 * subscription page stays (for the owner, to pay). Computers keep their last rules.
 */
export function SubscriptionBlocked({ status }: { status: SubscriptionStatus }) {
  const { can } = useAuth();
  const owner = can('organization.manage');
  return (
    <Card as="section" role="alert" aria-labelledby="blocked-title" data-testid="subscription-blocked"
      className="mx-auto mt-8 max-w-xl border-destructive/30 text-center">
      <h1 id="blocked-title" className="mb-2 text-xl font-semibold">{t('The subscription has ended')}</h1>
      <p className="text-muted-foreground mb-2 text-sm">
        {t('It ended on {end}. The console is closed until the subscription is paid.', { end: dateTime(status.endsAt) })}
      </p>
      <p className="text-muted-foreground mb-4 text-sm">
        {t('The computers keep the rules they have now, but nothing can be changed and no new computer can enroll.')}
      </p>
      {owner ? (
        <Button asChild><Link to="/subscription">{t('Pay the subscription')}</Link></Button>
      ) : (
        <p className="text-sm font-medium">{t('Ask the owner of your organization to pay the subscription.')}</p>
      )}
    </Card>
  );
}
