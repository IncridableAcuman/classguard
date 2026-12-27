import { useState } from 'react';
import { Hourglass } from 'lucide-react';
import { useAuth } from '../auth/AuthContext';
import { describeError } from '../api/client';
import { usersApi } from '../api/users';
import { dateTime } from '../format';
import { t } from '../i18n';
import { Button } from './ui/button';
import { useToast } from './Toasts';
import { useLoad } from './useLoad';

/**
 * FR-IAM-009/4 (map 1.11): when the password and the second factor of one account are reset within 7 days, the second
 * reset waits 24 hours. The user and whoever may manage the user see it here and may stop it. {@code own} shows it to
 * the signed-in user about their own account; else it describes the user {@code userId} for an administrator.
 */
export function PendingResetNotice({ userId, name, own = false, refresh = 0 }: {
  userId: string;
  name?: string;
  own?: boolean;
  /** Changes when the caller started a reset, to read it again. */
  refresh?: number;
}) {
  const toast = useToast();
  const [stopped, setStopped] = useState(0);
  const [busy, setBusy] = useState(false);
  const loaded = useLoad((signal) => usersApi.pendingReset(userId, signal).catch(() => null), [userId, refresh, stopped]);
  const pending = loaded.data?.pending;
  if (!pending) return null;

  const stop = async () => {
    setBusy(true);
    try {
      await usersApi.stopPendingReset(userId);
      toast('success', t('The waiting reset is stopped.'));
      setStopped((n) => n + 1);
    } catch (error) {
      toast('error', describeError(error));
      setStopped((n) => n + 1);
    } finally {
      setBusy(false);
    }
  };

  const vars = { by: pending.requestedByName ?? t('An administrator'), time: dateTime(pending.effectiveAt), name: name ?? '' };
  let text: string;
  if (own) {
    text = pending.kind === 'password'
      ? t('{by} reset your password soon after your second factor. The new password works from {time}. If you did not ask for this, stop it now.', vars)
      : t('{by} reset your second factor soon after your password. It takes effect at {time}. If you did not ask for this, stop it now.', vars);
  } else {
    text = pending.kind === 'password'
      ? t('The password reset of {name} waits until {time}, because the second factor was reset in the last 7 days. The user and every owner were told.', vars)
      : t('The second factor reset of {name} waits until {time}, because the password was reset in the last 7 days. The user and every owner were told.', vars);
  }
  return (
    <div role="alert" data-print-hide data-testid="pending-reset"
      className="mb-4 flex flex-col gap-2 rounded-lg border border-warning/30 bg-warning/10 px-4 py-3 text-sm text-foreground sm:flex-row sm:items-center">
      <Hourglass className="size-4 shrink-0" aria-hidden="true" />
      <span className="flex-1">{text}</span>
      <Button type="button" size="sm" variant="outline" disabled={busy} onClick={() => void stop()}>
        {t('Stop the reset')}
      </Button>
    </div>
  );
}

/** The banner for the signed-in user about their own account. */
export function OwnPendingReset() {
  const { me } = useAuth();
  if (!me?.organization || me.passwordChangeRequired) return null;
  return <PendingResetNotice userId={me.user.id} own />;
}
