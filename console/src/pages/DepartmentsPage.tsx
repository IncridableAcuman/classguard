import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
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

/**
 * Departments (map item 3.10, D-190): for example a faculty. A department has rooms of any branch and users; a room
 * and a user are in at most one department. A department gives no access by itself.
 */
export function DepartmentsPage() {
  const { can } = useAuth();
  const manage = can('group.manage');
  const departments = useLoad((signal) => api.departments(signal), []);
  const items = departments.data?.items ?? [];

  return (
    <section aria-labelledby="departments-title">
      <PageHeader>
        <div>
          <h1 id="departments-title">{t('Departments')}</h1>
          <p className="text-muted-foreground">
            {t('Faculties and other units with their rooms and staff. A department is for responsibility and filters; it gives no access by itself.')}
          </p>
        </div>
      </PageHeader>
      {manage && <CreateDepartment onDone={departments.reload} />}
      {departments.loading && !departments.data ? (
        <Loading label={t('Loading departments')} />
      ) : departments.error ? (
        <ErrorState message={describeError(departments.error)} onRetry={departments.reload} />
      ) : items.length === 0 ? (
        <EmptyState title={t('No departments yet')}>
          {manage
            ? t('Create the first department above, then add its rooms and staff.')
            : t('An administrator can create departments.')}
        </EmptyState>
      ) : (
        <Card>
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead scope="col">{t('Department')}</TableHead>
                <TableHead scope="col">{t('Rooms')}</TableHead>
                <TableHead scope="col">{t('Staff')}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {items.map((d) => (
                <TableRow key={d.id}>
                  <TableCell>
                    <Link to={`/departments/${d.id}`}>{d.name}</Link>
                    {d.description && <div className="text-sm text-muted-foreground line-clamp-1">{d.description}</div>}
                  </TableCell>
                  <TableCell>{d.roomCount}</TableCell>
                  <TableCell>{d.memberCount}</TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </Card>
      )}
    </section>
  );
}

function CreateDepartment({ onDone }: { onDone: () => void }) {
  const toast = useToast();
  const [name, setName] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const issue = groupNameProblem(name);
    setProblem(issue);
    if (issue) return;
    setBusy(true);
    try {
      const created = await api.createDepartment(name, '');
      toast('success', t('Department {name} created.', { name: created.name }));
      setName('');
      onDone();
    } catch (failure) {
      setProblem(failure instanceof ApiError && failure.code === 'already_exists'
        ? t('A department with this name already exists (capital letters do not matter).') : describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card as="form" className="mb-5 flex flex-wrap items-end gap-3 [&>label]:mb-0" onSubmit={onSubmit} noValidate
      aria-label={t('Create department')}>
      <Field className="min-w-56 flex-1">
        <span>{t('New department name')}</span>
        <Input maxLength={100} value={name} onChange={(e) => setName(e.target.value)} aria-invalid={!!problem} />
      </Field>
      <Button type="submit" disabled={busy}>{busy ? t('Saving…') : t('Create department')}</Button>
      {problem && <FormError className="basis-full">{problem}</FormError>}
    </Card>
  );
}
