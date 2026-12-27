import { useState } from 'react';
import { useNavigate } from 'react-router';
import { describeError, ApiError } from '../api/client';
import { screenApi, type ScreenSession } from '../api/screen';
import { Dialog } from '../components/Dialog';
import { ErrorState } from '../components/States';
import { useLoad } from '../components/useLoad';
import { dateTime } from '../format';
import { t } from '../i18n';
import { FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Checkbox } from '../components/ui/checkbox';
import { screenStateText } from './ScreenSessionPage';

/**
 * Screen viewing of one computer (map 11.7 and 11.8, D-270): ask the person at the computer, and the latest sessions.
 * Asking needs device.manage and a fresh verification; the person at the computer must accept.
 */
export function ScreenSection({ deviceId, deviceName, active, manage }: {
  deviceId: string; deviceName: string; active: boolean; manage: boolean;
}) {
  const history = useLoad((signal) => screenApi.history(deviceId, signal), [deviceId]);
  const [asking, setAsking] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [control, setControl] = useState(false);
  const navigate = useNavigate();

  async function ask() {
    setBusy(true);
    setProblem(null);
    try {
      const session = await screenApi.request(deviceId, control);
      navigate(`/screen-sessions/${session.id}`);
    } catch (failure) {
      setBusy(false);
      if (failure instanceof ApiError && failure.code === 'session_open') {
        setProblem(t('A screen session of this computer is already open.'));
      } else if (failure instanceof ApiError && failure.code === 'device_not_active') {
        setProblem(t('The computer is not active.'));
      } else {
        setProblem(describeError(failure));
      }
    }
  }

  return (
    <Card className="mb-5" role="region" aria-labelledby="screen-title">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 id="screen-title">{t('Screen')}</h2>
        {manage && active && <Button onClick={() => setAsking(true)}>{t('Ask to see the screen')}</Button>}
      </div>
      <p className="text-muted-foreground text-sm">
        {t('The person at the computer is asked first and sees a banner with a stop button while you watch. Nothing is recorded.')}
      </p>
      {history.error ? <ErrorState message={describeError(history.error)} onRetry={history.reload} />
        : (history.data?.items.length ?? 0) > 0 && (
          <ul className="mt-2 divide-y text-sm">
            {history.data!.items.map((s: ScreenSession) => (
              <li key={s.id} className="flex flex-wrap justify-between gap-2 py-2">
                <span>
                  {dateTime(s.createdAt)} · {s.requestedByName}
                  {s.control && ` · ${t('with control ({count} inputs)', { count: s.inputs })}`}
                </span>
                <span className="text-muted-foreground">{screenStateText(s)}</span>
              </li>
            ))}
          </ul>
        )}
      {asking && (
        <Dialog title={t('Ask to see the screen of {device}', { device: deviceName })} onClose={() => setAsking(false)} busy={busy}>
          <p>{t('A question with your name appears on the computer. You see the screen only if the person accepts; they can stop it at any time. The request and its answer are written to the audit log.')}</p>
          <label className="mt-4 flex items-start gap-2">
            <Checkbox className="mt-1" checked={control} onChange={(e) => setControl(e.target.checked)} />
            <span>
              {t('Also control the mouse and keyboard')}
              <span className="text-muted-foreground block text-sm">
                {t('The question and the banner on the computer say so. Clicks, scrolling, typed text and a few common keys only; no system keys and no windows that need administrator rights.')}
              </span>
            </span>
          </label>
          {problem && <FormError>{problem}</FormError>}
          <div className="mt-6 flex justify-end gap-2">
            <Button variant="outline" onClick={() => setAsking(false)} disabled={busy}>{t('Cancel')}</Button>
            <Button onClick={ask} disabled={busy}>{t('Ask')}</Button>
          </div>
        </Dialog>
      )}
    </Card>
  );
}
