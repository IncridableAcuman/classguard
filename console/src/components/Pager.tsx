import { ChevronLeft, ChevronRight } from 'lucide-react';

/** Cursor paging: the server gives the next cursor; earlier pages are remembered in the browser. */
export function Pager({
  page,
  hasPrevious,
  hasNext,
  onPrevious,
  onNext,
  disabled,
}: {
  page: number;
  hasPrevious: boolean;
  hasNext: boolean;
  onPrevious: () => void;
  onNext: () => void;
  disabled?: boolean;
}) {
  return (
    <nav className="pager" aria-label="Pages">
      <button type="button" className="button button-small" onClick={onPrevious} disabled={!hasPrevious || disabled}>
        <ChevronLeft aria-hidden="true" />
        Previous
      </button>
      <span className="rounded-md bg-muted px-2.5 py-1 text-xs font-medium text-muted-foreground tabular-nums">
        Page {page}
      </span>
      <button type="button" className="button button-small" onClick={onNext} disabled={!hasNext || disabled}>
        Next
        <ChevronRight aria-hidden="true" />
      </button>
    </nav>
  );
}

export interface CursorStack {
  cursors: (string | undefined)[];
}
