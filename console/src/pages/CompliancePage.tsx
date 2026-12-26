import { useState } from 'react';
import { Link } from 'react-router';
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

const STATE_LABEL: Record<RulesState, string> = {
  current: 'Current rules',
  outdated: 'Older rules',
  waiting: 'Not reported yet',
  unsigned: 'Not delivered (no signing key)',
};

/**
 * Policy compliance (map 7.19, GET /api/v1/site-rule-compliance): every computer that can receive rules, the level
 * its rules come from, and whether it applies the current ones. Refreshed every 30 s while visible.
 */
export function CompliancePage() {
  const [branchId, setBranchId] = useState('');
  const branches = useLoad((signal) => api.ruleLevels(signal), []);
  const list = useLoad((signal) => api.compliance({ branchId: branchId || undefined }, signal), [branchId]);
  useEvery(30_000, list.reload);
  const c = list.data;

  return (
    <section aria-labelledby="compliance-title">
      <PageHeader>
        <div>
          <h1 id="compliance-title">Rules compliance</h1>
          <p className="text-muted-foreground">Which computers apply the website rules they should have now.</p>
        </div>
      </PageHeader>
      <p className="mt-2"><Link to="/site-rule-levels">← Where website rules apply</Link></p>
      <Card className="mt-5 flex flex-wrap items-end gap-2">
        <label className="flex flex-col gap-1.5 text-sm font-medium">
          Branch
          <NativeSelect wrapClassName="min-w-64" value={branchId} onChange={(e) => setBranchId(e.target.value)}>
            <option value="">All branches</option>
            {(branches.data?.branches ?? []).map((b) => <option key={b.id} value={b.id!}>{b.name}</option>)}
          </NativeSelect>
        </label>
      </Card>
      {list.loading && !c ? (
        <Loading label="Loading compliance" />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : c ? (
        <>
          <ul className="mt-5 grid grid-cols-2 gap-3 md:grid-cols-4" aria-label="Summary">
            {(Object.keys(STATE_LABEL) as RulesState[]).map((state) => (
              <li key={state}>
                <Card data-testid={`summary-${state}`}>
                  <div className="text-2xl font-semibold">{c.summary[state]}</div>
                  <div className="text-muted-foreground text-sm">{STATE_LABEL[state]}</div>
                </Card>
              </li>
            ))}
          </ul>
          <p className="mt-3 text-muted-foreground" data-testid="compliance-rate">
            {c.total === 0 ? 'No computers.' : `${Math.round((c.summary.current * 100) / c.total)}% of ${c.total} computer(s) apply their current rules.`}
          </p>
          {c.items.length === 0 ? (
            <EmptyState title="No computers here" />
          ) : (
            <Table wrapClassName="mt-3">
              <TableHeader>
                <TableRow>
                  <TableHead scope="col">Computer</TableHead>
                  <TableHead scope="col">Place</TableHead>
                  <TableHead scope="col">Rules come from</TableHead>
                  <TableHead scope="col">Rules on the computer</TableHead>
                  <TableHead scope="col">Online</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {c.items.map((d) => (
                  <TableRow key={d.id}>
                    <TableCell><Link to={`/devices/${d.id}`}>{d.name}</Link></TableCell>
                    <TableCell>{d.room ? `${d.branch?.name ?? ''} · ${d.room.name}` : 'No room'}</TableCell>
                    <TableCell>
                      {d.source ? `${LEVEL_LABEL[d.source.level]}${d.source.level === 'organization' ? '' : ` ${d.source.name}`}: ${d.source.ruleSet?.name ?? ''}` : 'No rules'}
                    </TableCell>
                    <TableCell data-testid={`rules-${d.id}`}>{STATE_LABEL[d.rules]}</TableCell>
                    <TableCell>{d.online ? 'Online' : 'Offline'}</TableCell>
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
