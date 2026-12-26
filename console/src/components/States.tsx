import type { ReactNode } from 'react';
import { CircleAlert, Inbox, LoaderCircle, RotateCw } from 'lucide-react';

export function Loading({ label = 'Loading' }: { label?: string }) {
  return (
    <div className="state" role="status" aria-live="polite">
      <LoaderCircle className="size-4 animate-spin text-primary" aria-hidden="true" />
      <span>{label}…</span>
    </div>
  );
}

export function ErrorState({
  title = 'Could not load',
  message,
  onRetry,
}: {
  title?: string;
  message: string;
  onRetry?: () => void;
}) {
  return (
    <div className="state state-error" role="alert">
      <span className="mb-1 inline-grid size-11 place-items-center rounded-full bg-destructive/10 text-destructive ring-8 ring-destructive/5">
        <CircleAlert className="size-5" aria-hidden="true" />
      </span>
      <strong>{title}</strong>
      <p className="muted">{message}</p>
      {onRetry && (
        <button type="button" className="button mt-2" onClick={onRetry}>
          <RotateCw aria-hidden="true" />
          Try again
        </button>
      )}
    </div>
  );
}

export function EmptyState({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <div className="state state-empty">
      <span className="mb-1 inline-grid size-11 place-items-center rounded-full bg-muted text-muted-foreground ring-8 ring-muted/40">
        <Inbox className="size-5" aria-hidden="true" />
      </span>
      <strong>{title}</strong>
      {children && <div className="muted max-w-md">{children}</div>}
    </div>
  );
}
