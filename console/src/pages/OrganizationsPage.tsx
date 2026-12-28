import { useState, type FormEvent } from 'react';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { ListedOrganization, OrganizationKind } from '../api/types';
import { NativeSelect } from '../components/ui/native-select';
import { kindOptions } from '../organizationKinds';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { Dialog } from '../components/Dialog';
import { Pager } from '../components/Pager';
import { useToast } from '../components/Toasts';
import { FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card, CardHeader } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { Textarea } from '../components/ui/textarea';
import { PageHeader } from '../components/ui/page-header';
import { useAuth } from '../auth/AuthContext';
import { AuditCheckCard } from '../components/AuditChain';
import { OrganizationFeaturesDialog } from './OrganizationFeaturesDialog';
import { AccessRecoveryDialog } from './AccessRecovery';
import { OneTimePasswordPanel } from './UserControls';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { L, t } from '../i18n';

const SIGN_IN_NAME = /^[a-z0-9-]{3,40}$/;
const STATE_LABEL: Record<string, string> = { active: L('Active'), suspended: L('Suspended') };

/**
 * Organizations of the platform (map items 3.1 and 3.4, D-192), for the Platform Operator (org.manage): the list,
 * creating an organization with its first owner (an account with a one-time password, D-232), suspending with a reason and reactivating. The operator
 * never sees users, devices or policies of an organization (FR-IAM-007/3); every action is in the platform log.
 */
