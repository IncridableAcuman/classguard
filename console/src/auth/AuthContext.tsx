import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { ApiError, onSessionEnded } from '../api/client';
import { api } from '../api/endpoints';
import type { Me } from '../api/types';
import { GuardLoader } from '../components/GuardLoader';
import { t } from '../i18n';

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
  // Every caller leaves the console by a full page load after signing out, so the loader stays until then.
  const [signingOut, setSigningOut] = useState(false);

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

  const finishSignIn = useCallback(async () => {
    const current = await api.me();
    setSessionEnded(false);
    setMe(current);
  }, []);

  const signIn = useCallback(async (signInName: string | null, email: string, password: string) => {
    const answer = signInName === null
      ? await api.operatorSignIn(email, password)
      : await api.signIn(signInName, email, password);
    if (answer.nextStep !== 'none') return answer.nextStep;
    await finishSignIn();
    return 'signed_in' as const;
  }, [finishSignIn]);

  const completeSecondStep = useCallback(async (code: string) => {
    const answer = await api.completeSecondStep(code);
    if (answer.nextStep === 'register_factor') return 'register_factor' as const;
    const codes = answer.recoveryCodes ?? [];
    // The recovery codes are shown before the console opens; the page calls finishSignIn afterwards.
    if (codes.length === 0) await finishSignIn();
    return codes;
  }, [finishSignIn]);

  const signOut = useCallback(async () => {
    setSigningOut(true);
    try {
      await api.signOut();
    } catch (error) {
      setSigningOut(false);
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
  return (
    <AuthContext.Provider value={value}>
      {children}
      {signingOut && <GuardLoader label={t('Signing out')} />}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthState {
  const value = useContext(AuthContext);
  if (!value) throw new Error('useAuth outside AuthProvider');
  return value;
}
