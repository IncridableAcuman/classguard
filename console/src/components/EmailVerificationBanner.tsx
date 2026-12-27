import { useEffect, useRef, useState, type FormEvent } from 'react';
import { MailCheck } from 'lucide-react';
import { useAuth } from '../auth/AuthContext';
import { ApiError } from '../api/client';
import { emailVerificationApi, type EmailVerificationState } from '../api/emailVerification';
import { t } from '../i18n';
import { Button } from './ui/button';
import { Input } from './ui/input';
import { useToast } from './Toasts';
import { useLoad } from './useLoad';

/**
 * D-243 (map 1.16): while the organization's e-mail is on, a user whose address is not verified is asked for the
 * 6-digit code e-mailed to it. The first code is sent by itself when the banner appears and none is valid; "Later"
 * hides the banner until the next sign-in. Without e-mail nothing is shown: the account works, not verified.
 */
export function EmailVerificationBanner() {
  const { me } = useAuth();
  const member = !!me?.organization && !me.passwordChangeRequired;
  const loaded = useLoad((signal) => (member ? emailVerificationApi.state(signal).catch(() => null) : Promise.resolve(null)),
    [member]);
  const [state, setState] = useState<EmailVerificationState | null>(null);
  const [hidden, setHidden] = useState(false);
  const [code, setCode] = useState('');
  const [message, setMessage] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const sentOnce = useRef(false);
  const toast = useToast();

  useEffect(() => { setState(loaded.data ?? null); }, [loaded.data]);

  const send = async (byItself: boolean) => {
    setBusy(true);
    try {
      const sent = await emailVerificationApi.send();
      setState((s) => (s ? { ...s, codeSentAt: new Date().toISOString(), codeExpiresAt: sent.expiresAt } : s));
      setMessage(t('We sent a 6-digit code to {email}. It may take a minute to arrive.', { email: me?.user.email ?? '' }));
    } catch (error) {
      if (error instanceof ApiError && error.code === 'too_soon') {
        if (!byItself) setMessage(t('A code was sent less than a minute ago. Wait a little, then ask again.'));
      } else if (error instanceof ApiError && error.code === 'already_verified') {
        setState((s) => (s ? { ...s, verified: true } : s));
      } else if (!byItself) {
        setMessage(t('The code could not be sent. Try again later.'));
      }
    } finally {
      setBusy(false);
    }
  };

  const pending = !!state && !state.verified && state.emailAvailable;
  useEffect(() => {
    if (pending && !state?.codeSentAt && !sentOnce.current) {
      sentOnce.current = true;
      void send(true);
    }
  }, [pending]);

  if (!member || !pending || hidden) return null;

  const confirm = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    try {
      await emailVerificationApi.confirm(code.trim());
      setState((s) => (s ? { ...s, verified: true } : s));
      toast('success', t('Your e-mail address is confirmed.'));
    } catch (error) {
      if (error instanceof ApiError && error.code === 'wrong_code') {
        setMessage(t('The code is not right. Check the latest e-mail and try again.'));
      } else if (error instanceof ApiError && error.code === 'no_code') {
        setMessage(t('The code has expired or was entered wrong too often. Ask for a new one.'));
      } else {
        setMessage(t('The code could not be checked. Try again later.'));
      }
    } finally {
      setBusy(false);
    }
  };

  return (
    <div role="status" data-print-hide data-testid="email-verification-banner"
      className="mb-4 rounded-lg border border-info/30 bg-info/10 px-4 py-3 text-sm text-foreground">
      <form onSubmit={confirm} className="flex flex-col gap-2 sm:flex-row sm:items-center">
        <MailCheck className="size-4 shrink-0" aria-hidden="true" />
        <span className="flex-1">
          {t('Confirm your e-mail address {email}: enter the code we e-mailed to it.', { email: me?.user.email ?? '' })}
          {message && <span className="block text-muted-foreground" aria-live="polite">{message}</span>}
        </span>
        <Input aria-label={t('Confirmation code')} inputMode="numeric" autoComplete="one-time-code" maxLength={6}
          pattern="[0-9]{6}" placeholder="123456" value={code} onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))}
          className="w-28" />
        <Button type="submit" size="sm" disabled={busy || code.length !== 6}>{t('Confirm')}</Button>
        <Button type="button" size="sm" variant="outline" disabled={busy} onClick={() => void send(false)}>
          {t('Send a new code')}
        </Button>
        <Button type="button" size="sm" variant="ghost" onClick={() => setHidden(true)}>{t('Later')}</Button>
      </form>
    </div>
  );
}
