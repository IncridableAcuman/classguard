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
      toast('success', `Group ${group.name} created.`);
      setName('');
      setCursors([undefined]);
      groups.reload();
    } catch (failure) {
      setProblem(
        failure instanceof ApiError && failure.code === 'already_exists'
          ? 'A group with this name already exists (capital letters do not matter).'
          : describeError(failure),
      );
    } finally {
      setBusy(false);
    }
  }

  return (
    <section aria-labelledby="groups-title">
      <div className="page-head">
        <div>
          <h1 id="groups-title">Groups</h1>
          <p className="muted">Static groups collect devices, for example per classroom or department.</p>
        </div>
      </div>

      {can('group.manage') && (
        <form className="card create" onSubmit={onCreate} noValidate aria-label="Create group">
          <label className="field grow">
            <span>New group name</span>
            <input
              name="name"
              maxLength={100}
              value={name}
              onChange={(e) => setName(e.target.value)}
              aria-invalid={!!problem}
              aria-describedby={problem ? 'group-problem' : undefined}
            />
          </label>
          <button type="submit" className="button button-primary" disabled={busy}>
            {busy ? 'Creating…' : 'Create group'}
          </button>
          {problem && (
            <p id="group-problem" className="form-error full" role="alert">
              {problem}
            </p>
          )}
        </form>
      )}

      {groups.loading && !groups.data ? (
        <Loading label="Loading groups" />
      ) : groups.error ? (
        <ErrorState message={describeError(groups.error)} onRetry={groups.reload} />
      ) : groups.data && groups.data.items.length === 0 ? (
        <EmptyState title="No groups yet">
          {can('group.manage') ? 'Create the first group above.' : 'An administrator can create groups.'}
        </EmptyState>
      ) : groups.data ? (
        <>
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th scope="col">Name</th>
                  <th scope="col">Devices</th>
                  <th scope="col">Policies</th>
                </tr>
              </thead>
              <tbody>
                {groups.data.items.map((g) => (
                  <tr key={g.id}>
                    <td><Link to={`/groups/${g.id}`}>{g.name}</Link></td>
                    <td>{g.deviceCount}</td>
                    <td className="muted">{g.policies.length === 0 ? 'None' : g.policies.join(', ')}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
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
