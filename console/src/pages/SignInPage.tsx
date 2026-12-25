import { useState, type FormEvent } from 'react';
import { Navigate, useLocation, useNavigate } from 'react-router';
import { useAuth } from '../auth/AuthContext';
import { ApiError, describeError } from '../api/client';

/**
 * Sign-in with the organization's sign-in name, e-mail and password (FR-IAM-001, D-05). The password stays only in
 * this form's memory and is sent once in the request body.
 */
export function SignInPage() {
  const { me, signIn, sessionEnded } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const from = (location.state as { from?: string } | null)?.from ?? '/devices';
  const [signInName, setSignInName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const [factor, setFactor] = useState(false);

  if (me) return <Navigate to={from} replace />;

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setMessage(null);
    setFactor(false);
    if (!signInName.trim() || !email.trim() || !password) {
      setMessage('Enter the organization sign-in name, your e-mail address and your password.');
      return;
    }
    setBusy(true);
    try {
      const outcome = await signIn(signInName.trim(), email.trim(), password);
      if (outcome === 'factor_required') {
        setFactor(true);
        setPassword('');
      } else {
        navigate(from, { replace: true });
      }
    } catch (error) {
      setPassword('');
      setMessage(
        error instanceof ApiError && error.code === 'sign_in_refused'
          ? 'Sign-in refused. Check the sign-in name, e-mail address and password.'
          : describeError(error),
      );
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="signin">
      <form className="card signin-card" onSubmit={onSubmit} noValidate aria-labelledby="signin-title">
        <div className="brand">
          <span className="logo" aria-hidden="true">
            CG
          </span>
          <span>ClassGuard</span>
        </div>
        <h1 id="signin-title">Sign in</h1>
        {sessionEnded && (
          <p className="notice" role="status">
            Your session has ended. Sign in again to continue.
          </p>
        )}
        <label className="field">
          <span>Organization sign-in name</span>
          <input
            name="signInName"
            autoComplete="organization"
            value={signInName}
            onChange={(e) => setSignInName(e.target.value)}
            required
          />
        </label>
        <label className="field">
          <span>E-mail address</span>
          <input
            name="email"
            type="email"
            autoComplete="username"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
          />
        </label>
        <label className="field">
          <span>Password</span>
          <input
            name="password"
            type="password"
            autoComplete="current-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
          />
        </label>
        {message && (
          <p className="form-error" role="alert">
            {message}
          </p>
        )}
        {factor && (
          <div className="notice notice-warning" role="alert">
            <strong>Second factor required.</strong> The password was correct, but this server requires a second
            factor, and second-factor registration is not available in the console yet (decision B-8 is open). You
            are not signed in.
          </div>
        )}
        <button type="submit" className="button button-primary" disabled={busy}>
          {busy ? 'Signing in…' : 'Sign in'}
        </button>
      </form>
    </div>
  );
}
