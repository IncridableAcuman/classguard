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
      toast('success', `Policy ${policy.name} created as a draft.`);
      navigate(`/policies/${policy.id}`);
    } catch (failure) {
      setProblem(
        failure instanceof ApiError && failure.code === 'already_exists'
          ? 'A policy with this name already exists (capital letters do not matter).'
          : describeError(failure),
      );
      setBusy(false);
    }
  }

  return (
    <section aria-labelledby="policies-title">
      <div className="page-head">
        <div>
          <h1 id="policies-title">Policies</h1>
          <p className="muted">
            A policy holds defined settings. Each publish creates a new version that cannot be changed; assigning it
            to groups decides which devices are meant to receive it.
          </p>
        </div>
      </div>

      {can('policy.manage') && (
        <form className="card create" onSubmit={onCreate} noValidate aria-label="Create policy">
          <label className="field grow">
            <span>New policy name</span>
            <input name="name" maxLength={100} value={name} onChange={(e) => setName(e.target.value)}
              aria-invalid={!!problem} aria-describedby={problem ? 'policy-problem' : undefined} />
          </label>
          <button type="submit" className="button button-primary" disabled={busy}>
            {busy ? 'Creating…' : 'Create draft'}
          </button>
          {problem && <p id="policy-problem" className="form-error full" role="alert">{problem}</p>}
        </form>
      )}

      {list.loading && !list.data ? (
        <Loading label="Loading policies" />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : list.data && list.data.items.length === 0 ? (
        <EmptyState title="No policies yet">
          {can('policy.manage') ? 'Create the first policy above.' : 'An administrator can create policies.'}
        </EmptyState>
      ) : list.data ? (
        <>
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th scope="col">Name</th>
                  <th scope="col">Published version</th>
                  <th scope="col">Assigned groups</th>
                </tr>
              </thead>
              <tbody>
                {list.data.items.map((p) => (
                  <tr key={p.id}>
                    <td><Link to={`/policies/${p.id}`}>{p.name}</Link></td>
                    <td>
                      {p.currentVersion === null ? (
                        <span className="badge">Draft only</span>
                      ) : (
                        <span className="badge badge-state-active">Version {p.currentVersion}</span>
                      )}
                    </td>
                    <td>
                      {p.groups.length === 0 ? (
                        <span className="muted">Not assigned</span>
                      ) : (
                        p.groups.map((g) => g.name ?? g.id).join(', ')
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pager page={cursors.length} hasPrevious={cursors.length > 1} hasNext={!!list.data.nextCursor}
            onPrevious={() => setCursors((c) => c.slice(0, -1))}
            onNext={() => setCursors((c) => [...c, list.data?.nextCursor ?? undefined])} />
        </>
      ) : null}
    </section>
  );
}
