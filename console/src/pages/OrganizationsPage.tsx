import { useState, type FormEvent } from 'react';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { ListedOrganization } from '../api/types';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { Dialog } from '../components/Dialog';
import { Pager } from '../components/Pager';
import { useToast } from '../components/Toasts';
import { Alert, FormError } from '../components/ui/alert';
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
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

const SIGN_IN_NAME = /^[a-z0-9-]{3,40}$/;

/**
 * Organizations of the platform (map items 3.1 and 3.4, D-192), for the Platform Operator (org.manage): the list,
 * creating an organization with its first owner invitation, suspending with a reason and reactivating. The operator
 * never sees users, devices or policies of an organization (FR-IAM-007/3); every action is in the platform log.
 */
export function OrganizationsPage() {
  const [cursors, setCursors] = useState<(string | undefined)[]>([undefined]);
  const cursor = cursors[cursors.length - 1];
  const list = useLoad((signal) => api.organizations(cursor, signal), [cursor]);
  const [changing, setChanging] = useState<ListedOrganization | null>(null);
  const [features, setFeatures] = useState<ListedOrganization | null>(null);
  const items = list.data?.items ?? [];
  const { can } = useAuth();

  return (
    <section aria-labelledby="organizations-title">
      <PageHeader>
        <div>
          <h1 id="organizations-title">Organizations</h1>
          <p className="text-muted-foreground">
            Customer organizations. You see their names and state only, never their users, computers or rules.
          </p>
        </div>
      </PageHeader>
      {can('service.view') && <AuditCheckCard />}
      <CreateOrganization onDone={list.reload} />
      {list.loading && !list.data ? (
        <Loading label="Loading organizations" />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : items.length === 0 ? (
        <EmptyState title="No organizations yet">Create the first organization above.</EmptyState>
      ) : (
        <Card>
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead scope="col">Organization</TableHead>
                <TableHead scope="col">Sign-in name</TableHead>
                <TableHead scope="col">Computers</TableHead>
                <TableHead scope="col">State</TableHead>
                <TableHead scope="col"><span className="sr-only">Actions</span></TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {items.map((o) => (
                <TableRow key={o.id}>
                  <TableCell>{o.name}</TableCell>
                  <TableCell><code>{o.signInName}</code></TableCell>
                  <TableCell>{o.deviceCount}</TableCell>
                  <TableCell><Badge variant={o.state === 'active' ? 'success' : 'warning'}>{o.state}</Badge></TableCell>
                  <TableCell className="flex flex-wrap gap-2">
                    <Button size="sm" variant="outline" onClick={() => setFeatures(o)} aria-label={`Features of ${o.name}`}>
                      Features…
                    </Button>
                    <Button size="sm" variant={o.state === 'active' ? 'destructive' : 'outline'} onClick={() => setChanging(o)}
                      aria-label={`${o.state === 'active' ? 'Suspend' : 'Reactivate'} ${o.name}`}>
                      {o.state === 'active' ? 'Suspend…' : 'Reactivate…'}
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
    </section>
  );
}

function CreateOrganization({ onDone }: { onDone: () => void }) {
  const toast = useToast();
  const [name, setName] = useState('');
  const [signInName, setSignInName] = useState('');
  const [ownerEmail, setOwnerEmail] = useState('');
  const [recovery, setRecovery] = useState('');
  const [problem, setProblem] = useState<{ field: string | null; text: string } | null>(null);
  const [link, setLink] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (!name.trim() || name.length > 200) return setProblem({ field: 'name', text: 'Give the organization a name (at most 200 characters).' });
    if (!SIGN_IN_NAME.test(signInName)) return setProblem({ field: 'signInName', text: 'The sign-in name has 3 to 40 small letters, digits or hyphens. It can never be changed.' });
    if (!/^[^\s@]+@[^\s@]+$/.test(ownerEmail)) return setProblem({ field: 'ownerEmail', text: 'Enter the e-mail address of the first owner.' });
    setProblem(null);
    setBusy(true);
    try {
      const created = await api.createOrganization({ name: name.trim(), signInName, ownerEmail, recoveryContact: recovery.trim() || null });
      setLink(created.invitationLink);
      toast('success', `Organization ${name.trim()} created.`);
      setName(''); setSignInName(''); setOwnerEmail(''); setRecovery('');
      onDone();
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'already_exists') {
        setProblem({ field: 'signInName', text: 'This sign-in name is already used.' });
      } else if (failure instanceof ApiError && failure.code === 'invalid_value') {
        setProblem({ field: failure.field ?? null, text: `Check the field ${failure.field ?? ''}.` });
      } else {
        setProblem({ field: null, text: describeError(failure) });
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card as="form" className="mb-5" onSubmit={onSubmit} noValidate aria-label="Create organization">
      <CardHeader><h2>New organization</h2></CardHeader>
      <div className="grid gap-x-4 sm:grid-cols-2">
        <Field>
          <span>Name</span>
          <Input value={name} maxLength={200} onChange={(e) => setName(e.target.value)} aria-invalid={problem?.field === 'name'} />
        </Field>
        <Field>
          <span>Sign-in name (never changes)</span>
          <Input value={signInName} maxLength={40} onChange={(e) => setSignInName(e.target.value.toLowerCase())}
            aria-invalid={problem?.field === 'signInName'} />
        </Field>
        <Field>
          <span>E-mail of the first owner</span>
          <Input type="email" value={ownerEmail} onChange={(e) => setOwnerEmail(e.target.value)}
            aria-invalid={problem?.field === 'ownerEmail'} />
        </Field>
        <Field>
          <span>Recovery contact (optional)</span>
          <Input value={recovery} maxLength={200} onChange={(e) => setRecovery(e.target.value)} />
        </Field>
      </div>
      {problem && <FormError>{problem.text}</FormError>}
      {link && (
        <Alert variant="warning" role="status" className="mb-3">
          <p>Send this owner invitation link to the owner now. It is shown only once:</p>
          <code className="break-all" aria-label="Invitation link">{link}</code>
        </Alert>
      )}
      <div className="flex justify-end">
        <Button type="submit" disabled={busy}>{busy ? 'Creating…' : 'Create organization'}</Button>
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
      setProblem('Give a reason (at most 500 characters). It is kept in the logs; the organization\'s users do not see it.');
      return;
    }
    setBusy(true);
    try {
      await api.changeOrganizationState(o.id, suspend ? 'suspended' : 'active', reason.trim());
      toast('success', `${o.name} ${suspend ? 'suspended' : 'reactivated'}.`);
      onDone();
      onClose();
    } catch (failure) {
      setProblem(failure instanceof ApiError && failure.code === 'state_conflict'
        ? 'The organization is already in this state.' : describeError(failure));
      onDone();
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog title={`${suspend ? 'Suspend' : 'Reactivate'} ${o.name}`} onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        <p className="mb-3">
          {suspend
            ? 'Its users cannot sign in and its computers are refused until you reactivate it. Nothing is deleted.'
            : 'Its users can sign in again and its computers connect again.'}
        </p>
        <Field>
          <span>Reason</span>
          <Textarea value={reason} maxLength={500} rows={3} onChange={(e) => setReason(e.target.value)} aria-invalid={!!problem} />
        </Field>
        {problem && <FormError>{problem}</FormError>}
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <Button variant="outline" onClick={onClose} disabled={busy}>Cancel</Button>
          <Button type="submit" variant={suspend ? 'destructive' : 'default'} disabled={busy}>
            {busy ? 'Saving…' : suspend ? 'Suspend organization' : 'Reactivate organization'}
          </Button>
        </div>
      </form>
    </Dialog>
  );
}
