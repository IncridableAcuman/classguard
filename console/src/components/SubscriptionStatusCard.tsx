import { Badge } from './ui/badge';
import { Card } from './ui/card';
import { dateTime } from '../format';
import { t } from '../i18n';
import { STATE_BADGE, STATE_LABEL, planLabel, type SubscriptionStatus } from '../api/subscriptions';

/** The computers counted against the limit, as text and a bar (map 17.3, 17.9). */
export function UsageBar({ used, limit }: { used: number; limit: number | null }) {
  if (limit == null) return <span className="text-sm">{t('{count} computers, no limit', { count: used })}</span>;
  const share = limit === 0 ? 100 : Math.min(100, Math.round((used / limit) * 100));
  const tone = used >= limit ? 'bg-destructive' : share >= 90 ? 'bg-warning' : 'bg-success';
  const label = t('{used} of {limit} computers', { used, limit });
  return (
    <div className="min-w-32">
      <div className="text-sm">{label}</div>
      <div className="mt-1 h-1.5 w-full rounded-full bg-muted" role="meter" aria-valuemin={0} aria-valuemax={limit}
        aria-valuenow={used} aria-label={label}>
        <div className={`h-1.5 rounded-full ${tone}`} style={{ width: `${share}%` }} />
      </div>
    </div>
  );
}

/** The state of one subscription: plan, end, grace and computers (map 17.2 to 17.5, 17.9). */
export function SubscriptionStatusCard({ status }: { status: SubscriptionStatus }) {
  return (
    <Card as="section" aria-label={t('Subscription state')} className="mb-5">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <h2 className="mb-0 text-lg font-semibold">{status.planName ? planLabel(status.planName) : t('No subscription')}</h2>
            {status.trial && <Badge variant="info">{t('Trial')}</Badge>}
            <Badge variant={STATE_BADGE[status.state]}>{t(STATE_LABEL[status.state])}</Badge>
          </div>
          {status.state === 'none' ? (
            <p className="text-muted-foreground mt-1 text-sm">{t('This organization has no subscription and no limit.')}</p>
          ) : (
            <dl className="mt-2 grid grid-cols-[auto_1fr] gap-x-4 gap-y-1 text-sm">
              <dt className="text-muted-foreground">{t('Started')}</dt>
              <dd>{dateTime(status.startsAt)}</dd>
              <dt className="text-muted-foreground">{t('Ends')}</dt>
              <dd>
                {dateTime(status.endsAt)}
                {status.daysLeft != null && status.daysLeft >= 0 && (
                  <span className="text-muted-foreground"> · {t('{count} days left', { count: status.daysLeft })}</span>
                )}
              </dd>
              <dt className="text-muted-foreground">{t('Closed from')}</dt>
              <dd>{dateTime(status.blockedFrom)}</dd>
            </dl>
          )}
        </div>
        <UsageBar used={status.devicesUsed} limit={status.deviceLimit} />
      </div>
    </Card>
  );
}
