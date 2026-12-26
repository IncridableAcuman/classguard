import { useEffect, useId, useRef, type ReactNode } from 'react';
import { motion } from 'framer-motion';

/**
 * A modal dialog: focus moves into it, Escape closes it (unless busy), Tab stays inside, and focus returns to the
 * element that opened it.
 */
export function Dialog({
  title,
  children,
  onClose,
  busy = false,
  size = 'md',
}: {
  title: string;
  children: ReactNode;
  onClose: () => void;
  busy?: boolean;
  /** md for short forms, lg for dialogs with several sections or a table. */
  size?: 'md' | 'lg';
}) {
  const titleId = useId();
  const box = useRef<HTMLDivElement>(null);
  const busyRef = useRef(busy);
  busyRef.current = busy;
  const closeRef = useRef(onClose);
  closeRef.current = onClose;

  useEffect(() => {
    const opener = document.activeElement as HTMLElement | null;
    const first = box.current?.querySelector<HTMLElement>('[data-autofocus], input, textarea, select, button');
    first?.focus();
    return () => opener?.focus?.();
  }, []);

  function onKeyDown(event: React.KeyboardEvent) {
    if (event.key === 'Escape' && !busyRef.current) {
      event.stopPropagation();
      closeRef.current();
    }
    if (event.key === 'Tab' && box.current) {
      const items = Array.from(
        box.current.querySelectorAll<HTMLElement>('button, input, textarea, select, a[href]'),
      ).filter((el) => !el.hasAttribute('disabled'));
      if (items.length === 0) return;
      const first = items[0]!;
      const last = items[items.length - 1]!;
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    }
  }

  return (
    <motion.div
      className="fixed inset-0 z-50 grid place-items-center overflow-y-auto bg-black/45 p-4 backdrop-blur-[3px]"
      initial={{ opacity: 0 }}
      animate={{ opacity: 1 }}
      transition={{ duration: 0.15 }}
    >
      <motion.div
        className={`relative max-h-[90vh] w-full ${size === 'lg' ? 'max-w-3xl' : 'max-w-lg'} overflow-auto rounded-2xl border bg-card p-6 text-card-foreground shadow-2xl ring-1 ring-black/5`}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        ref={box}
        onKeyDown={onKeyDown}
        initial={{ opacity: 0, scale: 0.96, y: 10 }}
        animate={{ opacity: 1, scale: 1, y: 0 }}
        transition={{ type: 'spring', stiffness: 420, damping: 32 }}
      >
        <h2 id={titleId} className="mb-4 text-lg font-semibold tracking-tight">
          {title}
        </h2>
        <div className="text-sm leading-relaxed [&>p]:mb-3">{children}</div>
      </motion.div>
    </motion.div>
  );
}
