import { useEffect, useState, type FormEvent } from 'react';
import { motion } from 'framer-motion';
import { ArrowLeft, Check, Copy, KeyRound, LoaderCircle, ShieldCheck, Smartphone } from 'lucide-react';
import { useAuth } from '../auth/AuthContext';
import { ApiError, describeError } from '../api/client';
import { api } from '../api/endpoints';
import type { FactorRegistration } from '../api/types';
import { Alert, FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { t } from '../i18n';
import { QrCode } from '../components/QrCode';
import { GuardLoader } from '../components/GuardLoader';

type Step = 'register_factor' | 'verify_factor';

/**
 * The second step of the sign-in (D-181, FR-IAM-002). At the first sign-in the account registers an authenticator
 * app (TOTP) and receives 10 recovery codes, shown once; later sign-ins take a code from the app or one recovery
 * code. The pending step is the server's HttpOnly cookie (5 minutes); when it has ended, the person starts again
 * with the password.
 */
export function SecondStepForm({ step, onRestart, onRegister }: {
  step: Step;
  onRestart: (message: string | null) => void;
  /** D-247: the code of an access recovery removed the lost factor; the same step now registers a new one. */
  onRegister?: () => void;
}) {
  const { completeSecondStep, finishSignIn } = useAuth();
  const [registration, setRegistration] = useState<FactorRegistration | null>(null);
  const [code, setCode] = useState('');
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const [recoveryCodes, setRecoveryCodes] = useState<string[] | null>(null);

  useEffect(() => {
    if (step !== 'register_factor') return;
    let current = true;
    api
      .startFactorRegistration()
      .then((answer) => current && setRegistration(answer))
      .catch((failure: unknown) => current && refused(failure));
    return () => {
      current = false;
    };
  }, [step]);

  function refused(failure: unknown) {
    if (failure instanceof ApiError && failure.code === 'sign_in_refused') {
      onRestart(t('The sign-in step has ended (5 minutes or too many wrong codes). Sign in again.'));
    } else {
      setMessage(describeError(failure));
    }
  }

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const typed = code.trim();
    if (!typed) {
      setMessage(step === 'register_factor' ? t('Enter the 6-digit code from your authenticator app.')
        : t('Enter the 6-digit code from your authenticator app or one recovery code.'));
      return;
    }
    setBusy(true);
    setMessage(null);
    try {
      const codes = await completeSecondStep(typed.replace(/\s/g, ''));
      if (codes === 'register_factor') {
        setCode('');
        onRegister?.();
      } else if (codes.length > 0) {
        setRecoveryCodes(codes);
      }
    } catch (failure) {
      setCode('');
      refused(failure);
    } finally {
      setBusy(false);
    }
  }

  if (recoveryCodes) {
    return <RecoveryCodes codes={recoveryCodes} onContinue={finishSignIn} />;
  }

  return (
    <motion.form
      className="flex w-full max-w-sm flex-col"
      onSubmit={onSubmit}
      noValidate
      aria-labelledby="factor-step-title"
      initial={{ opacity: 0, y: 12 }}
      animate={{ opacity: 1, y: 0 }}
    >
      <span className="mb-4 inline-grid size-11 place-items-center rounded-xl bg-primary/10 text-primary">
        {step === 'register_factor' ? <Smartphone aria-hidden="true" /> : <ShieldCheck aria-hidden="true" />}
      </span>
      <h1 id="factor-step-title" className="text-3xl">
        {step === 'register_factor' ? t('Set up your authenticator') : t('Second factor')}
      </h1>
      {step === 'register_factor' ? (
        <>
          <p className="text-muted-foreground mb-4 text-sm">
            {t('ClassGuard needs a second factor for every account. Add this key to an authenticator app (for example Google Authenticator, Microsoft Authenticator or Aegis), then enter the 6-digit code it shows.')}
          </p>
          {registration ? (
            <div className="mb-4 rounded-xl border bg-muted/40 p-4">
              <div className="mb-3 flex flex-col items-center gap-1">
                <QrCode text={registration.otpauthUri} label={t('QR code of the setup key for an authenticator app')} />
                <p className="text-xs text-muted-foreground">{t('Scan it with the authenticator app, or enter the key below.')}</p>
              </div>
              <p className="mb-1 text-xs font-medium text-muted-foreground">{t('Setup key')}</p>
              <p className="font-mono text-base tracking-wider break-all" data-testid="factor-secret">
                {registration.secret.match(/.{1,4}/g)?.join(' ')}
              </p>
              <div className="mt-3 flex flex-wrap gap-2">
                <CopyButton text={registration.secret} label={t('Copy key')} />
                <Button asChild size="sm" variant="outline">
                  <a href={registration.otpauthUri}>{t('Open in authenticator app')}</a>
                </Button>
              </div>
              <p className="mt-3 text-xs text-muted-foreground">
                {t('Choose "time-based", 6 digits, every 30 seconds. Keep this key secret; it is shown only now.')}
              </p>
            </div>
          ) : (
            !message && (
              <p className="mb-4 flex items-center gap-2 text-sm text-muted-foreground" role="status">
                <LoaderCircle className="size-4 animate-spin" aria-hidden="true" /> {t('Preparing a new key…')}
              </p>
            )
          )}
        </>
      ) : (
        <p className="text-muted-foreground mb-6 text-sm">
          {t('Enter the current code from your authenticator app. Without your phone, enter one of your recovery codes; each works only once.')}
        </p>
      )}
      <Field>
        <span>{step === 'register_factor' ? t('Code from the app') : t('Code or recovery code')}</span>
        <Input
          name="code"
          autoComplete="one-time-code"
          inputMode={step === 'register_factor' ? 'numeric' : 'text'}
          maxLength={20}
          value={code}
          onChange={(e) => setCode(e.target.value)}
          autoFocus
        />
      </Field>
      {message && <FormError>{message}</FormError>}
      {busy && <GuardLoader label={t('Signing in')} />}
      <Button className="mt-2 h-10 w-full" type="submit" disabled={busy || (step === 'register_factor' && !registration)}>
        {busy && <LoaderCircle className="animate-spin" aria-hidden="true" />}
        {busy ? t('Checking…') : step === 'register_factor' ? t('Confirm and sign in') : t('Sign in')}
      </Button>
      <Button className="mt-3" type="button" variant="ghost" onClick={() => onRestart(null)} disabled={busy}>
        <ArrowLeft aria-hidden="true" /> {t('Back to password')}
      </Button>
    </motion.form>
  );
}

