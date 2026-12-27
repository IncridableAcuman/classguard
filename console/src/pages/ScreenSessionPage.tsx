import { useEffect, useRef, useState } from 'react';
import { Link, useParams } from 'react-router';
import { describeError } from '../api/client';
import { screenApi, screenOpen, type ScreenSession } from '../api/screen';
import { ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { L, t } from '../i18n';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { PageActions, PageHeader } from '../components/ui/page-header';

const END_REASON: Record<string, string> = {
  viewer: L('ended by the viewer'),
  user: L('stopped by the person at the computer'),
  refused: L('refused by the person at the computer'),
  no_answer: L('nobody answered'),
  idle: L('the viewer left'),
  time_limit: L('the 60-minute limit was reached'),
  agent_lost: L('the computer stopped sending'),
  not_supported: L('not supported on this computer'),
  failed: L('the question could not be shown'),
};

/** One line for a session's state and how it ended. */
export function screenStateText(s: ScreenSession): string {
  if (s.state === 'requested') return t('Waiting for the answer');
  if (s.state === 'active') return t('Running');
  const label = s.endReason ? END_REASON[s.endReason] : undefined;
  const reason = label ? t(label) : '';
  const state = s.state === 'refused' ? t('Refused') : s.state === 'expired' ? t('Not started') : t('Ended');
  return reason ? `${state}: ${reason}` : state;
}

/** Polling rhythm: the state every 2 seconds, a picture every second while running. */
export const STATE_EVERY = 2000;
export const FRAME_EVERY = 1000;

/**
 * The viewer of one screen session (D-270). Only the person who asked sees it; the picture is the latest one the
 * computer sent and is never stored.
 */
export function ScreenSessionPage() {
  const { id = '' } = useParams();
  const [session, setSession] = useState<ScreenSession | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [picture, setPicture] = useState<string | null>(null);
  const [ending, setEnding] = useState(false);
  const toast = useToast();
  const url = useRef<string | null>(null);

  useEffect(() => {
    let stop = false;
    const control = new AbortController();
    async function poll() {
      while (!stop) {
        try {
          const s = await screenApi.get(id, control.signal);
          if (stop) return;
          setSession(s);
          setError(null);
          if (!screenOpen(s)) return;
        } catch (failure) {
          if (stop) return;
          setError(failure);
        }
        await new Promise((r) => setTimeout(r, STATE_EVERY));
      }
    }
    void poll();
    return () => { stop = true; control.abort(); };
  }, [id]);

  const running = session?.state === 'active';
  useEffect(() => {
    if (!running) return;
    let stop = false;
    const control = new AbortController();
    async function frames() {
      while (!stop) {
        try {
          const f = await screenApi.frame(id, control.signal);
          if (stop) return;
          if (f.kind === 'picture') {
            const next = URL.createObjectURL(f.blob);
            if (url.current) URL.revokeObjectURL(url.current);
            url.current = next;
            setPicture(next);
          } else if (f.kind === 'ended') {
            setSession(await screenApi.get(id, control.signal));
            return;
          }
        } catch {
          if (stop) return;
        }
        await new Promise((r) => setTimeout(r, FRAME_EVERY));
      }
    }
    void frames();
    return () => { stop = true; control.abort(); };
  }, [id, running]);

  useEffect(() => () => { if (url.current) URL.revokeObjectURL(url.current); }, []);

  async function end() {
    setEnding(true);
    try {
      setSession(await screenApi.end(id));
      setPicture(null);
    } catch (failure) {
      toast('error', describeError(failure));
    } finally {
      setEnding(false);
    }
  }

  if (!session && error) return <ErrorState message={describeError(error)} />;
  if (!session) return <Loading label={t('Loading the screen session')} />;
  const open = screenOpen(session);
  return (
    <section aria-labelledby="screen-session-title">
      <PageHeader>
        <div>
          <h1 id="screen-session-title">{t('Screen of {device}', { device: session.deviceName })}</h1>
          <p className="text-muted-foreground">
            <Badge variant={session.state === 'active' ? 'success' : open ? 'info' : 'neutral'}>{screenStateText(session)}</Badge>
          </p>
        </div>
        <PageActions>
          <Button variant="outline" asChild><Link to={`/devices/${session.deviceId}`}>{t('Back to the computer')}</Link></Button>
          {open && <Button variant="destructive" onClick={end} disabled={ending}>{t('End session')}</Button>}
        </PageActions>
      </PageHeader>
      {session.state === 'requested' && (
        <p role="status">{t('The question is shown on the computer. The picture appears when the person accepts.')}</p>
      )}
      {session.state === 'active' && (picture
        ? <img src={picture} alt={t('Screen of {device}', { device: session.deviceName })} className="w-full rounded-lg border" />
        : <p role="status">{t('Waiting for the first picture…')}</p>)}
    </section>
  );
}
