import { useCallback, useEffect, useRef, useState, type FormEvent, type ReactNode } from 'react';
import { ApiError, describeError, onVerificationRequired } from '../api/client';
import { api } from '../api/endpoints';
import { Dialog } from './Dialog';
import { FormError } from './ui/alert';
import { Button } from './ui/button';
import { Field } from './ui/field';
import { Input } from './ui/input';
import { t } from '../i18n';

/**
 * Verification "V" of the own session (FR-IAM-005, D-181 Q5). When a route answers 403 verification_required, this
 * dialog asks for a code from the authenticator app; after a correct code the request is sent once more, so every
 * page with such an action works without its own code. A recovery code is not accepted here.
 */
export function VerifyProvider({ children }: { children: ReactNode }) {
  const [open, setOpen] = useState(false);
  const waiting = useRef<((verified: boolean) => void) | null>(null);

  const ask = useCallback(
    () =>
      new Promise<boolean>((resolve) => {
        // A second request while the dialog is open waits for the same answer.
        const earlier = waiting.current;
        waiting.current = (verified) => {
          earlier?.(verified);
          resolve(verified);
        };
        setOpen(true);
      }),
    [],
  );

  useEffect(() => {
    onVerificationRequired(ask);
    return () => onVerificationRequired(null);
  }, [ask]);

  function finish(verified: boolean) {
    const resolve = waiting.current;
    waiting.current = null;
    setOpen(false);
    resolve?.(verified);
  }

  return (
    <>
      {children}
      {open && <VerifyDialog onDone={finish} />}
    </>
  );
}

export function VerifyDialog({ onDone }: { onDone: (verified: boolean) => void }) {
  const [code, setCode] = useState('');
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<string | null>(null);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const typed = code.replace(/\s/g, '');
    if (!/^\d{6}$/.test(typed)) {
      setMessage(t('Enter the 6-digit code from your authenticator app.'));
      return;
    }
    setBusy(true);
    setMessage(null);
    try {
      await api.verifySession(typed);
      onDone(true);
    } catch (failure) {
      setCode('');
      if (failure instanceof ApiError && failure.code === 'session_ended') {
        onDone(false);
        return;
      }
      setMessage(describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog title={t('Confirm it is you')} onClose={() => onDone(false)} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        <p className="text-muted-foreground">
          {t('This action needs a recent second-factor check. Enter the current code from your authenticator app.')}
        </p>
        <Field>
          <span>{t('Authenticator code')}</span>
          <Input
            name="code"
            inputMode="numeric"
            autoComplete="one-time-code"
            maxLength={7}
            value={code}
            onChange={(e) => setCode(e.target.value)}
            data-autofocus
          />
        </Field>
        {message && <FormError>{message}</FormError>}
        <div className="mt-2 flex justify-end gap-2">
          <Button type="button" variant="outline" onClick={() => onDone(false)} disabled={busy}>
            {t('Cancel')}
          </Button>
          <Button type="submit" disabled={busy}>
            {busy ? t('Checking…') : t('Confirm')}
          </Button>
        </div>
      </form>
    </Dialog>
  );
}
