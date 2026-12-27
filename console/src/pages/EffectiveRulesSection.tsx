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
import { L, locale, t } from '../i18n';

const REASON: Record<string, string> = {
  nearest: L('applies'),
  lower_priority: L('lower group priority'),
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
      <h2 id="effective-rules-title">{t('Website rules on this computer')}</h2>
      {rules.loading && !r ? (
        <Loading label={t('Loading website rules')} />
      ) : rules.error ? (
        <ErrorState message={describeError(rules.error)} onRetry={rules.reload} />
      ) : r ? (
        <>
          {r.content.room === null && !r.content.outsideLessons ? (
            <p className="text-muted-foreground">{t('This computer is in no room and no other level gives it rules.')}</p>
          ) : (
            <dl className="details">
              <dt>{t('Room')}</dt>
              {/* Plain text: the device details above already link to the room. */}
              <dd data-testid="rules-room">{r.content.room?.name ?? t('No room')}</dd>
              <dt>{t('Rules come from')}</dt>
              <dd data-testid="rules-source">
                {r.content.source
                  ? `${t(LEVEL_LABEL[r.content.source.level])}${r.content.source.level === 'organization' ? '' : ` ${r.content.source.name}`}`
                  : t('No level')}
              </dd>
              <dt>{t('Outside lessons')}</dt>
              <dd>{r.content.outsideLessons ? describe(r, r.content.outsideLessons) : t('No website rules')}</dd>
              <dt>{t('Lessons')}</dt>
              <dd>
                {r.content.lessons.length === 0 ? t('None') : (
                  <ul>
                    {r.content.lessons.map((l, i) => (
                      <li key={i}>{t(WEEKDAYS[l.weekday] ?? '')} {l.start}–{l.end}: {describe(r, l.ruleSet)}</li>
                    ))}
                  </ul>
                )}
              </dd>
              <dt>{t('Time zone')}</dt>
              <dd>{r.content.timeZone}</dd>
            </dl>
          )}
          {(r.resolution?.length ?? 0) > 1 && (
            <div data-testid="rules-resolution">
              <p className="font-medium">{t('Why these rules (nearest level wins)')}</p>
              <ol className="list-decimal pl-5">
                {r.resolution!.map((step, i) => (
                  <li key={i} className={step.wins ? 'font-medium' : 'text-muted-foreground'}>
                    {t(LEVEL_LABEL[step.level])}{step.level === 'organization' ? '' : ` ${step.name}`}
                    {step.priority !== null ? ` ${t('(priority {priority})', { priority: step.priority })}` : ''}: {setLabel(step.ruleSet)} —{' '}
                    {REASON[step.reason] ? t(REASON[step.reason]!) : overriddenBy(step.reason)}
                  </li>
                ))}
              </ol>
            </div>
          )}
          {sets.data && (
            <div className="mt-3">
              <p className="font-medium">{t('Exception for this computer')}</p>
              <p className="text-muted-foreground">{t('Wins over groups, room, branch and organization, also during lessons.')}</p>
              <LevelPicker level="device" target={deviceId} choices={sets.data.items.filter((x) => x.currentVersion !== null)}
                current={r.resolution?.find((x) => x.level === 'device')?.ruleSet ?? null}
                disabled={false} onDone={rules.reload} label={t('Exception rule set of this computer')} />
            </div>
          )}
          <p data-testid="rules-applied">
            {!r.signed ? null : !r.applied
              ? t('On the computer: not applied yet (the computer has not reported its rules).')
              : r.applied.current
                ? t('On the computer: applied since {time}.', { time: new Date(r.applied.at).toLocaleString(locale()) })
                : t('On the computer: older rules (checksum {checksum}); the new ones arrive at its next contact with the server.', { checksum: r.applied.checksum.slice(0, 12) })}
          </p>
          <p className="text-muted-foreground" data-testid="rules-signature">
            {r.signed
              ? t('Signed with key {key} · checksum {checksum}', { key: r.keyId ?? '', checksum: r.checksum.slice(0, 12) })
              : t('Not signed: this server has no signing key yet, so computers do not receive rules · checksum {checksum}', { checksum: r.checksum.slice(0, 12) })}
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
  return t('{name} (version {version}, {mode}, {domains} domain(s), {pages} page(s))', {
    name: set.name,
    version: version ?? '',
    mode: t(MODE_LABEL[set.mode]).toLowerCase(),
    domains: set.domains.length,
    pages: set.pages.length,
  });
}

function overriddenBy(reason: string) {
  const label = LEVEL_LABEL[reason.replace('overridden_by_', '') as keyof typeof LEVEL_LABEL];
  return label ? t('overridden by {level}', { level: t(label).toLowerCase() }) : t('overridden by a nearer level');
}
