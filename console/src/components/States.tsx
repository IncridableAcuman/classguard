import type { ReactNode } from 'react';
import { CircleAlert, Inbox, LoaderCircle, RotateCw } from 'lucide-react';
import { Button } from './ui/button';
import { t } from '../i18n';

export function Loading({ label }: { label?: string }) {
  return (
    <div className="flex items-center justify-center gap-2 py-10 text-sm text-muted-foreground" role="status" aria-live="polite">
      <LoaderCircle className="size-4 animate-spin text-primary" aria-hidden="true" />
      <span>{label ?? t('Loading')}…</span>
    </div>
  );
}

export function ErrorState({
  title,
  message,
  onRetry,
  action,
  page = false,
}: {
  title?: string;
  /** A way out under the message, such as a link to another sign-in. */
  action?: ReactNode;
  /** The error stands for the whole page: its title is the page's h1 heading (map 20.15). */
  page?: boolean;
  message: string;
  onRetry?: () => void;
}) {
  return (
    <div className="flex flex-col items-center gap-2 rounded-xl border px-6 py-12 text-center text-sm [&_p]:m-0 [&_p]:max-w-xl [&_strong]:text-base [&_strong]:font-semibold border-destructive/30 bg-destructive/5" role="alert">
      <span className="mb-1 inline-grid size-11 place-items-center rounded-full bg-destructive/10 text-destructive ring-8 ring-destructive/5">
        <CircleAlert className="size-5" aria-hidden="true" />
      </span>
      {page ? (
        <h1 className="m-0 text-base font-semibold">{title ?? t('Could not load')}</h1>
      ) : (
        <strong>{title ?? t('Could not load')}</strong>
      )}
      <p className="text-muted-foreground">{message}</p>
      {action && <div className="mt-2">{action}</div>}
      {onRetry && (
        <Button variant="outline" className="mt-2" onClick={onRetry}>
          <RotateCw aria-hidden="true" />
          {t('Try again')}
        </Button>
      )}
    </div>
  );
}

export function EmptyState({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <div className="flex flex-col items-center gap-2 rounded-xl border px-6 py-12 text-center text-sm [&_p]:m-0 [&_p]:max-w-xl [&_strong]:text-base [&_strong]:font-semibold border-dashed bg-card/50">
      <span className="mb-1 inline-grid size-11 place-items-center rounded-full bg-muted text-muted-foreground ring-8 ring-muted/40">
        <Inbox className="size-5" aria-hidden="true" />
      </span>
      <strong>{title}</strong>
      {children && <div className="max-w-md text-muted-foreground">{children}</div>}
    </div>
  );
}
