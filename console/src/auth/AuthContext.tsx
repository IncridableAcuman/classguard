import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { ApiError, onSessionEnded } from '../api/client';
import { api } from '../api/endpoints';
import type { Me } from '../api/types';

export type SignInOutcome = 'signed_in' | 'factor_required';

interface AuthState {
  /** undefined while loading, null when nobody is signed in. */
  me: Me | null | undefined;
  /** Set when the server ended the session (401 session_ended) after it had been valid. */
  sessionEnded: boolean;
  loadError: ApiError | null;
  can: (permission: string) => boolean;
  signIn: (signInName: string, email: string, password: string) => Promise<SignInOutcome>;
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

  const signIn = useCallback(async (signInName: string, email: string, password: string) => {
    const answer = await api.signIn(signInName, email, password);
    if (answer.nextStep !== 'none') return 'factor_required' as const;
    const current = await api.me();
    setSessionEnded(false);
    setMe(current);
    return 'signed_in' as const;
  }, []);

  const signOut = useCallback(async () => {
    try {
      await api.signOut();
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
      signOut,
      reload: () => setAttempt((n) => n + 1),
    }),
    [me, sessionEnded, loadError, signIn, signOut],
  );
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthState {
  const value = useContext(AuthContext);
  if (!value) throw new Error('useAuth outside AuthProvider');
  return value;
}
