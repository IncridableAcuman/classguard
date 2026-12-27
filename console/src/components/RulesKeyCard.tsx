import { KeyRound } from 'lucide-react';
import { request, describeError } from '../api/client';
import { useLoad } from './useLoad';
import { ErrorState } from './States';
import { Alert } from './ui/alert';
import { Badge } from './ui/badge';
import { Card } from './ui/card';
import { t } from '../i18n';

/** GET /api/v1/platform/rules-key (map 7.17, D-249). */
export interface RulesKeyStatus {
  signing: boolean;
  keyId: string | null;
  nextKeyId: string | null;
  computers: number;
  trustCurrent: number;
  trustNext: number;
  notReporting: number;
}

/**
 * The key that signs the rules and a key change under way (map 7.17, D-249): the server administrator sets the next
 * key beside the current one; every document then announces it and the agents keep it. When every computer trusts the
 * next key, the administrator makes it the current key and removes the old one.
 */
export function RulesKeyCard() {
  const load = useLoad((signal) => request<RulesKeyStatus>('/api/v1/platform/rules-key', { signal }), []);
  const s = load.data;
  if (load.error) return <ErrorState message={describeError(load.error)} onRetry={load.reload} />;
  if (!s) return null;
  const missing = s.computers - s.trustNext + s.notReporting;
  return (
    <Card as="section" aria-labelledby="rules-key-title" className="mb-5">
      <h2 id="rules-key-title" className="flex items-center gap-2">
        <KeyRound className="size-4" aria-hidden="true" />{t('Rules signing key')}
      </h2>
      {!s.signing ? (
        <p className="text-sm text-muted-foreground">{t('No rules signing key is configured: computers get no website rules.')}</p>
      ) : (
        <>
          <dl className="grid grid-cols-[auto_1fr] gap-x-6 gap-y-1 text-sm">
            <dt className="text-muted-foreground">{t('Signs now')}</dt>
            <dd><code>{s.keyId}</code></dd>
            <dt className="text-muted-foreground">{t('Next key')}</dt>
            <dd>{s.nextKeyId ? <code>{s.nextKeyId}</code> : t('none (no key change under way)')}</dd>
            <dt className="text-muted-foreground">{t('Computers seen in 7 days')}</dt>
            <dd>{s.computers}</dd>
            {s.nextKeyId && (
              <>
                <dt className="text-muted-foreground">{t('Already trust the next key')}</dt>
                <dd data-testid="rules-key-trust-next">
                  {s.trustNext} / {s.computers}{' '}
                  <Badge variant={missing === 0 ? 'success' : 'warning'}>{missing === 0 ? t('ready to switch') : t('not yet')}</Badge>
                </dd>
              </>
            )}
            {s.notReporting > 0 && (
              <>
                <dt className="text-muted-foreground">{t('Active computers that name no keys')}</dt>
                <dd>{s.notReporting}</dd>
              </>
            )}
          </dl>
          {s.nextKeyId && (
            <Alert as="p" variant={missing === 0 ? 'info' : 'warning'} className="mt-3">
              {missing === 0
                ? t('Every computer knows the next key. Make it the current key in the server settings and remove the old one; computers switch at their next rules.')
                : t('Wait until every computer trusts the next key. A computer that is switched off or runs an older agent would refuse the rules after the switch until the key is installed on it again.')}
            </Alert>
          )}
        </>
      )}
    </Card>
  );
}
