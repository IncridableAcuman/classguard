import { api } from '../api/endpoints';
import { describeError } from '../api/client';
import { useLoad } from '../components/useLoad';
import { useEvery } from '../components/useEvery';
import { ErrorState, Loading } from '../components/States';
import { MODE_LABEL } from './SiteRulesPage';
import { WEEKDAYS } from './TimetableSection';
import { Card } from '../components/ui/card';
import { useAuth } from '../auth/AuthContext';
import { LEVEL_LABEL, LevelPicker, setLabel } from './RuleLevelsPage';

const REASON: Record<string, string> = {
  nearest: 'applies',
  lower_priority: 'lower group priority',
};

/**
 * The website rules this computer gets (classroom track C-4): the same content the agent receives signed from
 * GET /agent/v1/rules, its checksum and the signing key, and whether the computer reports them as applied (C-6).
 */
export function EffectiveRulesSection({ deviceId }: { deviceId: string }) {
  const { can } = useAuth();
  const rules = useLoad((signal) => api.effectiveRules(deviceId, signal), [deviceId]);
  // Map 7.9: the published rule sets for the computer's own exception.
  const sets = useLoad((signal) => (can('policy.manage') ? api.siteRules(signal) : Promise.resolve(null)), []);
  // C-6: whether the computer applies these rules, refreshed every 15 s while the page is visible.
  useEvery(15_000, rules.reload);
  const r = rules.data;

  return (
    <Card as="section" className="mt-5" aria-labelledby="effective-rules-title">
      <h2 id="effective-rules-title">Website rules on this computer</h2>
      {rules.loading && !r ? (
        <Loading label="Loading website rules" />
      ) : rules.error ? (
        <ErrorState message={describeError(rules.error)} onRetry={rules.reload} />
      ) : r ? (
        <>
          {r.content.room === null && !r.content.outsideLessons ? (
            <p className="text-muted-foreground">This computer is in no room and no other level gives it rules.</p>
          ) : (
            <dl className="details">
              <dt>Room</dt>
              {/* Plain text: the device details above already link to the room. */}
              <dd data-testid="rules-room">{r.content.room?.name ?? 'No room'}</dd>
              <dt>Rules come from</dt>
              <dd data-testid="rules-source">
                {r.content.source
                  ? `${LEVEL_LABEL[r.content.source.level]}${r.content.source.level === 'organization' ? '' : ` ${r.content.source.name}`}`
                  : 'No level'}
              </dd>
              <dt>Outside lessons</dt>
              <dd>{r.content.outsideLessons ? describe(r, r.content.outsideLessons) : 'No website rules'}</dd>
              <dt>Lessons</dt>
              <dd>
                {r.content.lessons.length === 0 ? 'None' : (
                  <ul>
                    {r.content.lessons.map((l, i) => (
                      <li key={i}>{WEEKDAYS[l.weekday]} {l.start}–{l.end}: {describe(r, l.ruleSet)}</li>
                    ))}
                  </ul>
                )}
              </dd>
              <dt>Time zone</dt>
              <dd>{r.content.timeZone}</dd>
            </dl>
          )}
          {(r.resolution?.length ?? 0) > 1 && (
            <div data-testid="rules-resolution">
              <p className="font-medium">Why these rules (nearest level wins)</p>
              <ol className="list-decimal pl-5">
                {r.resolution!.map((step, i) => (
                  <li key={i} className={step.wins ? 'font-medium' : 'text-muted-foreground'}>
                    {LEVEL_LABEL[step.level]}{step.level === 'organization' ? '' : ` ${step.name}`}
                    {step.priority !== null ? ` (priority ${step.priority})` : ''}: {setLabel(step.ruleSet)} —{' '}
                    {REASON[step.reason] ?? `overridden by ${LEVEL_LABEL[step.reason.replace('overridden_by_', '') as keyof typeof LEVEL_LABEL]?.toLowerCase() ?? 'a nearer level'}`}
                  </li>
                ))}
              </ol>
            </div>
          )}
          {sets.data && (
            <div className="mt-3">
              <p className="font-medium">Exception for this computer</p>
              <p className="text-muted-foreground">Wins over groups, room, branch and organization, also during lessons.</p>
              <LevelPicker level="device" target={deviceId} choices={sets.data.items.filter((x) => x.currentVersion !== null)}
                current={r.resolution?.find((x) => x.level === 'device')?.ruleSet ?? null}
                disabled={false} onDone={rules.reload} label="Exception rule set of this computer" />
            </div>
          )}
          <p data-testid="rules-applied">
            {!r.signed ? null : !r.applied
              ? 'On the computer: not applied yet (the computer has not reported its rules).'
              : r.applied.current
                ? `On the computer: applied since ${new Date(r.applied.at).toLocaleString()}.`
                : `On the computer: older rules (checksum ${r.applied.checksum.slice(0, 12)}); the new ones arrive with its next heartbeat.`}
          </p>
          <p className="text-muted-foreground" data-testid="rules-signature">
            {r.signed
              ? `Signed with key ${r.keyId} · checksum ${r.checksum.slice(0, 12)}`
              : `Not signed: this server has no signing key yet, so computers do not receive rules · checksum ${r.checksum.slice(0, 12)}`}
          </p>
        </>
      ) : null}
    </Card>
  );
}

function describe(r: { content: { ruleSets: Record<string, { name: string; mode: keyof typeof MODE_LABEL; domains: string[]; pages: string[] }> } }, key: string) {
  const set = r.content.ruleSets[key];
  if (!set) return key;
  const version = key.split('/')[1];
  return `${set.name} (version ${version}, ${MODE_LABEL[set.mode].toLowerCase()}, ${set.domains.length} domain(s), ${set.pages.length} page(s))`;
}
