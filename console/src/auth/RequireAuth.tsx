import type { ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router';
import { useAuth } from './AuthContext';
import { ErrorState, Loading } from '../components/States';
import { describeError } from '../api/client';

/** A page only for a signed-in user of an organization, optionally with one permission. */
export function RequireAuth({ children, permission }: { children: ReactNode; permission?: string }) {
  const { me, can, loadError, reload } = useAuth();
  const location = useLocation();
  if (me === undefined) return <Loading label="Loading your session" />;
  if (loadError) return <ErrorState message={describeError(loadError)} onRetry={reload} />;
  if (me === null) {
    return <Navigate to="/sign-in" replace state={{ from: location.pathname + location.search }} />;
  }
  if (!me.organization) {
    return (
      <ErrorState
        title="Not available for Platform Operators"
        message="Device management belongs to organizations. Operators cannot read devices of customers."
      />
    );
  }
  if (permission && !can(permission)) return <Forbidden />;
  return <>{children}</>;
}

export function Forbidden() {
  return (
    <ErrorState
      title="Not permitted"
      message="Your role does not include this page. Ask an owner of your organization if you need access."
    />
  );
}
