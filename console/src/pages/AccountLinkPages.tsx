import { useState, type FormEvent, type ReactNode } from 'react';
import { Link, useLocation } from 'react-router';
import { motion } from 'framer-motion';
import { CircleCheck, KeyRound, UserPlus } from 'lucide-react';
import { ApiError, describeError } from '../api/client';
import { usersApi } from '../api/users';
import { Logo } from '../components/Logo';
import { Alert, FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';

/** The token after # never reaches the server's logs as part of an address; it is sent once in the body. */
function useLinkToken(): string {
  const { hash } = useLocation();
  return hash.startsWith('#') ? hash.slice(1) : '';
}

function Shell({ icon: Icon, title, intro, children }: { icon: typeof KeyRound; title: string; intro: string; children: ReactNode }) {
  return (
    <div className="relative grid min-h-screen place-items-center overflow-hidden p-6">
      <div
        aria-hidden="true"
        className="absolute inset-0 -z-10 bg-[radial-gradient(50%_40%_at_50%_0%,color-mix(in_oklch,var(--primary)_18%,transparent),transparent)]"
      />
      <motion.div
        className="w-full max-w-md"
        initial={{ opacity: 0, y: 12 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.4, ease: [0.22, 1, 0.36, 1] }}
      >
        <Logo className="mb-8 justify-center" />
        <div className="rounded-2xl border bg-card p-7 shadow-xl shadow-black/5">
          <span className="mb-4 inline-grid size-11 place-items-center rounded-xl bg-primary/10 text-primary">
            <Icon className="size-5" aria-hidden="true" />
          </span>
          <h1 className="text-2xl">{title}</h1>
          <p className="mb-6 text-sm text-muted-foreground">{intro}</p>
          {children}
        </div>
      </motion.div>
    </div>
  );
}

function Done({ children }: { children: ReactNode }) {
  return (
    <div role="status" className="flex flex-col items-start gap-4">
      <p className="flex items-start gap-2 text-sm">
        <CircleCheck className="mt-0.5 size-4 shrink-0 text-success" aria-hidden="true" />
        <span>{children}</span>
      </p>
      <Button asChild>
        <Link to="/sign-in" className="hover:no-underline">Go to sign-in</Link>
      </Button>
    </div>
  );
}

function passwordProblem(password: string, again: string): string | null {
  if (password.length < 12 || password.length > 128) return 'The password needs 12 to 128 characters.';
  if (password !== again) return 'The two passwords differ.';
  return null;
}

/** /invitation#token: the invited person chooses a name and a password (FR-ORG-002). */
export function InvitationPage() {
  const token = useLinkToken();
  const [name, setName] = useState('');
  const [password, setPassword] = useState('');
  const [again, setAgain] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [done, setDone] = useState(false);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (!name.trim()) {
      setError('Enter your name as colleagues should see it.');
      return;
    }
    const problem = passwordProblem(password, again);
    if (problem) {
      setError(problem);
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await usersApi.acceptInvitation(token, name.trim(), password);
      setDone(true);
    } catch (failure) {
      setPassword('');
      setAgain('');
      setError(
        failure instanceof ApiError && failure.code === 'link_refused'
          ? 'This invitation link is not valid: it was used, cancelled or has ended. Ask for a new invitation.'
          : failure instanceof ApiError && failure.code === 'already_exists'
            ? 'An account with this e-mail address already exists. Sign in instead.'
            : failure instanceof ApiError && failure.field === 'password'
              ? 'The server refused this password: it is too short, too long or too common.'
              : describeError(failure),
      );
    } finally {
      setBusy(false);
    }
  }

  return (
    <Shell icon={UserPlus} title="Accept invitation" intro="Choose the name colleagues see and your password.">
      {!token ? (
        <Alert variant="warning">This address has no invitation in it. Open the full link you received.</Alert>
      ) : done ? (
        <Done>
          Your account is ready. Sign in with your e-mail address and the new password; the server then asks you to
          register a second factor.
        </Done>
      ) : (
        <form onSubmit={onSubmit} noValidate aria-label="Accept invitation">
          <Field>
            <span>Your name</span>
            <Input autoComplete="name" value={name} onChange={(e) => setName(e.target.value)} maxLength={100} />
          </Field>
          <Field>
            <span>Password</span>
            <Input type="password" autoComplete="new-password" value={password} onChange={(e) => setPassword(e.target.value)} maxLength={128} />
          </Field>
          <Field>
            <span>Password again</span>
            <Input type="password" autoComplete="new-password" value={again} onChange={(e) => setAgain(e.target.value)} maxLength={128} />
          </Field>
          <p className="mb-4 text-xs text-muted-foreground">At least 12 characters and not a common password.</p>
          {error && <FormError>{error}</FormError>}
          <Button type="submit" className="h-10 w-full" disabled={busy}>
            {busy ? 'Creating account…' : 'Create account'}
          </Button>
        </form>
      )}
    </Shell>
  );
}

/** /password-reset#token: a new password after an administrator started the reset (FR-IAM-004). */
export function PasswordResetPage() {
  const token = useLinkToken();
  const [password, setPassword] = useState('');
  const [again, setAgain] = useState('');
  const [code, setCode] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [done, setDone] = useState(false);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const problem = passwordProblem(password, again);
    if (problem) {
      setError(problem);
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await usersApi.completePasswordReset(token, password, code.trim() || null);
      setDone(true);
    } catch (failure) {
      setPassword('');
      setAgain('');
      setError(
        failure instanceof ApiError && failure.code === 'link_refused'
          ? 'This reset link is not valid: it was used or has ended. Ask your administrator for a new one.'
          : failure instanceof ApiError && failure.code === 'code_refused'
            ? 'The code from your authenticator app was not accepted. Try the current code.'
            : failure instanceof ApiError && failure.code === 'verification_required'
              ? 'This account needs a second-factor code to reset the password, and second-factor verification is not available yet. Nothing was changed.'
              : failure instanceof ApiError && failure.field === 'newPassword'
                ? 'The server refused this password: it is too short, too long or too common.'
                : describeError(failure),
      );
    } finally {
      setBusy(false);
    }
  }

  return (
    <Shell icon={KeyRound} title="Choose a new password" intro="Your administrator started a password reset for your account.">
      {!token ? (
        <Alert variant="warning">This address has no reset link in it. Open the full link you received.</Alert>
      ) : done ? (
        <Done>Your password is changed and every earlier session ended. Sign in with the new password.</Done>
      ) : (
        <form onSubmit={onSubmit} noValidate aria-label="Reset password">
          <Field>
            <span>New password</span>
            <Input type="password" autoComplete="new-password" value={password} onChange={(e) => setPassword(e.target.value)} maxLength={128} />
          </Field>
          <Field>
            <span>New password again</span>
            <Input type="password" autoComplete="new-password" value={again} onChange={(e) => setAgain(e.target.value)} maxLength={128} />
          </Field>
          <Field>
            <span>Code from your authenticator app (if you have one)</span>
            <Input inputMode="numeric" autoComplete="one-time-code" value={code} onChange={(e) => setCode(e.target.value)} maxLength={10} />
          </Field>
          {error && <FormError>{error}</FormError>}
          <Button type="submit" className="h-10 w-full" disabled={busy}>
            {busy ? 'Saving…' : 'Set new password'}
          </Button>
        </form>
      )}
    </Shell>
  );
}
