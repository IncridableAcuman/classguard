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
      <button type="button" className="button" onClick={onPrevious} disabled={!hasPrevious || disabled}>
        Previous
      </button>
      <span className="muted">Page {page}</span>
      <button type="button" className="button" onClick={onNext} disabled={!hasNext || disabled}>
        Next
      </button>
    </nav>
  );
}

export interface CursorStack {
  cursors: (string | undefined)[];
}
