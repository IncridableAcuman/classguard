import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { OrganizationSettings } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { dateTime } from '../format';
import { L, LANGUAGES, t } from '../i18n';
import { changeOrganizationLanguage } from '../api/organizationLanguage';
import { NativeSelect } from '../components/ui/native-select';
import { Alert, FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card, CardHeader } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { PageHeader } from '../components/ui/page-header';
import { AccessRecoveriesCard, RecoveryContactCard } from './AccessRecovery';

/**
 * Settings of the own organization (map item 3.5): every user sees them; only the Owner (organization.manage) changes
 * the display name. The sign-in name never changes (D-37). The time zone of the lesson timetables is set on the
 * website rules page. D-236: the organization's language for e-mails, reports and CSV files; each person still chooses
 * the console's own language.
 */
export function OrganizationSettingsPage() {
  const { can } = useAuth();
  const owner = can('organization.manage');
  const settings = useLoad((signal) => api.organization(signal), []);
  const zone = useLoad((signal) => can('policy.read') ? api.timetableSettings(signal) : Promise.resolve(null), []);

  if (settings.loading && !settings.data) return <Loading label={t('Loading organization')} />;
  if (settings.error) return <ErrorState page message={describeError(settings.error)} onRetry={settings.reload} />;
  const s = settings.data!;

  return (
    <section aria-labelledby="organization-title">
      <PageHeader>
        <div>
          <h1 id="organization-title">{t('Organization')}</h1>
          <p className="text-muted-foreground">{t('Name and sign-in details of your organization.')}</p>
        </div>
      </PageHeader>
      {s.state === 'suspended' && (
        <Alert as="p" variant="warning" role="status" className="mb-5">
          {t('This organization is suspended by the platform operator. Its users cannot sign in until it is reactivated.')}
        </Alert>
      )}
      <Card as="section" aria-labelledby="organization-details-title">
        <CardHeader><h2 id="organization-details-title">{t('Details')}</h2></CardHeader>
        <dl className="grid grid-cols-[auto_1fr] gap-x-6 gap-y-2 text-sm">
          <dt className="text-muted-foreground">{t('Name')}</dt>
          <dd>{s.name}</dd>
          <dt className="text-muted-foreground">{t('Sign-in name')}</dt>
          <dd><code>{s.signInName}</code> <span className="text-muted-foreground">— {t('users type it when they sign in; it never changes')}</span></dd>
          <dt className="text-muted-foreground">{t('State')}</dt>
          <dd><Badge variant={s.state === 'active' ? 'success' : 'warning'}>{s.state}</Badge></dd>
          <dt className="text-muted-foreground">{t('Language of e-mails and reports')}</dt>
          <dd>{languageName(s.language)}</dd>
          <dt className="text-muted-foreground">{t('Created')}</dt>
          <dd>{dateTime(s.createdAt)}</dd>
          {zone.data && (
            <>
              <dt className="text-muted-foreground">{t('Time zone')}</dt>
              <dd>{zone.data.timeZone} <Link to="/site-rules" className="ml-1">{t('change on Website rules')}</Link></dd>
            </>
          )}
        </dl>
      </Card>
      {owner && <RenameForm settings={s} onDone={settings.replace} onStale={settings.reload} />}
      {owner && <LanguageForm key={s.revision} settings={s} onDone={settings.replace} onStale={settings.reload} />}
      {owner && <AccessRecoveriesCard />}
      {owner && <RecoveryContactCard />}
    </section>
  );
}

function RenameForm({ settings, onDone, onStale }: {
  settings: OrganizationSettings; onDone: (s: OrganizationSettings) => void; onStale: () => void;
}) {
  const toast = useToast();
  const [name, setName] = useState(settings.name);
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (!name.trim() || name !== name.trim() || name.length > 200 || /\p{Cc}/u.test(name)) {
      setProblem(t('The name has 1 to 200 characters, no control characters and no spaces at its start or end.'));
      return;
    }
    setProblem(null);
    setBusy(true);
    try {
      onDone(await api.renameOrganization(name, settings.revision));
      toast('success', t('Organization name saved.'));
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'old_revision') {
        setProblem(t('Someone else changed the organization in the meantime. The page shows the new name.'));
        onStale();
      } else {
        setProblem(describeError(failure));
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card as="form" className="mt-5" onSubmit={onSubmit} noValidate aria-label={t('Rename organization')}>
      <CardHeader><h2>{t('Change the name')}</h2></CardHeader>
      <Field>
        <span>{t('Organization name')}</span>
        <Input value={name} maxLength={200} onChange={(e) => setName(e.target.value)} aria-invalid={!!problem} />
      </Field>
      {problem && <FormError>{problem}</FormError>}
      <div className="flex justify-end">
        <Button type="submit" disabled={busy || name === settings.name}>{busy ? t('Saving…') : t('Save name')}</Button>
      </div>
    </Card>
  );
}

const languageName = (code: string) => LANGUAGES.find((l) => l.code === code)?.name ?? code;

/** D-236: the Owner chooses the language the server writes in for the whole organization. */
function LanguageForm({ settings, onDone, onStale }: {
  settings: OrganizationSettings; onDone: (s: OrganizationSettings) => void; onStale: () => void;
}) {
  const toast = useToast();
  const [language, setLanguage] = useState(settings.language);
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setProblem(null);
    setBusy(true);
    try {
      onDone(await changeOrganizationLanguage(language, settings.revision));
      toast('success', t('E-mails and reports will be written in {language}.', { language: languageName(language) }));
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'old_revision') {
        setProblem(t('Someone else changed the organization in the meantime. The page shows the new settings.'));
        onStale();
      } else {
        setProblem(describeError(failure));
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card as="form" className="mt-5" onSubmit={onSubmit} noValidate aria-labelledby="organization-language-title">
      <CardHeader>
        <div>
          <h2 id="organization-language-title">{t(L('Language of e-mails and reports'))}</h2>
          <p className="mt-1 text-sm text-muted-foreground">
            {t('Alert and report e-mails, report titles and columns and CSV files use this language. Everyone still chooses the language of their own console.')}
          </p>
        </div>
      </CardHeader>
      <Field>
        <span>{t('Language')}</span>
        <NativeSelect value={language} onChange={(e) => setLanguage(e.target.value as OrganizationSettings['language'])}>
          {LANGUAGES.map((l) => <option key={l.code} value={l.code} lang={l.code}>{l.name}</option>)}
        </NativeSelect>
      </Field>
      {problem && <FormError>{problem}</FormError>}
      <div className="flex justify-end">
        <Button type="submit" disabled={busy || language === settings.language}>
          {busy ? t('Saving…') : t('Save language')}
        </Button>
      </div>
    </Card>
  );
}
