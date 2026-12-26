import { NavLink, Outlet, useNavigate } from 'react-router';
import { useAuth } from '../auth/AuthContext';
import { useToast } from './Toasts';
import { describeError } from '../api/client';

const ROLE: Record<string, string> = {
  owner: 'Owner',
  it_administrator: 'IT Administrator',
  read_only_operator: 'Read-only Operator',
};

export function Layout() {
  const { me, can, signOut } = useAuth();
  const toast = useToast();
  const navigate = useNavigate();

  async function onSignOut() {
    try {
      await signOut();
      navigate('/sign-in', { replace: true });
    } catch (error) {
      // 503: the server could not confirm the end; the cookie is removed by its answer anyway.
      toast('error', describeError(error));
      navigate('/sign-in', { replace: true });
    }
  }

  return (
    <div className="shell">
      <a className="skip" href="#main">
        Skip to content
      </a>
      <header className="topbar">
        <div className="brand">
          <span className="logo" aria-hidden="true">
            CG
          </span>
          <span>ClassGuard</span>
          {me?.organization && <span className="org">{me.organization.name}</span>}
        </div>
        <div className="user">
          {me && (
            <span className="muted">
              {me.user.name} · {ROLE[me.role] ?? me.role}
            </span>
          )}
          <button type="button" className="button button-quiet" onClick={onSignOut}>
            Sign out
          </button>
        </div>
      </header>
      <div className="body">
        <nav className="sidebar" aria-label="Main">
          {can('device.read') && (
            <>
              <NavLink to="/devices">Devices</NavLink>
              <NavLink to="/rooms">Rooms</NavLink>
              <NavLink to="/groups">Groups</NavLink>
            </>
          )}
          {can('policy.read') && <NavLink to="/site-rules">Website rules</NavLink>}
          {can('policy.read') && <NavLink to="/policies">Policies</NavLink>}
          {can('device.enroll') && <NavLink to="/enrollment-tokens">Enrollment tokens</NavLink>}
        </nav>
        <main id="main" className="content" tabIndex={-1}>
          <Outlet />
        </main>
      </div>
    </div>
  );
}
