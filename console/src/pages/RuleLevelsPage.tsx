import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { ListedSiteRules, RuleLevel, RuleLevelAssignment, RuleSetRef } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Input } from '../components/ui/input';
import { NativeSelect } from '../components/ui/native-select';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { L, t } from '../i18n';

export const LEVEL_LABEL: Record<RuleLevel, string> = {
  device: L('Computer exception'),
  group: L('Group'),
  room: L('Room'),
  branch: L('Branch'),
  organization: L('Whole organization'),
};

/** "Set name (version 2)" or "—". */
export function setLabel(set: RuleSetRef | null | undefined): string {
  return set ? t('{name} (version {version})', { name: set.name, version: set.version }) : '—';
}

/** A refused level change, in words. */
export function levelProblem(failure: unknown): string {
  if (failure instanceof ApiError) {
    if (failure.code === 'priority_taken') return failure.message.replace(/\.$/, '') + t('. Choose another priority (1–100).');
    if (failure.code === 'state_conflict') return t('This rule set is archived or not published. Publish a version first.');
    if (failure.code === 'invalid_value' && failure.field === 'priority') return t('A group needs a priority from 1 to 100.');
    if (failure.code === 'scope_insufficient') return t('This level needs access to the whole organization.');
  }
  return describeError(failure);
}

/** Published rule sets to choose from. */
function published(sets: ListedSiteRules[] | undefined): ListedSiteRules[] {
  return (sets ?? []).filter((s) => s.currentVersion !== null);
}

/**
 * Where website rules apply (map section 7, D-196 to D-199): the organization, its branches, groups with a priority
 * and computer exceptions. Rooms and lessons are set on the rule set and room pages. The nearest level wins.
 */
