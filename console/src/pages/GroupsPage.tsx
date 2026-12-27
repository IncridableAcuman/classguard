import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { Pager } from '../components/Pager';
import { useToast } from '../components/Toasts';
import { groupNameProblem } from '../groupName';
import { FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { t } from '../i18n';

/** Static groups (FR-DEV-007, GET/POST /api/v1/groups). */
export function GroupsPage() {
  const { can } = useAuth();
  const toast = useToast();
  const [cursors, setCursors] = useState<(string | undefined)[]>([undefined]);
  const cursor = cursors[cursors.length - 1];
  const groups = useLoad((signal) => api.groups(cursor, signal), [cursor]);
  const [name, setName] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onCreate(event: FormEvent) {
    event.preventDefault();
    const issue = groupNameProblem(name);
    setProblem(issue);
    if (issue) return;
    setBusy(true);
    try {
      const group = await api.createGroup(name);
      toast('success', t('Group {name} created.', { name: group.name }));
      setName('');
      setCursors([undefined]);
      groups.reload();
    } catch (failure) {
      setProblem(
        failure instanceof ApiError && failure.code === 'already_exists'
          ? t('A group with this name already exists (capital letters do not matter).')
          : describeError(failure),
      );
    } finally {
      setBusy(false);
    }
  }

  return (
    <section aria-labelledby="groups-title">
      <PageHeader>
        <div>
          <h1 id="groups-title">{t('Groups')}</h1>
          <p className="text-muted-foreground">{t('Static groups collect devices, for example per classroom or department.')}</p>
        </div>
      </PageHeader>

      {can('group.manage') && (
        <Card as="form" className="mb-5 flex flex-wrap items-end gap-3 [&>label]:mb-0" onSubmit={onCreate} noValidate aria-label={t('Create group')}>
          <Field className="min-w-56 flex-1">
            <span>{t('New group name')}</span>
            <Input
              name="name"
              maxLength={100}
              value={name}
              onChange={(e) => setName(e.target.value)}
              aria-invalid={!!problem}
              aria-describedby={problem ? 'group-problem' : undefined}
            />
          </Field>
          <Button type="submit" disabled={busy}>
            {busy ? t('Creating…') : t('Create group')}
          </Button>
          {problem && (
            <FormError className="basis-full" id="group-problem">
              {problem}
            </FormError>
          )}
        </Card>
      )}

      {groups.loading && !groups.data ? (
        <Loading label={t('Loading groups')} />
      ) : groups.error ? (
        <ErrorState message={describeError(groups.error)} onRetry={groups.reload} />
      ) : groups.data && groups.data.items.length === 0 ? (
        <EmptyState title={t('No groups yet')}>
          {can('group.manage') ? t('Create the first group above.') : t('An administrator can create groups.')}
        </EmptyState>
      ) : groups.data ? (
        <>
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead scope="col">{t('Name')}</TableHead>
                <TableHead scope="col">{t('Devices')}</TableHead>
                <TableHead scope="col">{t('Policies')}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {groups.data.items.map((g) => (
                <TableRow key={g.id}>
                  <TableCell><Link to={`/groups/${g.id}`}>{g.name}</Link></TableCell>
                  <TableCell>{g.deviceCount}</TableCell>
                  <TableCell className="text-muted-foreground">{g.policies.length === 0 ? t('None') : g.policies.join(', ')}</TableCell>
                </TableRow>
              ))}
            </TableBody>
        </Table>
          <Pager
            page={cursors.length}
            hasPrevious={cursors.length > 1}
            hasNext={!!groups.data.nextCursor}
            onPrevious={() => setCursors((c) => c.slice(0, -1))}
            onNext={() => setCursors((c) => [...c, groups.data?.nextCursor ?? undefined])}
          />
        </>
      ) : null}
    </section>
  );
}
