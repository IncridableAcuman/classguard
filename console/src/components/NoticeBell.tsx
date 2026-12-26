import { useCallback, useEffect, useRef, useState } from 'react';
import { Bell } from 'lucide-react';
import { api } from '../api/endpoints';
import type { SecurityNotice } from '../api/types';
import { Button } from './ui/button';

const REFRESH_MS = 60_000;

/** A sentence for a notice (D-182). Values come from the server; nothing secret is ever in them. */
export function describeNotice(notice: SecurityNotice): string {
  const d = notice.details as Record<string, string | undefined>;
  switch (notice.kind) {
    case 'unusual_sign_in':
      return `Unusual sign-in${d.email ? ` of ${d.email}` : ''} from a new browser${d.browser ? ` (${d.browser})` : ''} and a new network (${d.network ?? 'unknown'}).`;
    case 'password_changed':
      return d.by === 'password_reset' ? 'Your password was reset with a reset link.' : 'Your password was changed.';
    case 'factor_reset':
      return `Your second factor was reset${d.by ? ` by ${d.by}` : ''}. You set up a new one at sign-in.`;
    case 'recovery_code_used':
      return `A recovery code was used to sign in. ${d.recovery_codes_left ?? 'Some'} codes are left.`;
    case 'sessions_ended':
      return `All your sessions were ended${d.by ? ` by ${d.by}` : ''}.`;
    case 'alert_escalated': {
      const count = Number(d.count ?? '1');
      const what = `${d.device ?? 'A computer'}: ${d.problem ?? 'an alert'}`;
      return count > 1
        ? `${count} alerts were not acknowledged for ${d.minutes ?? 'some'} minutes, for example ${what}.`
        : `An alert was not acknowledged for ${d.minutes ?? 'some'} minutes: ${what}.`;
    }
    default:
      return 'Notice.';
  }
}

/**
 * Notifications of the own account in the header (D-182, map 12.1): security notices and alert escalations (D-226): the unread count, the latest notices, and "mark all
 * read". If they cannot be loaded, the bell stays quiet; the audit records stay the record.
 */
export function NoticeBell() {
  const [items, setItems] = useState<SecurityNotice[]>([]);
  const [unread, setUnread] = useState(0);
  const [open, setOpen] = useState(false);
  const box = useRef<HTMLDivElement>(null);

  const load = useCallback(() => {
    api
      .ownNotices()
      .then((answer) => {
        setItems(answer.items);
        setUnread(answer.unread);
      })
      .catch(() => undefined);
  }, []);

  useEffect(() => {
    load();
    const timer = window.setInterval(load, REFRESH_MS);
    return () => window.clearInterval(timer);
  }, [load]);

  useEffect(() => {
    if (!open) return;
    function onDown(event: MouseEvent) {
      if (box.current && !box.current.contains(event.target as Node)) setOpen(false);
    }
    document.addEventListener('mousedown', onDown);
    return () => document.removeEventListener('mousedown', onDown);
  }, [open]);

  async function markAll() {
    try {
      await api.markNoticesRead();
      load();
    } catch {
      // Stays unread; the next refresh shows the true state.
    }
  }

  return (
    <div className="relative" ref={box} onKeyDown={(e) => e.key === 'Escape' && setOpen(false)}>
      <Button
        variant="ghost"
        size="icon"
        className="relative size-9"
        aria-label={unread > 0 ? `Notifications, ${unread} unread` : 'Notifications'}
        aria-expanded={open}
        onClick={() => setOpen((v) => !v)}
      >
        <Bell aria-hidden="true" />
        {unread > 0 && (
          <span className="absolute -top-0.5 -right-0.5 grid min-w-4 place-items-center rounded-full bg-destructive px-1 text-[10px] font-semibold text-white">
            {unread > 9 ? '9+' : unread}
          </span>
        )}
      </Button>
      {open && (
        <section
          className="absolute right-0 z-30 mt-2 w-80 rounded-xl border bg-card p-3 text-sm shadow-xl"
          aria-label="Notifications"
        >
          <div className="mb-2 flex items-center justify-between">
            <h2 className="text-sm font-semibold">Notifications</h2>
            {unread > 0 && (
              <Button size="sm" variant="ghost" onClick={markAll}>
                Mark all read
              </Button>
            )}
          </div>
          {items.length === 0 ? (
            <p className="text-muted-foreground">No notices.</p>
          ) : (
            <ul className="m-0 grid max-h-80 list-none gap-2 overflow-auto p-0">
              {items.map((n) => (
                <li key={n.id} className={`rounded-lg border p-2 ${n.readAt ? 'opacity-70' : 'bg-accent/40'}`}>
                  <p className="m-0">{describeNotice(n)}</p>
                  <time className="text-xs text-muted-foreground" dateTime={n.createdAt}>
                    {new Date(n.createdAt).toLocaleString()}
                  </time>
                </li>
              ))}
            </ul>
          )}
        </section>
      )}
    </div>
  );
}
