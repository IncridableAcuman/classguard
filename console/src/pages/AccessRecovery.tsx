import { useState, type FormEvent } from 'react';
import { KeyRound, LifeBuoy } from 'lucide-react';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { AccessRecovery, AccessRecoveryLost, AccessRecoveryState, ListedOrganization, RecoveryContact } from '../api/types';
import { useLoad } from '../components/useLoad';
import { ErrorState, Loading } from '../components/States';
import { Dialog } from '../components/Dialog';
import { useToast } from '../components/Toasts';
import { dateTime } from '../format';
import { Alert, FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card, CardHeader } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { NativeSelect } from '../components/ui/native-select';
import { Textarea } from '../components/ui/textarea';
import { L, t } from '../i18n';

const LOST_LABEL: Record<AccessRecoveryLost, string> = {
  password: L('Password'),
  factor: L('Second factor'),
  both: L('Password and second factor'),
};
const STATE_LABEL: Record<AccessRecoveryState, string> = {
  waiting: L('Waiting'),
  ready: L('Ready to use'),
  completed: L('Completed'),
  stopped: L('Stopped'),
  expired: L('Expired'),
};
const STATE_VARIANT: Record<AccessRecoveryState, 'warning' | 'success' | 'neutral'> = {
  waiting: 'warning',
  ready: 'warning',
  completed: 'success',
  stopped: 'neutral',
  expired: 'neutral',
};

function open(r: AccessRecovery) {
  return r.state === 'waiting' || r.state === 'ready';
}

/** One recovery as a list entry: owner, what was lost, state and times. */
function RecoveryLine({ r, action }: { r: AccessRecovery; action?: React.ReactNode }) {
  return (
    <li className="flex flex-col gap-1 border-b py-3 text-sm last:border-b-0">
      <div className="flex flex-wrap items-center gap-2">
        <strong>{r.ownerEmail}</strong>
        <span className="text-muted-foreground">— {t('lost: {what}', { what: t(LOST_LABEL[r.lost]) })}</span>
        <Badge variant={STATE_VARIANT[r.state]}>{t(STATE_LABEL[r.state])}</Badge>
        <span className="ml-auto">{action}</span>
      </div>
      <p className="text-muted-foreground">
        {t('Started {time} by {by}; reason: {reason}', { time: dateTime(r.startedAt), by: r.startedByName ?? t('the Platform Operator'), reason: r.contactNote })}
      </p>
      {r.state === 'waiting' && (
        <p>{t('Can be completed from {time} ({hours} hours of waiting).', { time: dateTime(r.earliestCompletion), hours: r.waitHours })}</p>
      )}
      {r.state === 'ready' && <p>{t('The waiting time has passed; the owner can now use the code at sign-in.')}</p>}
      {r.finishedAt && (
        <p className="text-muted-foreground">
          {r.finishedByName ? t('Finished {time} by {by}', { time: dateTime(r.finishedAt), by: r.finishedByName }) : t('Finished {time}', { time: dateTime(r.finishedAt) })}
        </p>
      )}
    </li>
  );
}

// ---------------------------------------------------------------- the Platform Operator

/**
 * Access recovery for an owner who lost the password, the second factor or both, when no other owner can help
 * (FR-IAM-006, D-247). The operator first checks the identity through the organization's recovery contact; the code is
 * shown once and works only after the waiting time. The operator never sees the organization's users: the owner is
 * named by e-mail.
 */
