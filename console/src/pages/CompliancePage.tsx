import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { api } from '../api/endpoints';
import { describeError } from '../api/client';
import type { RulesState } from '../api/types';
import { useLoad } from '../components/useLoad';
import { useEvery } from '../components/useEvery';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { Card } from '../components/ui/card';
import { NativeSelect } from '../components/ui/native-select';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { LEVEL_LABEL } from './RuleLevelsPage';
import { L, t } from '../i18n';

const STATE_LABEL: Record<RulesState, string> = {
  current: L('Current rules'),
  outdated: L('Older rules'),
  waiting: L('Not reported yet'),
  unsigned: L('Not delivered (no signing key)'),
};

/**
 * Policy compliance (map 7.19, GET /api/v1/site-rule-compliance): every computer that can receive rules, the level
 * its rules come from, and whether it applies the current ones. Refreshed every 30 s while visible.
 */
export function CompliancePage() {
  // Map 20.2 (D-250): the dashboard links here with its branch.
  const [params] = useSearchParams();
  const [branchId, setBranchId] = useState(() => params.get('branchId') ?? '');
  const branches = useLoad((signal) => api.ruleLevels(signal), []);
  const list = useLoad((signal) => api.compliance({ branchId: branchId || undefined }, signal), [branchId]);
  useEvery(30_000, list.reload);
  const c = list.data;

  return (
    <section aria-labelledby="compliance-title">
      <PageHeader>
        <div>
          <h1 id="compliance-title">{t('Rules compliance')}</h1>
          <p className="text-muted-foreground">{t('Which computers apply the website rules they should have now.')}</p>
        </div>
      </PageHeader>
      <p className="mt-2"><Link to="/site-rule-levels">← {t('Where website rules apply')}</Link></p>
      <Card className="mt-5 flex flex-wrap items-end gap-2">
        <label className="flex flex-col gap-1.5 text-sm font-medium">
          {t('Branch')}
          <NativeSelect wrapClassName="min-w-64" value={branchId} onChange={(e) => setBranchId(e.target.value)}>
            <option value="">{t('All branches')}</option>
            {(branches.data?.branches ?? []).map((b) => <option key={b.id} value={b.id!}>{b.name}</option>)}
          </NativeSelect>
        </label>
      </Card>
      {list.loading && !c ? (
        <Loading label={t('Loading compliance')} />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : c ? (
        <>
          <ul className="mt-5 grid grid-cols-2 gap-3 md:grid-cols-4" aria-label={t('Summary')}>
            {(Object.keys(STATE_LABEL) as RulesState[]).map((state) => (
              <li key={state}>
                <Card data-testid={`summary-${state}`}>
                  <div className="text-2xl font-semibold">{c.summary[state]}</div>
                  <div className="text-muted-foreground text-sm">{t(STATE_LABEL[state])}</div>
                </Card>
              </li>
            ))}
          </ul>
          <p className="mt-3 text-muted-foreground" data-testid="compliance-rate">
            {c.total === 0 ? t('No computers.') : t('{percent}% of {count} computer(s) apply their current rules.', { percent: Math.round((c.summary.current * 100) / c.total), count: c.total })}
          </p>
          {c.items.length === 0 ? (
            <EmptyState title={t('No computers here')} />
          ) : (
            <Table wrapClassName="mt-3">
              <TableHeader>
                <TableRow>
                  <TableHead scope="col">{t('Computer')}</TableHead>
                  <TableHead scope="col">{t('Place')}</TableHead>
                  <TableHead scope="col">{t('Rules come from')}</TableHead>
                  <TableHead scope="col">{t('Rules on the computer')}</TableHead>
                  <TableHead scope="col">{t('Online')}</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {c.items.map((d) => (
                  <TableRow key={d.id}>
                    <TableCell><Link to={`/devices/${d.id}`}>{d.name}</Link></TableCell>
                    <TableCell>{d.room ? `${d.branch?.name ?? ''} · ${d.room.name}` : t('No room')}</TableCell>
                    <TableCell>
                      {d.source ? `${t(LEVEL_LABEL[d.source.level])}${d.source.level === 'organization' ? '' : ` ${d.source.name}`}: ${d.source.ruleSet?.name ?? ''}` : t('No rules')}
                    </TableCell>
                    <TableCell data-testid={`rules-${d.id}`}>{t(STATE_LABEL[d.rules])}</TableCell>
                    <TableCell>{d.online ? t('Online') : t('Offline')}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          )}
        </>
      ) : null}
    </section>
  );
}
