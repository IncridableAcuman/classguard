import type { ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router';
import { Button } from '../components/ui/button';
import { useAuth } from './AuthContext';
import { ErrorState } from '../components/States';
import { GuardLoader } from '../components/GuardLoader';
import { describeError } from '../api/client';
import { t } from '../i18n';
import { InitialPasswordPage } from '../pages/InitialPasswordPage';

const OPERATOR_PERMISSIONS = ['org.manage', 'service.view', 'release.manage'];

/** A page only for a signed-in user of an organization, optionally with one permission. */
export function RequireAuth({ children, permission, signedInOnly = false }: {
  children: ReactNode;
  permission?: string;
  /** Only a session is needed (the frame around all pages); each page guards itself. */
  signedInOnly?: boolean;
}) {
  const { me, can, loadError, reload } = useAuth();
  const location = useLocation();
  if (me === undefined) return <GuardLoader label={t('Loading your session')} />;
  if (loadError) return <ErrorState page message={describeError(loadError)} onRetry={reload} />;
  if (me === null) {
    return <Navigate to="/sign-in" replace state={{ from: location.pathname + location.search }} />;
  }
  // PO 2026-12-26: a one-time password from the administrator is replaced before the console opens.
  if (me.passwordChangeRequired) return <InitialPasswordPage />;
  if (signedInOnly) return <>{children}</>;
  // Pages of the Platform Operator (SRS §5: org.manage, service.view, release.manage) need no organization.
  if (!me.organization && !(permission && OPERATOR_PERMISSIONS.includes(permission) && can(permission))) {
    return (
      <ErrorState page
        title={t('Not available for Platform Operators')}
        message={t('Device management belongs to organizations. Operators cannot read devices of customers.')}
      />
    );
  }
  // A user of an organization (the Owner too) on a Platform Operator page: the page needs the separate operator
  // account (SRS §5), so the guard says so and offers the operator sign-in instead of "ask an owner".
  if (permission && OPERATOR_PERMISSIONS.includes(permission) && !can(permission)) return <OperatorOnly />;
  if (permission && !can(permission)) return <Forbidden />;
  return <>{children}</>;
}

export function Forbidden() {
  return (
    <ErrorState page
      title={t('Not permitted')}
      message={t('Your role does not include this page. Ask an owner of your organization if you need access.')}
    />
  );
}

/** A Platform Operator page opened with an organization's session: sign out, then the operator sign-in. */
export function OperatorOnly() {
  const { signOut } = useAuth();
  // A full load after the sign-out, so the guard's own redirect to the user sign-in cannot win.
  const toOperator = async () => {
    try {
      await signOut();
    } finally {
      window.location.assign('/sign-in?operator');
    }
  };
  return (
    <ErrorState page
      title={t('Platform Operator page')}
      message={t('This page belongs to the Platform Operator account, not to an organization account, the Owner included. Sign in as the Platform Operator to open it.')}
      action={<Button variant="outline" onClick={() => void toOperator()}>{t('Sign in as Platform Operator')}</Button>}
    />
  );
}
