import { cn } from '../../lib/utils';

/** Initials of a name in a round tile; no pictures are loaded (the content policy allows only own files). */
export function Avatar({ name, className }: { name: string; className?: string }) {
  const initials =
    name
      .split(/\s+/)
      .filter(Boolean)
      .slice(0, 2)
      .map((part) => part[0]?.toUpperCase())
      .join('') || '?';
  return (
    <span
      aria-hidden="true"
      className={cn(
        'inline-grid size-9 shrink-0 place-items-center rounded-full bg-linear-to-br from-primary to-violet-500 text-xs font-semibold text-white ring-2 ring-background',
        className,
      )}
    >
      {initials}
    </span>
  );
}
