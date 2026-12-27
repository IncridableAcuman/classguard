import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { Pager } from '../components/Pager';
import { useToast } from '../components/Toasts';
import { policyNameProblem } from '../policyText';
import { FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { t } from '../i18n';

/** Policies (FR-POL-001, GET/POST /api/v1/policies). Archived policies are not listed; their history stays readable. */
export function PoliciesPage() {
  const { can } = useAuth();
  const toast = useToast();
  const navigate = useNavigate();
  const [cursors, setCursors] = useState<(string | undefined)[]>([undefined]);
  const cursor = cursors[cursors.length - 1];
  const list = useLoad((signal) => api.policies(cursor, signal), [cursor]);
  const [name, setName] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onCreate(event: FormEvent) {
    event.preventDefault();
    const issue = policyNameProblem(name);
    setProblem(issue);
    if (issue) return;
    setBusy(true);
    try {
      const policy = await api.createPolicy(name, { firewall: null, screenLockMinutes: null });
      toast('success', t('Policy {name} created as a draft.', { name: policy.name }));
      navigate(`/policies/${policy.id}`);
    } catch (failure) {
      setProblem(
        failure instanceof ApiError && failure.code === 'already_exists'
          ? t('A policy with this name already exists (capital letters do not matter).')
          : describeError(failure),
      );
      setBusy(false);
    }
  }

  return (
    <section aria-labelledby="policies-title">
      <PageHeader>
        <div>
          <h1 id="policies-title">{t('Policies')}</h1>
          <p className="text-muted-foreground">
            {t('A policy holds defined settings. Each publish creates a new version that cannot be changed; assigning it to groups decides which devices are meant to receive it.')}
          </p>
        </div>
      </PageHeader>

      {can('policy.manage') && (
        <Card as="form" className="mb-5 flex flex-wrap items-end gap-3 [&>label]:mb-0" onSubmit={onCreate} noValidate aria-label={t('Create policy')}>
          <Field className="min-w-56 flex-1">
            <span>{t('New policy name')}</span>
            <Input name="name" maxLength={100} value={name} onChange={(e) => setName(e.target.value)}
              aria-invalid={!!problem} aria-describedby={problem ? 'policy-problem' : undefined} />
          </Field>
          <Button type="submit" disabled={busy}>
            {busy ? t('Creating…') : t('Create draft')}
          </Button>
          {problem && <FormError className="basis-full" id="policy-problem">{problem}</FormError>}
        </Card>
      )}

      {list.loading && !list.data ? (
        <Loading label={t('Loading policies')} />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : list.data && list.data.items.length === 0 ? (
        <EmptyState title={t('No policies yet')}>
          {can('policy.manage') ? t('Create the first policy above.') : t('An administrator can create policies.')}
        </EmptyState>
      ) : list.data ? (
        <>
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead scope="col">{t('Name')}</TableHead>
                <TableHead scope="col">{t('Published version')}</TableHead>
                <TableHead scope="col">{t('Assigned groups')}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {list.data.items.map((p) => (
                <TableRow key={p.id}>
                  <TableCell><Link to={`/policies/${p.id}`}>{p.name}</Link></TableCell>
                  <TableCell>
                    {p.currentVersion === null ? (
                      <Badge>{t('Draft only')}</Badge>
                    ) : (
                      <Badge variant="success">{t('Version {version}', { version: p.currentVersion })}</Badge>
                    )}
                  </TableCell>
                  <TableCell>
                    {p.groups.length === 0 ? (
                      <span className="text-muted-foreground">{t('Not assigned')}</span>
                    ) : (
                      p.groups.map((g) => g.name ?? g.id).join(', ')
                    )}
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
        </Table>
          <Pager page={cursors.length} hasPrevious={cursors.length > 1} hasNext={!!list.data.nextCursor}
            onPrevious={() => setCursors((c) => c.slice(0, -1))}
            onNext={() => setCursors((c) => [...c, list.data?.nextCursor ?? undefined])} />
        </>
      ) : null}
    </section>
  );
}
