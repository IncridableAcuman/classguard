import { useState } from 'react';
import { ApiError, describeError } from '../api/client';
import { removalCodeApi, removalCommands, type CreatedRemovalCode } from '../api/removalCode';
import { useLoad } from '../components/useLoad';
import { ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { dateTime } from '../format';
import { Alert } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Card, CardHeader } from '../components/ui/card';
import { t } from '../i18n';

function problem(failure: unknown): string {
  if (failure instanceof ApiError && failure.code === 'rules_key_missing') {
    return t('The server has no rules signing key yet, so the computer could not check a removal code.');
  }
  if (failure instanceof ApiError && failure.code === 'state_conflict') {
    return t('This computer is revoked or retired; it has no agent to remove.');
  }
  return describeError(failure);
}

/**
 * Map 6.15 (D-267): the agent of an enrolled computer is removed only with a one-time removal code. A holder of
 * device.manage creates it here; it is shown once, open for 24 hours, and reaches the computer with its next
 * heartbeat (the computer must be online once). A new code replaces the earlier one; cancelling ends it.
 */
export function RemovalCodeSection({ deviceId, canCreate }: { deviceId: string; canCreate: boolean }) {
  const toast = useToast();
  const state = useLoad((signal) => removalCodeApi.state(deviceId, signal), [deviceId]);
  const [created, setCreated] = useState<CreatedRemovalCode | null>(null);
  const [busy, setBusy] = useState(false);

  async function create() {
    setBusy(true);
    try {
      setCreated(await removalCodeApi.create(deviceId));
      state.reload();
    } catch (failure) {
      toast('error', problem(failure));
    } finally {
      setBusy(false);
    }
  }

  async function cancel() {
    setBusy(true);
    try {
      await removalCodeApi.cancel(deviceId);
      setCreated(null);
      toast('success', t('Removal code cancelled. The computer drops it with its next contact.'));
      state.reload();
    } catch (failure) {
      toast('error', problem(failure));
    } finally {
      setBusy(false);
    }
  }

  async function copy(text: string) {
    try {
      await navigator.clipboard.writeText(text);
      toast('success', t('Copied to the clipboard.'));
    } catch {
      toast('error', t('Copying failed. Select the text and copy it by hand.'));
    }
  }

  const commands = created ? removalCommands(created.code) : null;
  return (
    <Card as="section" aria-labelledby="removal-code-title">
      <CardHeader>
        <h2 id="removal-code-title">{t('Agent removal')}</h2>
        {canCreate && (
          <Button size="sm" variant="outline" onClick={() => void create()} disabled={busy}>
            {state.data?.open ? t('New removal code') : t('Create removal code')}
          </Button>
        )}
      </CardHeader>
      <p className="text-muted-foreground text-sm">
        {t('The agent can be removed from this computer only with a one-time removal code. The code reaches the computer with its next contact, so the computer must be online once after you create it.')}
      </p>
      {state.loading && !state.data ? (
        <Loading label={t('Loading the removal code')} />
      ) : state.error ? (
        <ErrorState message={describeError(state.error)} onRetry={state.reload} />
      ) : (
        <>
          {created && commands && (
            <div className="mt-3" data-testid="removal-code-reveal">
              <Alert as="p" variant="warning" role="alert">
                {t('Copy this code now. It is shown only this once and allows removing the agent from this computer until {time}.', { time: dateTime(created.expiresAt) })}
              </Alert>
              <div className="my-2 flex flex-wrap items-center gap-2.5">
                <code className="rounded-md border bg-card px-3 py-1.5 font-mono text-base tracking-wide select-all"
                  aria-label={t('Removal code')}>{created.code}</code>
                <Button variant="outline" size="sm" onClick={() => void copy(created.code)}>{t('Copy code')}</Button>
              </div>
              <p className="text-muted-foreground text-sm">{t('On Windows, as an administrator, with the installer file:')}</p>
              <code className="block rounded-md border bg-muted/40 px-3 py-1.5 font-mono text-xs break-all select-all"
                aria-label={t('Windows removal command')}>{commands.windows}</code>
              <p className="text-muted-foreground mt-2 text-sm">{t('On Linux:')}</p>
              <code className="block rounded-md border bg-muted/40 px-3 py-1.5 font-mono text-xs break-all select-all"
                aria-label={t('Linux removal command')}>{commands.linux}</code>
            </div>
          )}
          {state.data?.open ? (
            <div className="mt-3 flex flex-wrap items-center gap-2 text-sm" data-testid="removal-code-open">
              <span>
                {t('A removal code is open until {time} (created by {name}).', {
                  time: dateTime(state.data.expiresAt), name: state.data.createdByName ?? '—',
                })}
              </span>
              {canCreate && (
                <Button size="sm" variant="outline" onClick={() => void cancel()} disabled={busy}>{t('Cancel code')}</Button>
              )}
            </div>
          ) : (
            !created && <p className="mt-2 text-sm" data-testid="removal-code-none">{t('No removal code is open.')}</p>
          )}
        </>
      )}
    </Card>
  );
}