function RecoveryCodes({ codes, onContinue }: { codes: string[]; onContinue: () => Promise<void> }) {
  const [saved, setSaved] = useState(false);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<string | null>(null);

  function download() {
    const blob = new Blob([`ClassGuard recovery codes\n\n${codes.join('\n')}\n`], { type: 'text/plain' });
    const link = document.createElement('a');
    link.href = URL.createObjectURL(blob);
    link.download = 'classguard-recovery-codes.txt';
    link.click();
    URL.revokeObjectURL(link.href);
  }

  async function next() {
    setBusy(true);
    try {
      await onContinue();
    } catch (failure) {
      setMessage(describeError(failure));
      setBusy(false);
    }
  }

  return (
    <section className="flex w-full max-w-sm flex-col" aria-labelledby="recovery-title">
      <span className="mb-4 inline-grid size-11 place-items-center rounded-xl bg-primary/10 text-primary">
        <KeyRound aria-hidden="true" />
      </span>
      <h1 id="recovery-title" className="text-3xl">
        {t('Save your recovery codes')}
      </h1>
      <p className="text-muted-foreground mb-4 text-sm">
        {t('If you lose your phone, each of these codes signs you in once. They are shown only now; store them somewhere safe.')}
      </p>
      <ol className="m-0 mb-4 grid list-none grid-cols-2 gap-2 rounded-xl border bg-muted/40 p-4 font-mono text-sm" aria-label={t('Recovery codes')}>
        {codes.map((c) => (
          <li key={c}>{c}</li>
        ))}
      </ol>
      <div className="mb-4 flex gap-2">
        <CopyButton text={codes.join('\n')} label={t('Copy all')} />
        <Button size="sm" variant="outline" onClick={download}>
          {t('Download')}
        </Button>
      </div>
      <label className="mb-4 flex items-start gap-2 text-sm">
        <input type="checkbox" className="mt-0.5" checked={saved} onChange={(e) => setSaved(e.target.checked)} />
        {t('I have saved these codes.')}
      </label>
      {message && <FormError>{message}</FormError>}
      {busy && <GuardLoader label={t('Signing in')} />}
      <Button className="h-10 w-full" onClick={next} disabled={!saved || busy}>
        {t('Continue to the console')}
      </Button>
      <Alert as="p" className="mt-4">
        {t('Recovery codes can be replaced later in your profile.')}
      </Alert>
    </section>
  );
}

export function CopyButton({ text, label }: { text: string; label: string }) {
  const [copied, setCopied] = useState(false);
  return (
    <Button
      size="sm"
      variant="outline"
      onClick={() => {
        void navigator.clipboard?.writeText(text).then(() => setCopied(true));
      }}
    >
      {copied ? <Check aria-hidden="true" /> : <Copy aria-hidden="true" />}
      {copied ? t('Copied') : label}
    </Button>
  );
}
