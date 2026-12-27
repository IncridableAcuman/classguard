import { useCallback, useEffect, useRef, useState } from 'react';
import { Bell } from 'lucide-react';
import { api } from '../api/endpoints';
import type { SecurityNotice } from '../api/types';
import { Button } from './ui/button';
import { locale, t } from '../i18n';
import { dateTime } from '../format';

const REFRESH_MS = 60_000;

/** A sentence for a notice (D-182). Values come from the server; nothing secret is ever in them. */
export function describeNotice(notice: SecurityNotice): string {
  const d = notice.details as Record<string, string | undefined>;
  switch (notice.kind) {
    case 'unusual_sign_in':
    {
      const vars = { email: d.email ?? '', browser: d.browser ?? '', network: d.network ?? t('unknown') };
      if (d.email && d.browser) return t('Unusual sign-in of {email} from a new browser ({browser}) and a new network ({network}).', vars);
      if (d.email) return t('Unusual sign-in of {email} from a new browser and a new network ({network}).', vars);
      if (d.browser) return t('Unusual sign-in from a new browser ({browser}) and a new network ({network}).', vars);
      return t('Unusual sign-in from a new browser and a new network ({network}).', vars);
    }
    case 'password_changed':
      return d.by === 'password_reset' ? t('Your password was reset with a reset link.') : t('Your password was changed.');
    case 'factor_reset':
      return d.by
        ? t('Your second factor was reset by {by}. You set up a new one at sign-in.', { by: d.by })
        : t('Your second factor was reset. You set up a new one at sign-in.');
    case 'recovery_code_used':
      return d.recovery_codes_left !== undefined
        ? t('A recovery code was used to sign in. {count} codes are left.', { count: d.recovery_codes_left })
        : t('A recovery code was used to sign in. Some codes are left.');
    case 'sessions_ended':
      return d.by ? t('All your sessions were ended by {by}.', { by: d.by }) : t('All your sessions were ended.');
    case 'reset_waiting': {
      const vars = { by: d.by || t('An administrator'), email: d.email ?? '', time: d.effective_at ? dateTime(d.effective_at) : '' };
      return d.kind === 'factor'
        ? t('{by} reset the second factor of {email} soon after its password. It takes effect at {time} unless the user or an owner stops it.', vars)
        : t('{by} reset the password of {email} soon after its second factor. It takes effect at {time} unless the user or an owner stops it.', vars);
    }
    case 'reset_stopped':
      return t('{by} stopped the waiting reset of {email}.', { by: d.by || t('An administrator'), email: d.email ?? '' });
    case 'access_recovery_started':
      return t('The Platform Operator started an access recovery for the owner {email} (lost: {lost}). Reason: {reason}. Contact used: {contact}. It can be completed from {time}; any owner can stop it on the Organization page.', {
        email: d.email ?? '', lost: lostLabel(d.lost), reason: d.reason ?? '', contact: d.contact ?? '',
        time: d.earliest_completion ? dateTime(d.earliest_completion) : '',
      });
    case 'access_recovery_stopped':
      return t('{by} stopped the access recovery of {email}.', { by: d.by || t('An administrator'), email: d.email ?? '' });
    case 'access_recovery_completed':
      return t('The access recovery of {email} was completed (lost: {lost}).', { email: d.email ?? '', lost: lostLabel(d.lost) });
    case 'alert_escalated': {
      const count = Number(d.count ?? '1');
      const what = `${d.device ?? t('A computer')}: ${d.problem ?? t('an alert')}`;
      if (d.minutes === undefined) {
        return count > 1
          ? t('{count} alerts were not acknowledged for some minutes, for example {what}.', { count, what })
          : t('An alert was not acknowledged for some minutes: {what}.', { what });
      }
      return count > 1
        ? t('{count} alerts were not acknowledged for {minutes} minutes, for example {what}.', { count, minutes: d.minutes, what })
        : t('An alert was not acknowledged for {minutes} minutes: {what}.', { minutes: d.minutes, what });
    }
    default:
      return t('Notice.');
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
        aria-label={unread > 0 ? t('Notifications, {count} unread', { count: unread }) : t('Notifications')}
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
          aria-label={t('Notifications')}
        >
          <div className="mb-2 flex items-center justify-between">
            <h2 className="text-sm font-semibold">{t('Notifications')}</h2>
            {unread > 0 && (
              <Button size="sm" variant="ghost" onClick={markAll}>
                {t('Mark all read')}
              </Button>
            )}
          </div>
          {items.length === 0 ? (
            <p className="text-muted-foreground">{t('No notices.')}</p>
          ) : (
            <ul className="m-0 grid max-h-80 list-none gap-2 overflow-auto p-0">
              {items.map((n) => (
                <li key={n.id} className={`rounded-lg border p-2 ${n.readAt ? 'opacity-70' : 'bg-accent/40'}`}>
                  <p className="m-0">{describeNotice(n)}</p>
                  <time className="text-xs text-muted-foreground" dateTime={n.createdAt}>
                    {new Date(n.createdAt).toLocaleString(locale())}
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

function lostLabel(value: string | undefined): string {
  return value === 'factor' ? t('second factor') : value === 'both' ? t('password and second factor') : t('password');
}
