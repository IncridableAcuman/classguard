import { useState } from 'react';
import { Link } from 'react-router';
import { api } from '../api/endpoints';
import { describeError } from '../api/client';
import type { ManagedSetting, PolicyResult, SettingResult } from '../api/types';
import { useLoad } from '../components/useLoad';
import { useEvery } from '../components/useEvery';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { NativeSelect } from '../components/ui/native-select';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { dateTime } from '../format';
import { settingLabel, settingValue } from '../policyText';
import { L, t } from '../i18n';

/** The SRS result terms (D-153). */
export const RESULT_LABEL: Record<SettingResult, string> = {
  applied: L('Applied'),
  failed: L('Failed'),
  not_supported: L('Not supported'),
  pending: L('Pending'),
};

const RESULT_TONE: Record<SettingResult, 'success' | 'danger' | 'neutral' | 'warning'> = {
  applied: 'success',
  failed: 'danger',
  not_supported: 'neutral',
  pending: 'warning',
};

const SETTINGS: ManagedSetting[] = ['firewall', 'screenLockMinutes'];

export function ResultBadge({ result }: { result: SettingResult }) {
  return <Badge variant={RESULT_TONE[result]}>{t(RESULT_LABEL[result])}</Badge>;
}

/**
 * The managed device settings of one computer (FR-POL-002 to FR-POL-005, D-240): the winning value of each, every
 * policy that gives it (sorted by name, with its version, D-152) and the latest result the agent reported.
 */
export function DeviceSettingsSection({ deviceId }: { deviceId: string }) {
  const rules = useLoad((signal) => api.effectiveRules(deviceId, signal), [deviceId]);
  const results = useLoad((signal) => api.deviceSettingResults(deviceId, signal), [deviceId]);
  useEvery(30_000, results.reload);
  const settings = rules.data?.content.settings ?? {};
  const byName = new Map((results.data?.items ?? []).map((r) => [r.setting, r]));
  const managed = SETTINGS.filter((s) => settings[s] !== undefined);
  // A result without a managing policy: the agent has not released the setting yet.
  const leftover = SETTINGS.filter((s) => settings[s] === undefined && byName.has(s));

  return (
    <Card as="section" className="mt-5" aria-labelledby="device-settings-title">
      <h2 id="device-settings-title">{t('Device settings from policies')}</h2>
      {(rules.loading && !rules.data) || (results.loading && !results.data) ? (
        <Loading label={t('Loading device settings')} />
      ) : rules.error || results.error ? (
        <ErrorState message={describeError(rules.error ?? results.error)}
          onRetry={() => { rules.reload(); results.reload(); }} />
      ) : managed.length === 0 && leftover.length === 0 ? (
        <p className="text-muted-foreground">{t('No policy manages a setting of this computer.')}</p>
      ) : (
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>{t('Setting')}</TableHead>
              <TableHead>{t('Value')}</TableHead>
              <TableHead>{t('From policies')}</TableHead>
              <TableHead>{t('Result on the computer')}</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {[...managed, ...leftover].map((name) => {
              const s = settings[name];
              const r = byName.get(name);
              const current = r && rules.data && r.checksum === rules.data.checksum;
              return (
                <TableRow key={name} data-testid={`setting-${name}`}>
                  <TableCell>{settingLabel(name)}</TableCell>
                  <TableCell>{s ? settingValue(name, s.value) : t('Not managed')}</TableCell>
                  <TableCell>
                    {s ? (
                      <ul className="m-0 list-none p-0">
                        {s.sources.map((src) => (
                          <li key={src.policyId}>
                            <Link to={`/policies/${src.policyId}`}>{src.name}</Link>{' '}
                            <span className="text-muted-foreground">{t('version {version}', { version: src.version })}</span>
                          </li>
                        ))}
                      </ul>
                    ) : t('None: the computer puts the original value back')}
                  </TableCell>
                  <TableCell>
                    {r ? (
                      <div className="flex flex-col gap-0.5">
                        <span><ResultBadge result={r.result} /> <span className="text-muted-foreground text-xs">{dateTime(r.time)}</span></span>
                        {r.reason && <span className="text-sm">{r.reason}</span>}
                        {!current && s && <span className="text-muted-foreground text-xs">{t('For older rules; the current ones are not reported yet.')}</span>}
                      </div>
                    ) : (
                      <ResultBadge result="pending" />
                    )}
                  </TableCell>
                </TableRow>
              );
            })}
          </TableBody>
        </Table>
      )}
    </Card>
  );
}

