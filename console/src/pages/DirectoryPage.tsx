import { useEffect, useState } from 'react';
import { Briefcase, Mail, Phone, Search } from 'lucide-react';
import { api } from '../api/endpoints';
import { describeError } from '../api/client';
import { directoryApi, roleName, scopeSummary, type DirectoryFilter } from '../api/users';
import { useAuth } from '../auth/AuthContext';
import { Pager } from '../components/Pager';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { useLoad } from '../components/useLoad';
import { Avatar } from '../components/ui/avatar';
import { Badge } from '../components/ui/badge';
import { Input } from '../components/ui/input';
import { NativeSelect } from '../components/ui/native-select';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { t } from '../i18n';

/**
 * Employee directory (map 4.12, register §1.35): the active people of the organization with their work details, for
 * every console user. Read only; changes stay on the Users page. The department and branch filters appear only when
 * the reader may read departments and branches (device.read).
 */
export function DirectoryPage() {
  const { me } = useAuth();
  const [text, setText] = useState('');
  const [filter, setFilter] = useState<DirectoryFilter>({});
  const [cursors, setCursors] = useState<(string | undefined)[]>([undefined]);
  const cursor = cursors[cursors.length - 1];

  // The search goes to the server a moment after the last key, so every page of the organization is searched.
  useEffect(() => {
    const search = text.trim() || undefined;
    if (search === filter.search) return;
    const timer = setTimeout(() => {
      setFilter((f) => ({ ...f, search }));
      setCursors([undefined]);
    }, 300);
    return () => clearTimeout(timer);
  }, [text, filter.search]);

  const people = useLoad((signal) => directoryApi.people(filter, cursor, signal), [filter, cursor]);
  const departments = useLoad((signal) => api.departments(signal).then((a) => a.items).catch(() => []), []);
  const branches = useLoad((signal) => api.branches(signal).then((a) => a.items).catch(() => []), []);

  function choose(change: Partial<DirectoryFilter>) {
    setFilter((f) => ({ ...f, ...change }));
    setCursors([undefined]);
  }

  const items = people.data?.items ?? [];
  const filtered = !!(filter.search || filter.department || filter.branch);

  return (
    <section aria-labelledby="directory-title">
      <PageHeader>
        <div>
          <h1 id="directory-title">{t('Employee directory')}</h1>
          <p className="text-muted-foreground">{t('The people of your organization, their department and where they work.')}</p>
        </div>
      </PageHeader>

      <div className="mb-4 flex flex-wrap items-center gap-2 rounded-xl border bg-card/60 p-2 shadow-xs" role="search">
        <span className="relative">
          <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" aria-hidden="true" />
          <Input
            type="search"
            className="w-72 pl-9"
            placeholder={t('Search by name, e-mail or job title')}
            aria-label={t('Search people by name, e-mail or job title')}
            maxLength={100}
            value={text}
            onChange={(e) => setText(e.target.value)}
          />
        </span>
        {(departments.data ?? []).length > 0 && (
          <NativeSelect
            aria-label={t('Department')}
            wrapClassName="w-52"
            value={filter.department ?? ''}
            onChange={(e) => choose({ department: e.target.value || undefined })}
          >
            <option value="">{t('All departments')}</option>
            {departments.data!.map((d) => (
              <option key={d.id} value={d.id}>
                {d.name}
              </option>
            ))}
          </NativeSelect>
        )}
        {(branches.data ?? []).length > 0 && (
          <NativeSelect
            aria-label={t('Branch')}
            wrapClassName="w-52"
            value={filter.branch ?? ''}
            onChange={(e) => choose({ branch: e.target.value || undefined })}
          >
            <option value="">{t('All branches')}</option>
            {branches.data!.map((b) => (
              <option key={b.id} value={b.id}>
                {b.name}
              </option>
            ))}
          </NativeSelect>
        )}
      </div>

      {people.loading && !people.data ? (
        <Loading label={t('Loading the directory')} />
      ) : people.error ? (
        <ErrorState message={describeError(people.error)} onRetry={people.reload} />
      ) : items.length === 0 ? (
        filtered ? (
          <EmptyState title={t('Nobody matches')}>{t('Change the search text or the filters.')}</EmptyState>
        ) : (
          <EmptyState title={t('Nobody here yet')}>{t('Active people of your organization appear here.')}</EmptyState>
        )
      ) : (
        <>
          <Table aria-busy={people.loading}>
            <TableHeader>
              <TableRow>
                <TableHead scope="col">{t('Person')}</TableHead>
                <TableHead scope="col">{t('Phone')}</TableHead>
                <TableHead scope="col">{t('Role')}</TableHead>
                <TableHead scope="col">{t('Department')}</TableHead>
                <TableHead scope="col">{t('Branch / room')}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {items.map((p) => (
                <TableRow key={p.id}>
                  <TableCell>
                    <span className="flex items-center gap-3">
                      <Avatar name={p.name} className="size-8" />
                      <span className="min-w-0">
                        <span className="block font-medium">
                          {p.name}
                          {p.id === me?.user.id && <span className="ml-1.5 text-xs font-normal text-muted-foreground">{t('(you)')}</span>}
                        </span>
                        {p.jobTitle && <span className="block text-sm text-muted-foreground">{p.jobTitle}</span>}
                        <a className="flex items-center gap-1 truncate text-xs text-muted-foreground hover:underline" href={`mailto:${p.email}`}>
                          <Mail className="size-3" aria-hidden="true" />
                          {p.email}
                        </a>
                      </span>
                    </span>
                  </TableCell>
                  <TableCell>
                    {p.workPhone ? (
                      <a className="flex items-center gap-1.5 whitespace-nowrap hover:underline" href={`tel:${p.workPhone.replace(/[^0-9+]/g, '')}`}>
                        <Phone className="size-3.5 text-muted-foreground" aria-hidden="true" />
                        {p.workPhone}
                      </a>
                    ) : (
                      <span className="text-muted-foreground">—</span>
                    )}
                  </TableCell>
                  <TableCell>
                    <Badge variant={p.role === 'owner' ? 'info' : 'neutral'}>{roleName(p)}</Badge>
                  </TableCell>
                  <TableCell>
                    {p.department ? (
                      <span className="flex items-center gap-1.5">
                        <Briefcase className="size-3.5 text-muted-foreground" aria-hidden="true" />
                        {p.department.name}
                      </span>
                    ) : (
                      <span className="text-muted-foreground">—</span>
                    )}
                  </TableCell>
                  <TableCell className="max-w-64 truncate text-muted-foreground" title={scopeSummary(p.scope)}>
                    {scopeSummary(p.scope)}
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
          <Pager
            page={cursors.length}
            hasPrevious={cursors.length > 1}
            hasNext={!!people.data?.nextCursor}
            disabled={people.loading}
            onPrevious={() => setCursors((c) => c.slice(0, -1))}
            onNext={() => setCursors((c) => [...c, people.data?.nextCursor ?? undefined])}
          />
        </>
      )}
    </section>
  );
}
