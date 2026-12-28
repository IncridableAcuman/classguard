import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { ApiError, onSessionEnded } from '../api/client';
import { api } from '../api/endpoints';
import type { Me } from '../api/types';
import { GuardLoader } from '../components/GuardLoader';
import { setVocabularyOf, t } from '../i18n';

/**
 * Signing in and out answer in a few milliseconds locally, so the shield loader would only flash: these steps last at
 * least this long, success or failure. Unit tests run without the wait.
 */
const MIN_WAIT_MS = import.meta.env.MODE === 'test' ? 0 : 1600;

async function atLeast<T>(work: Promise<T>): Promise<T> {
  const wait = new Promise((resolve) => setTimeout(resolve, MIN_WAIT_MS));
  try {
    return await work;
  } finally {
    await wait;
  }
}

export type SignInOutcome = 'signed_in' | 'register_factor' | 'verify_factor';

interface AuthState {
  /** undefined while loading, null when nobody is signed in. */
  me: Me | null | undefined;
  /** Set when the server ended the session (401 session_ended) after it had been valid. */
  sessionEnded: boolean;
  loadError: ApiError | null;
  can: (permission: string) => boolean;
  /** The password step; an operator signs in without a sign-in name (signInName null). */
  signIn: (signInName: string | null, email: string, password: string) => Promise<SignInOutcome>;
  /** The second step (D-181); answers the recovery codes after a registration, else an empty list. */
  /** The recovery codes after a registration, or 'register_factor' after an access recovery code (D-247). */
  completeSecondStep: (code: string) => Promise<string[] | 'register_factor'>;
  /** Loads the signed-in account after the recovery codes were shown. */
  finishSignIn: () => Promise<void>;
  signOut: () => Promise<void>;
  reload: () => void;
}

const AuthContext = createContext<AuthState | null>(null);

/**
 * The signed-in user as the server describes it (GET /api/v1/me). The permissions only decide what the console
 * shows; the server decides every request again (FR-IAM-007).
 */
export function AuthProvider({ children }: { children: ReactNode }) {
  const [me, setMe] = useState<Me | null | undefined>(undefined);
  const [sessionEnded, setSessionEnded] = useState(false);
  const [loadError, setLoadError] = useState<ApiError | null>(null);
  const [attempt, setAttempt] = useState(0);
  /**
   * The one full-screen wait of the console: signing in, the second step and signing out show the shield loader here,
   * so it fades in and out smoothly instead of each page drawing its own.
   */
  const [waiting, setWaiting] = useState<string | null>(null);
  const wait = useCallback(<T,>(label: string, work: () => Promise<T>): Promise<T> => {
    setWaiting(label);
    return atLeast(work()).finally(() => setWaiting(null));
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    api
      .me(controller.signal)
      .then((answer) => {
        setMe(answer);
        setLoadError(null);
      })
      .catch((error: unknown) => {
        if (controller.signal.aborted) return;
        if (error instanceof ApiError && error.status === 401) {
          setMe(null);
          setLoadError(null);
        } else {
          setLoadError(error instanceof ApiError ? error : new ApiError(0, null));
          setMe(null);
        }
      });
    return () => controller.abort();
  }, [attempt]);

  useEffect(() => {
    onSessionEnded(() => {
      setMe((current) => {
        if (current) setSessionEnded(true);
        return null;
      });
    });
    return () => onSessionEnded(null);
  }, []);

  const loadMe = useCallback(async () => {
    const current = await api.me();
    setSessionEnded(false);
    setMe(current);
  }, []);

  const finishSignIn = useCallback(() => wait(t('Signing in'), loadMe), [wait, loadMe]);

  const signIn = useCallback((signInName: string | null, email: string, password: string) => wait(t('Signing in'), async () => {
    const answer = signInName === null
      ? await api.operatorSignIn(email, password)
      : await api.signIn(signInName, email, password);
    if (answer.nextStep !== 'none') return answer.nextStep;
    await loadMe();
    return 'signed_in' as const;
  }), [wait, loadMe]);

  const completeSecondStep = useCallback((code: string) => wait(t('Signing in'), async () => {
    const answer = await api.completeSecondStep(code);
    if (answer.nextStep === 'register_factor') return 'register_factor' as const;
    const codes = answer.recoveryCodes ?? [];
    // The recovery codes are shown before the console opens; the page calls finishSignIn afterwards.
    if (codes.length === 0) await loadMe();
    return codes;
  }), [wait, loadMe]);

  const signOut = useCallback(async () => {
    // Every caller leaves the console by a full page load after signing out, so the loader stays until then.
    setWaiting(t('Signing out'));
    try {
      await atLeast(api.signOut());
    } catch (error) {
      setWaiting(null);
      throw error;
    } finally {
      setMe(null);
      setSessionEnded(false);
    }
  }, []);

  const value = useMemo<AuthState>(
    () => ({
      me,
      sessionEnded,
      loadError,
      can: (permission: string) => !!me && me.permissions.includes(permission),
      signIn,
      completeSecondStep,
      finishSignIn,
      signOut,
      reload: () => setAttempt((n) => n + 1),
    }),
    [me, sessionEnded, loadError, signIn, completeSecondStep, finishSignIn, signOut],
  );
  // D-288: set before the children draw their texts, so the first page already uses the organization's words.
  setVocabularyOf(me?.organization?.kind);
  return (
    <AuthContext.Provider value={value}>
      {children}
      <GuardLoader label={waiting ?? (me === undefined ? t('Loading your session') : null)} />
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthState {
  const value = useContext(AuthContext);
  if (!value) throw new Error('useAuth outside AuthProvider');
  return value;
}
