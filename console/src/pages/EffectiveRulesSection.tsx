import { api } from '../api/endpoints';
import { describeError } from '../api/client';
import { useLoad } from '../components/useLoad';
import { useEvery } from '../components/useEvery';
import { ErrorState, Loading } from '../components/States';
import { MODE_LABEL } from './SiteRulesPage';
import { WEEKDAYS } from './TimetableSection';
import { Card } from '../components/ui/card';

/**
 * The website rules this computer gets (classroom track C-4): the same content the agent receives signed from
 * GET /agent/v1/rules, its checksum and the signing key, and whether the computer reports them as applied (C-6).
 */
export function EffectiveRulesSection({ deviceId }: { deviceId: string }) {
  const rules = useLoad((signal) => api.effectiveRules(deviceId, signal), [deviceId]);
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
          {r.content.room === null ? (
            <p className="text-muted-foreground">This computer is in no room, so it gets no website rules.</p>
          ) : (
            <dl className="details">
              <dt>Room</dt>
              {/* Plain text: the device details above already link to the room. */}
              <dd data-testid="rules-room">{r.content.room.name}</dd>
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