export function AccessRecoveryDialog({ organization, onClose }: { organization: ListedOrganization; onClose: () => void }) {
  const overview = useLoad((signal) => api.accessRecoveryOverview(organization.id, signal), [organization.id]);
  const [email, setEmail] = useState('');
  const [lost, setLost] = useState<AccessRecoveryLost>('password');
  const [note, setNote] = useState('');
  const [confirming, setConfirming] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [code, setCode] = useState<{ code: string; earliest: string; email: string } | null>(null);

  const o = overview.data;
  const contactUsable = !!o?.contact && (!o.contactUsableFrom || new Date(o.contactUsableFrom) <= new Date());

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    if (!email.trim() || !note.trim()) {
      setError(t('Enter the owner\'s e-mail address and how you checked the identity.'));
      return;
    }
    if (!confirming) {
      setConfirming(true);
      return;
    }
    setBusy(true);
    try {
      const started = await api.startAccessRecovery(organization.id, { ownerEmail: email.trim(), lost, contactNote: note.trim() });
      setCode({ code: started.code, earliest: started.earliestCompletion, email: email.trim() });
      overview.reload();
    } catch (failure) {
      setConfirming(false);
      setError(startError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog title={t('Access recovery of {name}', { name: organization.name })} onClose={onClose} busy={busy}>
      {overview.loading && !o ? (
        <Loading label={t('Loading access recovery')} />
      ) : overview.error ? (
        <ErrorState message={describeError(overview.error)} onRetry={overview.reload} />
      ) : (
        <>
          <p className="text-muted-foreground mb-3 text-sm">
            {t('Use this only when no other owner of the organization can help. Every user of the organization is told, and any owner can stop it while it waits.')}
          </p>
          <dl className="mb-4 grid grid-cols-[auto_1fr] gap-x-4 gap-y-1 text-sm">
            <dt className="text-muted-foreground">{t('Recovery contact')}</dt>
            <dd>
              {o?.contact ?? <span className="text-destructive">{t('Not recorded')}</span>}
              {o?.contact && !contactUsable && o.contactUsableFrom && (
                <span className="text-destructive"> — {t('changed recently; usable from {time}', { time: dateTime(o.contactUsableFrom) })}</span>
              )}
            </dd>
          </dl>
          {code ? (
            <div className="rounded-xl border border-warning/40 bg-warning/5 p-4 ring-4 ring-warning/10" data-testid="recovery-code-panel">
              <p className="mb-2 flex items-center gap-2 text-sm font-semibold">
                <KeyRound className="size-4 text-warning" aria-hidden="true" />
                {t('One-time recovery code for {email}', { email: code.email })}
              </p>
              <p className="font-mono text-base tracking-wider break-all" data-testid="recovery-code">{code.code}</p>
              <Alert as="p" variant="warning" className="mt-2">
                {t('Give it to the owner through the recovery contact only. It works from {time}; it is shown only this once.', { time: dateTime(code.earliest) })}
              </Alert>
              <p className="text-muted-foreground mt-2 text-xs">
                {lost === 'factor'
                  ? t('The owner signs in with the own password and types this code in place of the authenticator code, then sets up a new authenticator.')
                  : t('The owner signs in with this code as the password, then chooses an own password.')}
              </p>
            </div>
          ) : contactUsable ? (
            <form onSubmit={onSubmit} noValidate>
              <Field>
                <span>{t('E-mail address of the owner')}</span>
                <Input type="email" value={email} maxLength={254} autoComplete="off"
                  onChange={(e) => { setEmail(e.target.value); setConfirming(false); }} />
              </Field>
              <Field>
                <span>{t('What was lost')}</span>
                <NativeSelect value={lost} onChange={(e) => { setLost(e.target.value as AccessRecoveryLost); setConfirming(false); }}>
                  {(Object.keys(LOST_LABEL) as AccessRecoveryLost[]).map((k) => <option key={k} value={k}>{t(LOST_LABEL[k])}</option>)}
                </NativeSelect>
              </Field>
              <Field>
                <span>{t('How you reached the contact and checked the identity')}</span>
                <Textarea value={note} maxLength={500} rows={3} onChange={(e) => { setNote(e.target.value); setConfirming(false); }} />
              </Field>
              {confirming && (
                <Alert as="p" role="status">
                  {t('Start the recovery for {email}? Every user of the organization is told. Press Start again to confirm.', { email: email.trim() })}
                </Alert>
              )}
              {error && <FormError>{error}</FormError>}
              <div className="mt-6 flex flex-wrap justify-end gap-2">
                <Button variant="outline" onClick={onClose} disabled={busy}>{t('Cancel')}</Button>
                <Button type="submit" disabled={busy}>{busy ? t('Starting…') : confirming ? t('Start') : t('Continue')}</Button>
              </div>
            </form>
          ) : (
            <Alert as="p" variant="warning" role="status">
              {t('A recovery needs a recorded recovery contact that was not changed in the last 7 days.')}
            </Alert>
          )}
          {o && o.items.length > 0 && (
            <section aria-labelledby="operator-recoveries-title" className="mt-5">
              <h3 id="operator-recoveries-title" className="text-sm font-semibold">{t('Recoveries')}</h3>
              <ul className="m-0 list-none p-0">{o.items.map((r) => <RecoveryLine key={r.id} r={r} />)}</ul>
            </section>
          )}
        </>
      )}
    </Dialog>
  );
}

function startError(failure: unknown): string {
  if (failure instanceof ApiError) {
    switch (failure.code) {
      case 'not_an_owner':
        return t('No active owner of this organization has this e-mail address.');
      case 'recovery_open':
        return t('A recovery of this owner is already open.');
      case 'recovery_contact_missing':
        return t('The organization has no recovery contact.');
      case 'recovery_contact_too_new':
        return t('The recovery contact was changed less than 7 days ago.');
    }
  }
  return describeError(failure);
}

// ---------------------------------------------------------------- the Owner

/** The recovery contact (FR-IAM-006, D-247): how the Platform Operator checks an owner who lost access. */
export function RecoveryContactCard() {
  const toast = useToast();
  const contact = useLoad((signal) => api.recoveryContact(signal), []);
  const [value, setValue] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (contact.loading && !contact.data) return <Loading label={t('Loading recovery contact')} />;
  if (contact.error) return <ErrorState message={describeError(contact.error)} onRetry={contact.reload} />;
  const c: RecoveryContact = contact.data!;
  const shown = value ?? c.contact ?? '';
  const pending = c.usableFrom && new Date(c.usableFrom) > new Date();

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    setBusy(true);
    try {
      const saved = await api.changeRecoveryContact(shown.trim() || null);
      contact.replace(saved);
      setValue(null);
      toast('success', t('Recovery contact saved.'));
    } catch (failure) {
      setError(describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card as="section" aria-labelledby="recovery-contact-title" className="mt-5">
      <CardHeader><h2 id="recovery-contact-title">{t('Recovery contact')}</h2></CardHeader>
      <p className="text-muted-foreground mb-3 text-sm">
        {t('If every owner loses access, the Platform Operator checks the identity through this contact (for example a phone number and a name) before an access recovery. A changed contact is used only 7 days later.')}
      </p>
      {pending && (
        <Alert as="p" variant="warning" role="status" className="mb-3">
          {t('Changed recently: it is used from {time}.', { time: dateTime(c.usableFrom!) })}
        </Alert>
      )}
      <form onSubmit={onSubmit} noValidate className="flex flex-wrap items-end gap-2">
        <Field className="min-w-64 flex-1">
                <span>{t('Contact')}</span>
          <Input value={shown} maxLength={500} onChange={(e) => setValue(e.target.value)} />
        </Field>
        <Button type="submit" disabled={busy || shown.trim() === (c.contact ?? '')}>{busy ? t('Saving…') : t('Save')}</Button>
      </form>
      {error && <FormError>{error}</FormError>}
    </Card>
  );
}

/** Access recoveries of the organization: any owner may stop an open one (FR-IAM-006/3). */
export function AccessRecoveriesCard() {
  const toast = useToast();
  const list = useLoad((signal) => api.accessRecoveries(signal), []);
  const [busy, setBusy] = useState<string | null>(null);
  const items = list.data?.items ?? [];

  async function stop(r: AccessRecovery) {
    setBusy(r.id);
    try {
      await api.stopAccessRecovery(r.id);
      toast('success', t('The access recovery of {email} was stopped.', { email: r.ownerEmail }));
    } catch (failure) {
      toast('error', describeError(failure));
    } finally {
      setBusy(null);
      list.reload();
    }
  }

  if (list.loading && !list.data) return null;
  if (list.error) return <ErrorState message={describeError(list.error)} onRetry={list.reload} />;
  if (items.length === 0) return null;
  return (
    <Card as="section" aria-labelledby="access-recoveries-title" className="mt-5">
      <CardHeader>
        <h2 id="access-recoveries-title" className="flex items-center gap-2">
          <LifeBuoy className="size-4" aria-hidden="true" />{t('Access recoveries')}
        </h2>
      </CardHeader>
      {items.some(open) && (
        <Alert as="p" variant="warning" role="status" className="mb-2">
          {t('If you did not expect this recovery, stop it: nobody can use it then.')}
        </Alert>
      )}
      <ul className="m-0 list-none p-0">
        {items.map((r) => (
          <RecoveryLine key={r.id} r={r} action={open(r) && (
            <Button size="sm" variant="destructive" disabled={busy === r.id} onClick={() => stop(r)}
              aria-label={t('Stop the access recovery of {email}', { email: r.ownerEmail })}>
              {t('Stop')}
            </Button>
          )} />
        ))}
      </ul>
    </Card>
  );
}
