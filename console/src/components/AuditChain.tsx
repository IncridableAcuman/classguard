import { useState } from 'react';
import { describeError, request } from '../api/client';
import { dateTime } from '../format';
import { useLoad } from './useLoad';
import { ErrorState, Loading } from './States';
import { Alert } from './ui/alert';
import { Button } from './ui/button';
import { Card } from './ui/card';
import { L, t } from '../i18n';

/** GET /api/v1/audit-chain (FR-AUD-002 main flow 5). */
export interface AuditChainHead { position: number; value: string; lastRecordAt: string | null }

/** GET /api/v1/platform/audit-check (FR-AUD-002 alternative flow). */
export interface AuditCheck {
  checkedAt: string | null;
  result: 'success' | 'failed' | null;
  details: Record<string, string>;
  lastOutsideSaveAt: string | null;
  lastOutsideSaveResult: 'success' | 'failed' | null;
  warnings: string[];
}

/**
 * For owners: the present value of the organization's audit chain, to copy and keep outside ClassGuard. A later
 * comparison with a kept copy shows whether older records were changed, even by the operator of the service.
 */
export function AuditChainCard() {
  const head = useLoad((signal) => request<AuditChainHead>('/api/v1/audit-chain', { signal }), []);
  const [copied, setCopied] = useState(false);

  async function copy(value: string, position: number) {
    try {
      await navigator.clipboard.writeText(`ClassGuard audit chain, position ${position}: ${value}`);
      setCopied(true);
    } catch {
      setCopied(false);
    }
  }

  return (
    <Card as="section" className="mb-5" aria-labelledby="audit-chain-title">
      <h2 id="audit-chain-title">{t('Audit chain value')}</h2>
      {head.loading && !head.data ? (
        <Loading label={t('Loading the audit chain value')} />
      ) : head.error ? (
        <ErrorState message={describeError(head.error)} onRetry={head.reload} />
      ) : head.data ? (
        <>
          <p className="text-muted-foreground">
            {t('Every record is linked to the one before. Copy this value now and then and keep it outside ClassGuard: if an older record is ever changed or removed, the value will no longer match.')}
          </p>
          <p>
            {t('Position')} <strong data-testid="chain-position">{head.data.position}</strong>
            {head.data.lastRecordAt && <> · {t('newest record {time}', { time: dateTime(head.data.lastRecordAt) })}</>}
          </p>
          <code className="block break-all rounded bg-muted px-3 py-2 font-mono text-xs" data-testid="chain-value">
            {head.data.value}
          </code>
          <div className="mt-3 flex items-center gap-3">
            <Button variant="outline" onClick={() => copy(head.data!.value, head.data!.position)}>{t('Copy value')}</Button>
            {copied && <span role="status" className="text-sm text-muted-foreground">{t('Copied.')}</span>}
          </div>
        </>
      ) : null}
    </Card>
  );
}

const WARNINGS: Record<string, string> = {
  check_missing: L('The daily check has not run in the last two days.'),
  check_failed: L('The last check found a problem in the audit records.'),
  outside_not_configured: L('Chain values are not saved outside the database (classguard.audit.anchor-directory).'),
  outside_save_failed: L('The last save of chain values outside the database failed.'),
};

/** For the Platform Operator: the last daily check of all audit chains, with its warnings. */
export function AuditCheckCard() {
  const check = useLoad((signal) => request<AuditCheck>('/api/v1/platform/audit-check', { signal }), []);
  const data = check.data;
  const problems = data ? Object.entries(data.details).filter(([k]) => k.startsWith('problem_')) : [];
  return (
    <Card as="section" className="mb-5" aria-labelledby="audit-check-title">
      <h2 id="audit-check-title">{t('Audit chain check')}</h2>
      {check.loading && !data ? (
        <Loading label={t('Loading the audit check')} />
      ) : check.error ? (
        <ErrorState message={describeError(check.error)} onRetry={check.reload} />
      ) : data ? (
        <>
          <p>
            {data.checkedAt
              ? <>{t('Last check {time}:', { time: dateTime(data.checkedAt) })}{' '}
                <strong>{data.result === 'success' ? t('passed') : t('failed')}</strong>
                {data.details.chains && <> · {t('{chains} chains, {records} records, {compared} outside values compared', {
                  chains: data.details.chains,
                  records: data.details.records ?? '',
                  compared: data.details.outside_compared ?? '',
                })}</>}</>
              : t('No check has run yet.')}
          </p>
          <p className="text-muted-foreground">
            {t('Last outside save: {time}', { time: data.lastOutsideSaveAt ? dateTime(data.lastOutsideSaveAt) : t('never') })}
          </p>
          {data.warnings.map((w) => (
            <Alert key={w} variant={w === 'check_failed' ? 'destructive' : 'warning'}>{WARNINGS[w] ? t(WARNINGS[w]) : w}</Alert>
          ))}
          {problems.length > 0 && (
            <ul className="font-mono text-xs" aria-label={t('Problems found')}>
              {problems.map(([k, v]) => <li key={k}>{v}</li>)}
            </ul>
          )}
        </>
      ) : null}
    </Card>
  );
}
