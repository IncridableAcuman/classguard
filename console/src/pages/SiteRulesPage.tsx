import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { SiteRuleMode } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { groupNameProblem } from '../groupName';

export const MODE_LABEL: Record<SiteRuleMode, string> = {
  block: 'Block listed sites',
  allow_only: 'Allow only listed sites',
};

/**
 * Website rule sets (classroom track C-2, GET /api/v1/site-rules). A set is edited as a draft, published as a
 * version that never changes, and given to rooms; each room follows at most one set.
 */
export function SiteRulesPage() {
  const { can } = useAuth();
  const manage = can('policy.manage');
  const list = useLoad((signal) => api.siteRules(signal), []);

  return (
    <section aria-labelledby="site-rules-title">
      <div className="page-head">
        <div>
          <h1 id="site-rules-title">Website rules</h1>
          <p className="muted">Block distracting sites in a classroom, or allow only the sites of the lesson.</p>
        </div>
      </div>
      {manage && <CreateForm />}
      {list.loading && !list.data ? (
        <Loading label="Loading website rules" />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : (list.data?.items.length ?? 0) === 0 ? (
        <EmptyState title="No website rules yet">
          {manage ? 'Create a rule set, add sites, publish it and choose its rooms.' : null}
        </EmptyState>
      ) : (
        <div className="table-wrap card section">
          <table className="table">
            <thead>
              <tr>
                <th scope="col">Name</th>
                <th scope="col">Mode</th>
                <th scope="col">Sites</th>
                <th scope="col">Published</th>
                <th scope="col">Rooms</th>
              </tr>
            </thead>
            <tbody>
              {list.data?.items.map((s) => (
                <tr key={s.id}>
                  <td><Link to={`/site-rules/${s.id}`}>{s.name}</Link></td>
                  <td>{MODE_LABEL[s.mode]}</td>
                  <td>{s.entries}</td>
                  <td>{s.currentVersion ? `Version ${s.currentVersion}` : 'Not published'}</td>
                  <td>{s.rooms.length === 0 ? '—' : s.rooms.map((r) => r.name).join(', ')}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

function CreateForm() {
  const toast = useToast();
  const navigate = useNavigate();
  const [name, setName] = useState('');
  const [mode, setMode] = useState<SiteRuleMode>('block');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const problem = groupNameProblem(name);
    if (problem) {
      setError(problem);
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const created = await api.createSiteRules(name, mode);
      toast('success', `Rule set ${created.name} created.`);
      navigate(`/site-rules/${created.id}`);
    } catch (failure) {
      setError(failure instanceof ApiError && failure.code === 'already_exists'
        ? 'A rule set with this name already exists.'
        : describeError(failure));
      setBusy(false);
    }
  }

  return (
    <form className="card section form-inline" onSubmit={onSubmit} aria-label="New rule set" noValidate>
      <label>
        Name
        <input value={name} onChange={(e) => setName(e.target.value)} maxLength={100} disabled={busy} />
      </label>
      <label>
        Mode
        <select value={mode} onChange={(e) => setMode(e.target.value as SiteRuleMode)} disabled={busy}>
          <option value="block">{MODE_LABEL.block}</option>
          <option value="allow_only">{MODE_LABEL.allow_only}</option>
        </select>
      </label>
      <button type="submit" className="button button-primary" disabled={busy}>
        {busy ? 'Creating…' : 'Create rule set'}
      </button>
      {error && <p className="form-error" role="alert">{error}</p>}
    </form>
  );
}
