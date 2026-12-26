import { ChevronLeft, ChevronRight } from 'lucide-react';
import { Button } from './ui/button';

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
    <nav className="mt-4 flex items-center justify-end gap-3 text-sm" aria-label="Pages">
      <Button variant="outline" size="sm" onClick={onPrevious} disabled={!hasPrevious || disabled}>
        <ChevronLeft aria-hidden="true" />
        Previous
      </Button>
      <span className="rounded-md bg-muted px-2.5 py-1 text-xs font-medium text-muted-foreground tabular-nums">
        Page {page}
      </span>
      <Button variant="outline" size="sm" onClick={onNext} disabled={!hasNext || disabled}>
        Next
        <ChevronRight aria-hidden="true" />
      </Button>
    </nav>
  );
}

export interface CursorStack {
  cursors: (string | undefined)[];
}