/** Results of a policy on its computers (FR-POL-004, D-240, D-153), with a filter by result. */
export function PolicyResultsCard({ policyId }: { policyId: string }) {
  const [filter, setFilter] = useState<SettingResult | null>(null);
  const [more, setMore] = useState<PolicyResult[]>([]);
  const [next, setNext] = useState<string | null | undefined>(undefined);
  const [busy, setBusy] = useState(false);
  const [moreError, setMoreError] = useState<unknown>(null);
  const page = useLoad((signal) => api.policyResults(policyId, filter, null, signal), [policyId, filter]);

  function choose(value: SettingResult | null) {
    setMore([]);
    setNext(undefined);
    setMoreError(null);
    setFilter(value);
  }
  const p = page.data;
  const items = [...(p?.items ?? []), ...more];
  const cursor = next === undefined ? p?.nextCursor ?? null : next;

  async function loadMore() {
    if (!cursor) return;
    setBusy(true);
    setMoreError(null);
    try {
      const answer = await api.policyResults(policyId, filter, cursor);
      setMore((m) => [...m, ...answer.items]);
      setNext(answer.nextCursor);
    } catch (e) {
      setMoreError(e);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card as="section" className="mt-5" aria-labelledby="results-title">
      <div className="flex flex-wrap items-end justify-between gap-2">
        <h2 id="results-title">{t('Results on computers')}</h2>
        <label className="flex flex-col gap-1.5 text-sm font-medium">
          {t('Result')}
          <NativeSelect value={filter ?? ''} onChange={(e) => choose((e.target.value || null) as SettingResult | null)}>
            <option value="">{t('All results')}</option>
            {(Object.keys(RESULT_LABEL) as SettingResult[]).map((r) => <option key={r} value={r}>{t(RESULT_LABEL[r])}</option>)}
          </NativeSelect>
        </label>
      </div>
      {page.loading && !p ? (
        <Loading label={t('Loading results')} />
      ) : page.error ? (
        <ErrorState message={describeError(page.error)} onRetry={page.reload} />
      ) : items.length === 0 ? (
        <EmptyState title={filter ? t('No computer with this result') : t('No computer gets this policy yet')}>
          {t('Computers of the assigned groups appear here once the policy has a published version with a managed setting.')}
        </EmptyState>
      ) : (
        <>
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>{t('Computer')}</TableHead>
                <TableHead>{t('Setting')}</TableHead>
                <TableHead>{t('Result')}</TableHead>
                <TableHead>{t('Version')}</TableHead>
                <TableHead>{t('Reported')}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {items.map((i) => (
                <TableRow key={`${i.deviceId}/${i.setting}`}>
                  <TableCell><Link to={`/devices/${i.deviceId}`}>{i.deviceName}</Link></TableCell>
                  <TableCell>{settingLabel(i.setting)}</TableCell>
                  <TableCell>
                    <ResultBadge result={i.result} />
                    {i.reason && <div className="text-sm">{i.reason}</div>}
                  </TableCell>
                  <TableCell>
                    {i.version === null ? '—' : i.version}
                    {i.version !== null && p && i.version < p.currentVersion && (
                      <span className="text-muted-foreground text-xs"> {t('(not the current version yet)')}</span>
                    )}
                  </TableCell>
                  <TableCell>{i.time ? dateTime(i.time) : '—'}</TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
          {moreError !== null && <ErrorState message={describeError(moreError)} onRetry={loadMore} />}
          {cursor && <Button variant="outline" className="mt-3" disabled={busy} onClick={loadMore}>{t('Show more')}</Button>}
        </>
      )}
    </Card>
  );
}