export function RuleLevelsPage() {
  const { can } = useAuth();
  const manage = can('policy.manage');
  const levels = useLoad((signal) => api.ruleLevels(signal), []);
  const sets = useLoad((signal) => api.siteRules(signal), []);
  const l = levels.data;
  const choices = published(sets.data?.items);

  return (
    <section aria-labelledby="levels-title">
      <PageHeader>
        <div>
          <h1 id="levels-title">{t('Where website rules apply')}</h1>
          <p className="text-muted-foreground">
            {t('A computer follows the nearest level that has a rule set: its own exception, then its group with the highest priority, its room (lessons first), its branch, and last the whole organization.')}
          </p>
        </div>
      </PageHeader>
      <p className="mt-2"><Link to="/site-rule-compliance">{t('See which computers apply their current rules')} →</Link></p>
      {levels.loading && !l ? (
        <Loading label={t('Loading levels')} />
      ) : levels.error ? (
        <ErrorState message={describeError(levels.error)} onRetry={levels.reload} />
      ) : l ? (
        <>
          <Card as="section" className="mt-5" aria-labelledby="org-level-title">
            <h2 id="org-level-title">{t('Whole organization')}</h2>
            <p className="text-muted-foreground">{t('Applies to every computer that no nearer level covers, also computers in no room.')}</p>
            <LevelPicker level="organization" target={null} current={l.organization} choices={choices}
              disabled={!manage} onDone={levels.reload} label={t('Rule set of the organization')} />
          </Card>

          <Card as="section" className="mt-5" aria-labelledby="branch-level-title">
            <h2 id="branch-level-title">{t('Branches')}</h2>
            {l.branches.length === 0 ? (
              <p className="text-muted-foreground">{t('No branches yet. Create them on the Structure page.')}</p>
            ) : (
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead scope="col">{t('Branch')}</TableHead>
                    <TableHead scope="col">{t('Rule set')}</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {l.branches.map((b) => (
                    <TableRow key={b.id}>
                      <TableCell>{b.name}</TableCell>
                      <TableCell>
                        <LevelPicker level="branch" target={b.id} current={b.ruleSet} choices={choices}
                          disabled={!manage} onDone={levels.reload} label={t('Rule set of branch {name}', { name: b.name })} />
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            )}
          </Card>

          <GroupsCard groups={l.groups} choices={choices} manage={manage} onDone={levels.reload} />

          <Card as="section" className="mt-5" aria-labelledby="device-level-title">
            <h2 id="device-level-title">{t('Computer exceptions')}</h2>
            <p className="text-muted-foreground">
              {t("An exception wins over every other level, also during lessons (for example the teacher's computer). Set it on the computer's page.")}
            </p>
            {l.devices.length === 0 ? (
              <p className="text-muted-foreground">{t('No exceptions.')}</p>
            ) : (
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead scope="col">{t('Computer')}</TableHead>
                    <TableHead scope="col">{t('Rule set')}</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {l.devices.map((d) => (
                    <TableRow key={d.id}>
                      <TableCell><Link to={`/devices/${d.id}`}>{d.name}</Link></TableCell>
                      <TableCell>{setLabel(d.ruleSet)}</TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            )}
          </Card>
        </>
      ) : null}
    </section>
  );
}

/** A select of published sets with Save; "No rule set" ends the assignment. */
export function LevelPicker({ level, target, current, choices, disabled, onDone, label }: {
  level: 'organization' | 'branch' | 'device';
  target: string | null;
  current: RuleSetRef | null;
  choices: ListedSiteRules[];
  disabled: boolean;
  onDone: () => void;
  label: string;
}) {
  const toast = useToast();
  const [chosen, setChosen] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const shown = chosen ?? current?.id ?? '';

  async function onSave(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await api.assignRuleLevel(level, target, shown === '' ? null : shown);
      setChosen(null);
      toast('success', shown === '' ? t('Rule set removed.') : t('Rule set saved.'));
      onDone();
    } catch (failure) {
      setError(levelProblem(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="flex flex-wrap items-end gap-2" onSubmit={onSave} aria-label={label}>
      <NativeSelect aria-label={label} wrapClassName="min-w-64" value={shown} disabled={disabled || busy}
        onChange={(e) => setChosen(e.target.value)}>
        <option value="">{t('No rule set')}</option>
        {current && !choices.some((c) => c.id === current.id) && <option value={current.id}>{setLabel(current)}</option>}
        {choices.map((c) => <option key={c.id} value={c.id}>{t('{name} (version {version})', { name: c.name, version: c.currentVersion ?? '' })}</option>)}
      </NativeSelect>
      {!disabled && (
        <Button variant="outline" type="submit" disabled={busy || shown === (current?.id ?? '')}>{t('Save')}</Button>
      )}
      {error && <FormError className="basis-full">{error}</FormError>}
    </form>
  );
}

/** Groups with a rule set and a priority (D-197): the highest priority wins; priorities are unique. */
function GroupsCard({ groups, choices, manage, onDone }: {
  groups: RuleLevelAssignment[];
  choices: ListedSiteRules[];
  manage: boolean;
  onDone: () => void;
}) {
  const toast = useToast();
  const all = useLoad((signal) => api.groups(undefined, signal), []);
  const [group, setGroup] = useState('');
  const [set, setSet] = useState('');
  const [priority, setPriority] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  // D-186: groups belong to the whole organization; a limited user gets 403 for them and sees no group card.
  if (all.error instanceof ApiError && all.error.status === 403) return null;

  async function save(groupId: string, ruleSetId: string | null, value: number | null) {
    setBusy(true);
    setError(null);
    try {
      await api.assignRuleLevel('group', groupId, ruleSetId, value);
      toast('success', ruleSetId === null ? t('Group rule set removed.') : t('Group rule set saved.'));
      setGroup('');
      setSet('');
      setPriority('');
      onDone();
    } catch (failure) {
      setError(levelProblem(failure));
    } finally {
      setBusy(false);
    }
  }

  function onAdd(event: FormEvent) {
    event.preventDefault();
    const value = Number(priority);
    if (!group || !set) {
      setError(t('Choose a group and a rule set.'));
      return;
    }
    if (!Number.isInteger(value) || value < 1 || value > 100) {
      setError(t('A group needs a priority from 1 to 100.'));
      return;
    }
    void save(group, set, value);
  }

  return (
    <Card as="section" className="mt-5" aria-labelledby="group-level-title">
      <h2 id="group-level-title">{t('Groups')}</h2>
      <p className="text-muted-foreground">
        {t("A group's rule set wins over the room and branch. When a computer is in several groups, the group with the highest priority wins; two groups cannot have the same priority.")}
      </p>
      {groups.length > 0 && (
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead scope="col">{t('Priority')}</TableHead>
              <TableHead scope="col">{t('Group')}</TableHead>
              <TableHead scope="col">{t('Rule set')}</TableHead>
              {manage && <TableHead scope="col"><span className="sr-only">{t('Actions')}</span></TableHead>}
            </TableRow>
          </TableHeader>
          <TableBody>
            {groups.map((g) => (
              <TableRow key={g.id}>
                <TableCell>{g.priority}</TableCell>
                <TableCell><Link to={`/groups/${g.id}`}>{g.name}</Link></TableCell>
                <TableCell>{setLabel(g.ruleSet)}</TableCell>
                {manage && (
                  <TableCell>
                    <Button variant="outline" size="sm" disabled={busy} onClick={() => void save(g.id!, null, null)}
                      aria-label={t('Remove rule set of group {name}', { name: g.name })}>{t('Remove')}</Button>
                  </TableCell>
                )}
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}
      {manage && (
        <form className="mt-3 flex flex-wrap items-end gap-2" onSubmit={onAdd} aria-label={t('Group rule set')} noValidate>
          <label className="flex flex-col gap-1.5 text-sm font-medium">
            {t('Group')}
            <NativeSelect value={group} onChange={(e) => setGroup(e.target.value)} disabled={busy}>
              <option value="">{t('Choose…')}</option>
              {(all.data?.items ?? []).map((g) => <option key={g.id} value={g.id}>{g.name}</option>)}
            </NativeSelect>
          </label>
          <label className="flex flex-col gap-1.5 text-sm font-medium">
            {t('Rule set')}
            <NativeSelect value={set} onChange={(e) => setSet(e.target.value)} disabled={busy}>
              <option value="">{t('Choose…')}</option>
              {choices.map((c) => <option key={c.id} value={c.id}>{t('{name} (version {version})', { name: c.name, version: c.currentVersion ?? '' })}</option>)}
            </NativeSelect>
          </label>
          <label className="flex flex-col gap-1.5 text-sm font-medium">
            {t('Priority (1–100)')}
            <Input className="w-28" type="number" min={1} max={100} value={priority}
              onChange={(e) => setPriority(e.target.value)} disabled={busy} />
          </label>
          <Button type="submit" disabled={busy}>{t('Save group rule set')}</Button>
        </form>
      )}
      {error && <FormError className="mt-2">{error}</FormError>}
    </Card>
  );
}
