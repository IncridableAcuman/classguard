import { useState, type FormEvent } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router';
import { useAuth } from '../auth/AuthContext';
import { ApiError, describeError } from '../api/client';
import { motion } from 'framer-motion';
import { ArrowLeft, ArrowRight, Building2, Globe, LoaderCircle, Lock, Mail, Monitor, ShieldCheck } from 'lucide-react';
import { Logo } from '../components/Logo';
import { GuardLoader } from '../components/GuardLoader';
import { LanguageSwitcher } from '../components/LanguageSwitcher';
import { Alert, FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { SecondStepForm } from './SecondStepForm';
import { PublicSupportContact } from '../components/SupportContact';
import { LANDING_URL } from '../lib/landing';
import { L, t } from '../i18n';

/**
 * Sign-in with the organization's sign-in name, e-mail and password (FR-IAM-001, D-05), then the second factor
 * (D-181). With ?operator a Platform Operator signs in with e-mail and password only. The password stays only in this
 * form's memory and is sent once in the request body.
 */
export function SignInPage() {
  const { me, signIn, sessionEnded } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const from = (location.state as { from?: string } | null)?.from ?? '/dashboard';
  const [signInName, setSignInName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const [step, setStep] = useState<'password' | 'register_factor' | 'verify_factor'>('password');
  const operator = new URLSearchParams(location.search).has('operator');

  if (me) return <Navigate to={from} replace />;

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setMessage(null);
    if ((!operator && !signInName.trim()) || !email.trim() || !password) {
      setMessage(operator ? t('Enter your e-mail address and your password.')
        : t('Enter the organization sign-in name, your e-mail address and your password.'));
      return;
    }
    setBusy(true);
    try {
      const outcome = await signIn(operator ? null : signInName.trim(), email.trim(), password);
      setPassword('');
      if (outcome !== 'signed_in') {
        setStep(outcome);
      } else {
        navigate(from, { replace: true });
      }
    } catch (error) {
      setPassword('');
      setMessage(
        error instanceof ApiError && error.code === 'sign_in_refused'
          ? operator ? t('Sign-in refused. Check the e-mail address and password.')
            : t('Sign-in refused. Check the sign-in name, e-mail address and password.')
          : describeError(error),
      );
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="relative grid min-h-screen lg:grid-cols-[1.05fr_1fr]">
      <aside className="relative hidden overflow-hidden bg-[oklch(0.2_0.05_270)] p-12 text-white lg:flex lg:flex-col">
        <div aria-hidden="true" className="absolute inset-0 bg-[radial-gradient(60%_60%_at_20%_10%,oklch(0.55_0.22_264/0.55),transparent),radial-gradient(50%_50%_at_90%_90%,oklch(0.6_0.2_300/0.45),transparent)]" />
        <div aria-hidden="true" className="absolute inset-0 bg-[linear-gradient(to_right,rgb(255_255_255/0.05)_1px,transparent_1px),linear-gradient(to_bottom,rgb(255_255_255/0.05)_1px,transparent_1px)] bg-[size:44px_44px] [mask-image:radial-gradient(ellipse_at_center,black_30%,transparent_75%)]" />
        <div className="relative flex items-center gap-2.5">
          <span className="inline-grid size-10 place-items-center rounded-xl bg-white/10 ring-1 ring-white/20 backdrop-blur">
            <ShieldCheck className="size-5" aria-hidden="true" />
          </span>
          <span className="text-lg font-semibold tracking-tight">ClassGuard</span>
        </div>
        <motion.div
          className="relative mt-auto max-w-md"
          initial={{ opacity: 0, y: 16 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.6, ease: [0.22, 1, 0.36, 1] }}
        >
          <h2 className="mb-4 text-3xl leading-tight font-semibold tracking-tight">
            {t('Calm, focused classrooms on every school computer.')}
          </h2>
          <p className="text-white/70">
            {t('Manage devices, rooms, website rules and lesson timetables of your organization from one console.')}
          </p>
          <ul className="m-0 list-none p-0 mt-8 grid gap-3 text-sm text-white/85">
            {[
              [Monitor, L('Every computer and its connection at a glance')],
              [Globe, L('Website rules that follow the lesson timetable')],
              [Lock, L('Every change recorded in the audit trail')],
            ].map(([Icon, text]) => {
              const I = Icon as typeof Monitor;
              return (
                <li key={text as string} className="flex items-center gap-3">
                  <span className="inline-grid size-8 place-items-center rounded-lg bg-white/10 ring-1 ring-white/15">
                    <I className="size-4" aria-hidden="true" />
                  </span>
                  {t(text as string)}
                </li>
              );
            })}
          </ul>
        </motion.div>
        <p className="relative mt-12 text-xs text-white/50">© ClassGuard</p>
      </aside>

      <div className="relative flex items-center justify-center p-6 sm:p-12">
        <LanguageSwitcher className="absolute top-4 right-4" />
        {busy && <GuardLoader label={t('Signing in')} />}
        {step !== 'password' ? (
          <SecondStepForm
            step={step}
            onRestart={(text) => {
              setStep('password');
              setMessage(text);
            }}
            onRegister={() => setStep('register_factor')}
          />
        ) : (
        <motion.form
          className="flex w-full max-w-sm flex-col"
          onSubmit={onSubmit}
          noValidate
          aria-labelledby="signin-title"
          initial={{ opacity: 0, y: 12 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.45, ease: [0.22, 1, 0.36, 1] }}
        >
          <Logo className="lg:hidden" />
          <h1 id="signin-title" className="mt-8 text-3xl lg:mt-0">
            {operator ? t('Operator sign-in') : t('Sign in')}
          </h1>
          <p className="text-muted-foreground mb-8 text-sm">
            {operator ? t('Sign in to manage the ClassGuard platform.') : t("Welcome back. Sign in to your organization's console.")}
          </p>
          {sessionEnded && (
            <Alert as="p" role="status">
              {t('Your session has ended. Sign in again to continue.')}
            </Alert>
          )}
          {!operator && (
          <Field>
            <span>{t('Organization sign-in name')}</span>
            <span className="relative">
              <Building2 className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" aria-hidden="true" />
              <Input className="w-full pl-9"
               
                name="signInName"
                autoComplete="organization"
                placeholder="your-school"
                value={signInName}
                onChange={(e) => setSignInName(e.target.value)}
                required
              />
            </span>
          </Field>
          )}
          <Field>
            <span>{t('E-mail address')}</span>
            <span className="relative">
              <Mail className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" aria-hidden="true" />
              <Input className="w-full pl-9"
               
                name="email"
                type="email"
                autoComplete="username"
                placeholder="name@school.uz"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                required
              />
            </span>
          </Field>
          <Field>
            <span>{t('Password')}</span>
            <span className="relative">
              <Lock className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" aria-hidden="true" />
              <Input className="w-full pl-9"
               
                name="password"
                type="password"
                autoComplete="current-password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                required
              />
            </span>
          </Field>
          {message && (
            <FormError>
              {message}
            </FormError>
          )}
          <Button className="mt-2 h-10 w-full" type="submit" disabled={busy}>
            {busy ? (
              <LoaderCircle className="animate-spin" aria-hidden="true" />
            ) : null}
            {busy ? t('Signing in…') : t('Sign in')}
            {!busy && <ArrowRight aria-hidden="true" />}
          </Button>
          <p className="text-muted-foreground mt-6 text-center text-xs">
            {t('Protected connection. Your password is sent only once and never stored in the browser.')}
          </p>
          <p className="mt-2 text-center text-xs">
            <Link className="text-muted-foreground underline-offset-4 hover:underline" to={operator ? '/sign-in' : '/sign-in?operator'}>
              {operator ? t('Sign in to an organization instead') : t('Platform operator sign-in')}
            </Link>
          </p>
          <p className="mt-2 text-center text-xs">
            <a className="text-muted-foreground inline-flex items-center gap-1 underline-offset-4 hover:underline" href={LANDING_URL}>
              <ArrowLeft className="size-3" aria-hidden="true" />
              {t('Back to the ClassGuard website')}
            </a>
          </p>
          <PublicSupportContact className="text-muted-foreground mt-6 text-center text-xs" />
        </motion.form>
        )}
      </div>
    </div>
  );
}
