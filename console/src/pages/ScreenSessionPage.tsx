import { useCallback, useEffect, useRef, useState, type KeyboardEvent, type MouseEvent, type WheelEvent } from 'react';
import { Link, useParams } from 'react-router';
import { describeError } from '../api/client';
import { SCREEN_KEYS, screenApi, screenOpen, type ScreenInput, type ScreenSession } from '../api/screen';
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

/** Browser key names to the computer's key names (D-272); other keys are not sent. */
const KEY_NAMES: Record<string, string> = {
  Enter: 'enter', Tab: 'tab', Backspace: 'backspace', Escape: 'escape', Delete: 'delete', ArrowUp: 'up',
  ArrowDown: 'down', ArrowLeft: 'left', ArrowRight: 'right', Home: 'home', End: 'end', PageUp: 'pageup',
  PageDown: 'pagedown', F5: 'f5', F4: 'f4',
};

/** The input a key press means for the computer, or null when it is not sent. */
export function keyInput(e: { key: string; ctrlKey: boolean; altKey: boolean; metaKey: boolean; shiftKey: boolean }): ScreenInput | null {
  if (e.metaKey) return null;
  if (!e.ctrlKey && !e.altKey && e.key.length === 1) {
    return e.key === ' ' ? { type: 'key', key: 'space' } : { type: 'text', text: e.key };
  }
  const base = KEY_NAMES[e.key] ?? (e.key.length === 1 ? e.key.toLowerCase() : null);
  if (!base) return null;
  const name = e.ctrlKey ? `ctrl+${base}` : e.altKey ? `alt+${base}` : e.shiftKey && base === 'tab' ? 'shift+tab' : base;
  return SCREEN_KEYS.has(name) ? { type: 'key', key: name } : null;
}

/** Inputs wait this long so that typing goes in one request. */
export const INPUT_EVERY = 150;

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
  const queue = useRef<ScreenInput[]>([]);
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);

  const flush = useCallback(() => {
    timer.current = null;
    const events = queue.current.splice(0, 50);
    if (events.length === 0) return;
    // A refused batch is dropped: the state poll shows when the session has ended.
    void screenApi.input(id, events).catch(() => undefined).finally(() => {
      if (queue.current.length > 0 && !timer.current) timer.current = setTimeout(flush, INPUT_EVERY);
    });
  }, [id]);

  const send = useCallback((e: ScreenInput) => {
    const last = queue.current[queue.current.length - 1];
    if (e.type === 'text' && last?.type === 'text' && last.text.length + e.text.length <= 200) {
      last.text += e.text;
    } else {
      queue.current.push(e);
    }
    if (!timer.current) timer.current = setTimeout(flush, INPUT_EVERY);
  }, [flush]);

  useEffect(() => () => { if (timer.current) clearTimeout(timer.current); }, []);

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

  const controlling = session?.state === 'active' && session.control;
  function at(e: MouseEvent<HTMLElement> | WheelEvent<HTMLElement>) {
    const box = e.currentTarget.getBoundingClientRect();
    const share = (v: number, size: number) => (size > 0 ? Math.min(1, Math.max(0, v / size)) : 0);
    return { x: share(e.clientX - box.left, box.width), y: share(e.clientY - box.top, box.height) };
  }
  function onClick(e: MouseEvent<HTMLImageElement>) {
    e.currentTarget.focus();
    send({ type: 'click', ...at(e), button: 'left', count: 1 });
  }
  function onContextMenu(e: MouseEvent<HTMLImageElement>) {
    e.preventDefault();
    send({ type: 'click', ...at(e), button: 'right', count: 1 });
  }
  function onWheel(e: WheelEvent<HTMLImageElement>) {
    const steps = Math.max(1, Math.min(10, Math.round(Math.abs(e.deltaY) / 100)));
    if (e.deltaY !== 0) send({ type: 'scroll', ...at(e), dy: Math.sign(e.deltaY) * steps });
  }
  function onKeyDown(e: KeyboardEvent<HTMLImageElement>) {
    const input = keyInput(e);
    if (!input) return;
    e.preventDefault();
    send(input);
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
      {controlling && (
        <p className="text-muted-foreground mb-2 text-sm">
          {t('Click the picture to control the computer; while it has focus, your typing goes to the computer. The person at the computer can stop you at any time.')}
        </p>
      )}
      {session.state === 'active' && (picture
        ? controlling
          ? (
            <img src={picture} alt={t('Screen of {device}, under your control', { device: session.deviceName })}
              tabIndex={0} draggable={false} onClick={onClick} onContextMenu={onContextMenu} onWheel={onWheel}
              onKeyDown={onKeyDown} className="w-full cursor-crosshair rounded-lg border focus:outline-2 focus:outline-primary" />
          )
          : <img src={picture} alt={t('Screen of {device}', { device: session.deviceName })} className="w-full rounded-lg border" />
        : <p role="status">{t('Waiting for the first picture…')}</p>)}
    </section>
  );
}
