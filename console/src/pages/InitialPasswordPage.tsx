import { useState, type FormEvent } from 'react';
import { motion } from 'framer-motion';
import { KeyRound, LoaderCircle, LogOut } from 'lucide-react';
import { ApiError, describeError } from '../api/client';
import { usersApi } from '../api/users';
import { useAuth } from '../auth/AuthContext';
import { Logo } from '../components/Logo';
import { goToLanding } from '../lib/landing';
import { t } from '../i18n';
import { Alert, FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';

/**
 * The first own password (PO decision 2026-12-26). An account created by the administrator signs in with a one-time
 * password; until it has an own one, the server answers every other request with 403 password_change_required, so the
 * console shows only this page. The session stays after the change; the console then opens.
 */
export function InitialPasswordPage() {
  const { me, finishSignIn, signOut } = useAuth();
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [again, setAgain] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (!current || !next) {
      setError(t('Enter the one-time password and your new password.'));
      return;
    }
    if (next.length < 12 || next.length > 128) {
      setError(t('The new password needs 12 to 128 characters.'));
      return;
    }
    if (next !== again) {
      setError(t('The two new passwords differ.'));
      return;
    }
    if (next === current) {
      setError(t('Choose a password that differs from the one-time password.'));
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await usersApi.setInitialPassword(current, next);
      await finishSignIn();
    } catch (failure) {
      setCurrent('');
      setError(
        failure instanceof ApiError && failure.field === 'currentPassword'
          ? t('The one-time password is wrong.')
          : failure instanceof ApiError && failure.field === 'newPassword'
            ? t('The server refused the new password: it is too short, too long, too common or equals the one-time password.')
            : describeError(failure),
      );
      setBusy(false);
    }
  }

  async function onSignOut() {
    try {
      await signOut();
    } finally {
      goToLanding();
    }
  }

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
            <KeyRound className="size-5" aria-hidden="true" />
          </span>
          <h1 className="text-2xl">{t('Choose your own password')}</h1>
          <p className="mb-6 text-sm text-muted-foreground">
            {me?.user.name
              ? t('{name}, you signed in with a one-time password from your administrator. Set your own password to open the console.', { name: me.user.name })
              : t('You signed in with a one-time password from your administrator. Set your own password to open the console.')}
          </p>
          <Alert as="p" className="mb-4">
            {t('Only you will know the new password. You can change it again any time on your profile page.')}
          </Alert>
          <form onSubmit={onSubmit} noValidate aria-label={t('Choose your own password')}>
            <Field>
              <span>{t('One-time password')}</span>
              <Input type="password" autoComplete="current-password" value={current} onChange={(e) => setCurrent(e.target.value)} maxLength={128} />
            </Field>
            <Field>
              <span>{t('New password')}</span>
              <Input type="password" autoComplete="new-password" value={next} onChange={(e) => setNext(e.target.value)} maxLength={128} />
            </Field>
            <Field>
              <span>{t('New password again')}</span>
              <Input type="password" autoComplete="new-password" value={again} onChange={(e) => setAgain(e.target.value)} maxLength={128} />
            </Field>
            <p className="mb-4 text-xs text-muted-foreground">{t('At least 12 characters and not a common password.')}</p>
            {error && <FormError>{error}</FormError>}
            <Button type="submit" className="h-10 w-full" disabled={busy}>
              {busy && <LoaderCircle className="animate-spin" aria-hidden="true" />}
              {busy ? t('Saving…') : t('Save and open the console')}
            </Button>
          </form>
          <Button variant="ghost" className="mt-3 w-full" onClick={onSignOut} disabled={busy}>
            <LogOut aria-hidden="true" />
            {t('Sign out')}
          </Button>
        </div>
      </motion.div>
    </div>
  );
}