export function OrganizationsPage() {
  const [cursors, setCursors] = useState<(string | undefined)[]>([undefined]);
  const cursor = cursors[cursors.length - 1];
  const list = useLoad((signal) => api.organizations(cursor, signal), [cursor]);
  const [changing, setChanging] = useState<ListedOrganization | null>(null);
  const [features, setFeatures] = useState<ListedOrganization | null>(null);
  const [recovering, setRecovering] = useState<ListedOrganization | null>(null);
  const items = list.data?.items ?? [];
  const { can } = useAuth();

  return (
    <section aria-labelledby="organizations-title">
      <PageHeader>
        <div>
          <h1 id="organizations-title">{t('Organizations')}</h1>
          <p className="text-muted-foreground">
            {t('Customer organizations. You see their names and state only, never their users, computers or rules.')}
          </p>
        </div>
      </PageHeader>
      {can('service.view') && <AuditCheckCard />}
      <CreateOrganization onDone={list.reload} />
      {list.loading && !list.data ? (
        <Loading label={t('Loading organizations')} />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : items.length === 0 ? (
        <EmptyState title={t('No organizations yet')}>{t('Create the first organization above.')}</EmptyState>
      ) : (
        <Card>
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead scope="col">{t('Organization')}</TableHead>
                <TableHead scope="col">{t('Sign-in name')}</TableHead>
                <TableHead scope="col">{t('Computers')}</TableHead>
                <TableHead scope="col">{t('State')}</TableHead>
                <TableHead scope="col"><span className="sr-only">{t('Actions')}</span></TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {items.map((o) => (
                <TableRow key={o.id}>
                  <TableCell>{o.name}</TableCell>
                  <TableCell><code>{o.signInName}</code></TableCell>
                  <TableCell>{o.deviceCount}</TableCell>
                  <TableCell><Badge variant={o.state === 'active' ? 'success' : 'warning'}>{STATE_LABEL[o.state] ? t(STATE_LABEL[o.state]!) : o.state}</Badge></TableCell>
                  <TableCell className="flex flex-wrap gap-2">
                    <Button size="sm" variant="outline" onClick={() => setFeatures(o)} aria-label={t('Features of {name}', { name: o.name })}>
                      {t('Features…')}
                    </Button>
                    <Button size="sm" variant="outline" onClick={() => setRecovering(o)} aria-label={t('Access recovery of {name}', { name: o.name })}>
                      {t('Access recovery…')}
                    </Button>
                    <Button size="sm" variant={o.state === 'active' ? 'destructive' : 'outline'} onClick={() => setChanging(o)}
                      aria-label={o.state === 'active' ? t('Suspend {name}', { name: o.name }) : t('Reactivate {name}', { name: o.name })}>
                      {o.state === 'active' ? t('Suspend…') : t('Reactivate…')}
                    </Button>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
          <Pager
            page={cursors.length}
            hasPrevious={cursors.length > 1}
            hasNext={!!list.data?.nextCursor}
            onPrevious={() => setCursors((c) => c.slice(0, -1))}
            onNext={() => setCursors((c) => [...c, list.data?.nextCursor ?? undefined])}
          />
        </Card>
      )}
      {changing && <StateDialog organization={changing} onClose={() => setChanging(null)} onDone={list.reload} />}
      {features && <OrganizationFeaturesDialog organization={features} onClose={() => setFeatures(null)} />}
      {recovering && <AccessRecoveryDialog organization={recovering} onClose={() => setRecovering(null)} />}
    </section>
  );
}

function CreateOrganization({ onDone }: { onDone: () => void }) {
  const toast = useToast();
  const [name, setName] = useState('');
  const [signInName, setSignInName] = useState('');
  const [ownerEmail, setOwnerEmail] = useState('');
  const [ownerName, setOwnerName] = useState('');
  const [recovery, setRecovery] = useState('');
  const [kind, setKind] = useState<OrganizationKind>('school');
  const [problem, setProblem] = useState<{ field: string | null; text: string } | null>(null);
  const [issued, setIssued] = useState<{ signInName: string; email: string; password: string } | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (!name.trim() || name.length > 200) return setProblem({ field: 'name', text: t('Give the organization a name (at most 200 characters).') });
    if (!SIGN_IN_NAME.test(signInName)) return setProblem({ field: 'signInName', text: t('The sign-in name has 3 to 40 small letters, digits or hyphens. It can never be changed.') });
    if (!/^[^\s@]+@[^\s@]+$/.test(ownerEmail)) return setProblem({ field: 'ownerEmail', text: t('Enter the e-mail address of the first owner.') });
    if (!ownerName.trim() || ownerName.length > 200) return setProblem({ field: 'ownerName', text: t('Enter the name of the first owner.') });
    setProblem(null);
    setIssued(null);
    setBusy(true);
    try {
      const created = await api.createOrganization({
        name: name.trim(), signInName, ownerEmail: ownerEmail.trim(), ownerName: ownerName.trim(), recoveryContact: recovery.trim() || null,
        kind,
      });
      setIssued({ signInName, email: ownerEmail.trim(), password: created.ownerTemporaryPassword });
      toast('success', t('Organization {name} created.', { name: name.trim() }));
      setName(''); setSignInName(''); setOwnerEmail(''); setOwnerName(''); setRecovery(''); setKind('school');
      onDone();
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'already_exists') {
        setProblem({ field: 'signInName', text: t('This sign-in name is already used.') });
      } else if (failure instanceof ApiError && failure.code === 'invalid_value') {
        setProblem({ field: failure.field ?? null, text: t('Check the field {field}.', { field: failure.field ?? '' }) });
      } else {
        setProblem({ field: null, text: describeError(failure) });
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card as="form" className="mb-5" onSubmit={onSubmit} noValidate aria-label={t('Create organization')}>
      <CardHeader><h2>{t('New organization')}</h2></CardHeader>
      <div className="grid gap-x-4 sm:grid-cols-2">
        <Field>
          <span>{t('Name')}</span>
          <Input value={name} maxLength={200} onChange={(e) => setName(e.target.value)} aria-invalid={problem?.field === 'name'} />
        </Field>
        <Field>
          <span>{t('Sign-in name (never changes)')}</span>
          <Input value={signInName} maxLength={40} onChange={(e) => setSignInName(e.target.value.toLowerCase())}
            aria-invalid={problem?.field === 'signInName'} />
        </Field>
        <Field>
          <span>{t('E-mail of the first owner')}</span>
          <Input type="email" value={ownerEmail} onChange={(e) => setOwnerEmail(e.target.value)}
            aria-invalid={problem?.field === 'ownerEmail'} />
        </Field>
        <Field>
          <span>{t('Name of the first owner')}</span>
          <Input value={ownerName} maxLength={200} onChange={(e) => setOwnerName(e.target.value)}
            aria-invalid={problem?.field === 'ownerName'} />
        </Field>
        <Field>
          <span>{t('Kind of organization')}</span>
          <NativeSelect value={kind} onChange={(e) => setKind(e.target.value as OrganizationKind)}>
            {kindOptions().map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
          </NativeSelect>
        </Field>
        <Field>
          <span>{t('Recovery contact (optional)')}</span>
          <Input value={recovery} maxLength={200} onChange={(e) => setRecovery(e.target.value)} />
        </Field>
      </div>
      {problem && <FormError>{problem.text}</FormError>}
      {issued && (
        <div className="mb-3" role="status">
          <OneTimePasswordPanel
            title={t('Sign-in details of the first owner')}
            signInName={issued.signInName}
            email={issued.email}
            password={issued.password}
            note={t('Give these to the owner privately. At the first sign-in they set up the authenticator and choose their own password.')}
          />
        </div>
      )}
      <div className="flex justify-end">
        <Button type="submit" disabled={busy}>{busy ? t('Creating…') : t('Create organization')}</Button>
      </div>
    </Card>
  );
}

function StateDialog({ organization: o, onClose, onDone }: {
  organization: ListedOrganization; onClose: () => void; onDone: () => void;
}) {
  const toast = useToast();
  const suspend = o.state === 'active';
  const [reason, setReason] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (!reason.trim() || reason.length > 500) {
      setProblem(t('Give a reason (at most 500 characters). It is kept in the logs; the organization\'s users do not see it.'));
      return;
    }
    setBusy(true);
    try {
      await api.changeOrganizationState(o.id, suspend ? 'suspended' : 'active', reason.trim());
      toast('success', suspend ? t('{name} suspended.', { name: o.name }) : t('{name} reactivated.', { name: o.name }));
      onDone();
      onClose();
    } catch (failure) {
      setProblem(failure instanceof ApiError && failure.code === 'state_conflict'
        ? t('The organization is already in this state.') : describeError(failure));
      onDone();
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog title={suspend ? t('Suspend {name}', { name: o.name }) : t('Reactivate {name}', { name: o.name })} onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        <p className="mb-3">
          {suspend
            ? t('Its users cannot sign in and its computers are refused until you reactivate it. Nothing is deleted.')
            : t('Its users can sign in again and its computers connect again.')}
        </p>
        <Field>
          <span>{t('Reason')}</span>
          <Textarea value={reason} maxLength={500} rows={3} onChange={(e) => setReason(e.target.value)} aria-invalid={!!problem} />
        </Field>
        {problem && <FormError>{problem}</FormError>}
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <Button variant="outline" onClick={onClose} disabled={busy}>{t('Cancel')}</Button>
          <Button type="submit" variant={suspend ? 'destructive' : 'default'} disabled={busy}>
            {busy ? t('Saving…') : suspend ? t('Suspend organization') : t('Reactivate organization')}
          </Button>
        </div>
      </form>
    </Dialog>
  );
}
