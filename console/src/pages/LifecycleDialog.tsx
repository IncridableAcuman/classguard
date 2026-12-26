import { useState, type FormEvent } from 'react';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { DeviceDetails } from '../api/types';
import { Dialog } from '../components/Dialog';
import { useToast } from '../components/Toasts';
import { Alert, FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Field } from '../components/ui/field';
import { Textarea } from '../components/ui/textarea';

const TEXT = {
  revoke: {
    title: 'Revoke device',
    action: 'Revoke device',
    consequences: [
      'The server ends the trust in this device at once: every credential of the device ends.',
      'The device can never become active again. To manage it again, it must be enrolled as a new device.',
      'The revocation is recorded in the device history and the audit log.',
    ],
  },
  retire: {
    title: 'Retire device',
    action: 'Retire device',
    consequences: [],
  },
} as const;

/**
 * Revoke (FR-DEV-004) or retire (FR-DEV-005) with a required reason. The console shows only what the server
 * answered: a 403 verification_required is reported as a refusal, never as success.
 */
export function LifecycleDialog({
  kind,
  device,
  onClose,
  onDone,
}: {
  kind: 'revoke' | 'retire';
  device: DeviceDetails;
  onClose: () => void;
  onDone: () => void;
}) {
  const toast = useToast();
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [verification, setVerification] = useState(false);
  const text = TEXT[kind];
  const retireConsequences =
    device.state === 'revoked'
      ? [
          'The device is revoked, so it is retired at once without contact.',
          'Removal from the computer is recorded as not confirmed.',
        ]
      : [
          'Retirement is requested. The agent removes ClassGuard at its next contact and confirms it.',
          'Until then the device stays active and keeps its settings.',
        ];

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    setVerification(false);
    const value = reason.trim();
    if (!value) {
      setError('Enter a reason.');
      return;
    }
    if (value.length > 500) {
      setError('The reason can have at most 500 characters.');
      return;
    }
    setBusy(true);
    try {
      const answer = kind === 'revoke' ? await api.revoke(device.id, value) : await api.retire(device.id, value);
      toast(
        'success',
        kind === 'revoke'
          ? `${device.name} is revoked.`
          : answer.state === 'retired'
            ? `${device.name} is retired.`
            : `Retirement of ${device.name} is requested.`,
      );
      onDone();
      onClose();
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'verification_required') {
        setVerification(true);
      } else if (failure instanceof ApiError && failure.field === 'reason') {
        setError('The server refused the reason. It needs 1 to 500 characters.');
      } else {
        setError(describeError(failure));
        if (failure instanceof ApiError && (failure.code === 'state_conflict' || failure.status === 404)) onDone();
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog title={text.title} onClose={onClose} busy={busy}>
      <form onSubmit={onSubmit} noValidate>
        <p>
          <strong>{device.name}</strong>
        </p>
        <ul className="my-3 list-disc space-y-1 pl-5 text-sm">
          {(kind === 'revoke' ? text.consequences : retireConsequences).map((c) => (
            <li key={c}>{c}</li>
          ))}
        </ul>
        <Field>
          <span>Reason (required)</span>
          <Textarea
            name="reason"
            rows={3}
            maxLength={500}
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            aria-invalid={!!error}
            aria-describedby="reason-help"
          />
          <span id="reason-help" className="text-muted-foreground text-xs">
            Stored in the history and the audit log. {reason.trim().length}/500
          </span>
        </Field>
        {verification && (
          <Alert variant="warning" role="alert">
            <strong>Second-factor verification required.</strong> The server refused this action because it needs a
            second-factor verification within the last 5 minutes. Second-factor verification is not available yet
            (decision B-8 is open). Nothing was changed.
          </Alert>
        )}
        {error && (
          <FormError>
            {error}
          </FormError>
        )}
        <div className="mt-6 flex flex-wrap justify-end gap-2">
          <Button variant="outline" onClick={onClose} disabled={busy}>
            Cancel
          </Button>
          <button type="submit" className={`button ${kind === 'revoke' ? 'button-danger' : 'button-primary'}`} disabled={busy}>
            {busy ? 'Working…' : text.action}
          </button>
        </div>
      </form>
    </Dialog>
  );
}
