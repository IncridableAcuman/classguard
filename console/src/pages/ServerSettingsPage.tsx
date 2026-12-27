import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { L, t } from '../i18n';
import { ApiError, describeError } from '../api/client';
import { operationsApi, type Language, type ServiceSettings } from '../api/operations';
import { useAuth } from '../auth/AuthContext';
import { ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { useLoad } from '../components/useLoad';
import { dateTime } from '../format';
import { Alert, FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { NativeSelect } from '../components/ui/native-select';
import { PageActions, PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { Textarea } from '../components/ui/textarea';

/** Each language in its own name, as the language switcher shows them; not translated. */
const LANGUAGES: [Language, string][] = [['uz', "O'zbekcha"], ['ru', 'Русский'], ['en', 'English']];

const FIELD_LABELS: Record<string, string> = {
  supportName: L('Support name'),
  supportEmail: L('E-mail'),
  supportPhone: L('Phone'),
  supportLink: L('Web or Telegram link'),
  announcementMessage: L('Announcement'),
  announcementLevel: L('Kind'),
  announcementUntil: L('Shown until'),
  defaultLanguage: L('Language of new organizations'),
  revision: L('Settings'),
};

/** "2027-01-10T10:00:00Z" → the browser's local "2027-01-10T15:00" for datetime-local, and back. */
function toLocalInput(iso: string | null): string {
  if (!iso) return '';
  const d = new Date(iso);
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

/**
 * Map 18.1 (D-268): the server-wide settings of the Platform Operator: the support contact on the sign-in page and
 * in the console, an announcement for every signed-in user, the language of new organizations, and the startup
 * settings of this server (read only).
 */
export function ServerSettingsPage() {
  const load = useLoad((signal) => operationsApi.settings(signal), []);
  const { can } = useAuth();
  const v = load.data;
  return (
    <section aria-labelledby="server-settings-title">
      <PageHeader>
        <div>
          <h1 id="server-settings-title">{t('Server settings')}</h1>
          <p className="text-muted-foreground">
            {t('Settings for the whole service. Changes take effect within a few seconds, without a restart.')}
          </p>
        </div>
        <PageActions>
          <Button variant="outline" asChild><Link to="/operations">{t('Operations')}</Link></Button>
        </PageActions>
      </PageHeader>
      {load.loading && !v ? (
        <Loading label={t('Loading the server settings')} />
      ) : load.error && !v ? (
        <ErrorState message={describeError(load.error)} onRetry={load.reload} />
      ) : v ? (
        <>
          <SettingsForm key={v.revision} settings={v} manage={can('org.manage')} onSaved={load.reload} />
          <StartupCard settings={v} />
        </>
      ) : null}
    </section>
  );
}

function SettingsForm({ settings, manage, onSaved }: { settings: ServiceSettings; manage: boolean; onSaved: () => void }) {
  const toast = useToast();
  const [supportName, setSupportName] = useState(settings.support.name ?? '');
  const [email, setEmail] = useState(settings.support.email ?? '');
  const [phone, setPhone] = useState(settings.support.phone ?? '');
  const [link, setLink] = useState(settings.support.link ?? '');
  const [message, setMessage] = useState(settings.announcement?.message ?? '');
  const [level, setLevel] = useState<'info' | 'warning'>(settings.announcement?.level ?? 'info');
  const [until, setUntil] = useState(toLocalInput(settings.announcement?.until ?? null));
  const [language, setLanguage] = useState<Language>(settings.defaultLanguage);
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);


  const ended = settings.announcement?.until ? Date.parse(settings.announcement.until) <= Date.now() : false;

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (link.trim() && !/^https:\/\/\S+$/.test(link.trim())) {
      setProblem(t('The link must start with https://.'));
      return;
    }
    if (message.trim() && until && new Date(until).getTime() <= Date.now()) {
      setProblem(t('The end of the announcement must be in the future.'));
      return;
    }
    setProblem(null);
    setBusy(true);
    try {
      await operationsApi.changeSettings({
        support: { name: supportName, email, phone, link },
        announcement: message.trim()
          ? { message, level, until: until ? new Date(until).toISOString() : null }
          : null,
        defaultLanguage: language,
        revision: settings.revision,
      });
      toast('success', t('Settings saved.'));
      onSaved();
    } catch (failure) {
      if (failure instanceof ApiError && failure.status === 409) {
        setProblem(t('Someone changed the settings meanwhile. Load them again to see the new values.'));
      } else if (failure instanceof ApiError && failure.status === 422 && failure.field) {
        setProblem(t('Check this field: {field}.', { field: t(FIELD_LABELS[failure.field] ?? failure.field) }));
      } else {
        setProblem(describeError(failure));
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <form onSubmit={onSubmit} noValidate aria-label={t('Server settings')}>
      <fieldset disabled={!manage || busy} className="contents">
        <Card as="section" className="mb-5" aria-labelledby="support-title">
          <h2 id="support-title">{t('Support contact')}</h2>
          <p className="text-muted-foreground text-sm">
            {t('Shown on the sign-in page and on every user’s profile page. Leave a field empty to hide it.')}
          </p>
          <div className="grid gap-x-4 sm:grid-cols-2">
            <Field>
              <span>{t('Support name')}</span>
              <Input value={supportName} maxLength={200} placeholder={t('For example: ClassGuard help desk')}
                onChange={(e) => setSupportName(e.target.value)} />
            </Field>
            <Field>
              <span>{t('E-mail')}</span>
              <Input type="email" value={email} maxLength={254} onChange={(e) => setEmail(e.target.value)} />
            </Field>
            <Field>
              <span>{t('Phone')}</span>
              <Input type="tel" value={phone} maxLength={30} placeholder="+998 71 200-00-00"
                onChange={(e) => setPhone(e.target.value)} />
            </Field>
            <Field>
              <span>{t('Web or Telegram link')}</span>
              <Input type="url" value={link} maxLength={300} placeholder="https://t.me/…"
                onChange={(e) => setLink(e.target.value)} />
            </Field>
          </div>
        </Card>

        <Card as="section" className="mb-5" aria-labelledby="announcement-title">
          <h2 id="announcement-title">{t('Announcement')}</h2>
          <p className="text-muted-foreground text-sm">
            {t('A banner for every signed-in user of every organization. Unlike maintenance mode it blocks nothing. Leave the text empty to remove it.')}
          </p>
          {ended && <Alert variant="info" className="mb-3">{t('This announcement has ended and is no longer shown.')}</Alert>}
          <Field>
            <span>{t('Text')}</span>
            <Textarea value={message} maxLength={500} rows={3} onChange={(e) => setMessage(e.target.value)} />
          </Field>
          <div className="grid gap-x-4 sm:grid-cols-2">
            <Field>
              <span>{t('Kind')}</span>
              <NativeSelect value={level} onChange={(e) => setLevel(e.target.value as 'info' | 'warning')}>
                <option value="info">{t('Information')}</option>
                <option value="warning">{t('Warning')}</option>
              </NativeSelect>
            </Field>
            <Field>
              <span>{t('Shown until')}</span>
              <Input type="datetime-local" value={until} onChange={(e) => setUntil(e.target.value)} />
            </Field>
          </div>
          <p className="text-muted-foreground text-xs">{t('Without an end it stays until you remove it.')}</p>
        </Card>

        <Card as="section" className="mb-5" aria-labelledby="language-title">
          <h2 id="language-title">{t('Language of new organizations')}</h2>
          <p className="text-muted-foreground text-sm">
            {t('The language of e-mails, reports and CSV files of an organization created from now on. Its Owner can change it later.')}
          </p>
          <Field>
            <span>{t('Language')}</span>
            <NativeSelect value={language} onChange={(e) => setLanguage(e.target.value as Language)}>
              {LANGUAGES.map(([code, label]) => <option key={code} value={code}>{label}</option>)}
            </NativeSelect>
          </Field>
        </Card>
      </fieldset>

      {problem && <FormError>{problem}</FormError>}
      <div className="mb-5 flex flex-wrap items-center gap-3">
        {manage && <Button type="submit" disabled={busy}>{t('Save')}</Button>}
        <p className="text-muted-foreground text-xs">
          {settings.changedAt
            ? t('Last changed {time} by {name}.', { time: dateTime(settings.changedAt), name: settings.changedByName ?? '—' })
            : t('Not changed yet.')}
        </p>
      </div>
    </form>
  );
}

function StartupCard({ settings }: { settings: ServiceSettings }) {
  return (
    <Card as="section" aria-labelledby="startup-title" data-testid="startup-settings">
      <h2 id="startup-title">{t('Startup settings')}</h2>
      <p className="text-muted-foreground text-sm">
        {t('Read from this server’s settings file at its start. They change only in that file and take effect at the next start. Secret files are only shown as set or not set.')}
      </p>
      <Table>
        <TableHeader>
          <TableRow>
            <TableHead scope="col">{t('Setting')}</TableHead>
            <TableHead scope="col">{t('Value')}</TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {settings.startup.map((e) => (
            <TableRow key={e.key}>
              <TableCell className="font-mono text-xs">{e.key}</TableCell>
              <TableCell className="font-mono text-xs break-all">
                {e.secret
                  ? <Badge variant={e.set ? 'success' : 'neutral'}>{e.set ? t('Secret file set') : t('Not set')}</Badge>
                  : e.set ? e.value : <span className="text-muted-foreground">{t('Not set')}</span>}
              </TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </Card>
  );
}
