import { createContext, useCallback, useContext, useMemo, useRef, useState, type ReactNode } from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import { CircleAlert, CircleCheck, Info, X } from 'lucide-react';
import { cn } from '../lib/utils';
import { t } from '../i18n';

type Kind = 'success' | 'error' | 'info';
interface Toast {
  id: number;
  kind: Kind;
  text: string;
}

const ToastContext = createContext<((kind: Kind, text: string) => void) | null>(null);

const ICON = { success: CircleCheck, error: CircleAlert, info: Info };
const TONE = {
  success: 'text-success',
  error: 'text-destructive',
  info: 'text-info',
};

export function ToastProvider({ children }: { children: ReactNode }) {
  const [toasts, setToasts] = useState<Toast[]>([]);
  const next = useRef(1);
  const dismiss = useCallback((id: number) => setToasts((all) => all.filter((item) => item.id !== id)), []);
  const show = useCallback(
    (kind: Kind, text: string) => {
      const id = next.current++;
      setToasts((all) => [...all.slice(-3), { id, kind, text }]);
      window.setTimeout(() => dismiss(id), kind === 'error' ? 10000 : 5000);
    },
    [dismiss],
  );
  const value = useMemo(() => show, [show]);
  return (
    <ToastContext.Provider value={value}>
      {children}
      <div
        className="pointer-events-none fixed right-4 bottom-4 z-[60] flex w-[min(420px,calc(100vw-2rem))] flex-col gap-2"
        aria-live="polite"
        role="region"
        aria-label={t('Notifications')}
      >
        <AnimatePresence initial={false}>
          {toasts.map((toast) => {
            const Icon = ICON[toast.kind];
            return (
              <motion.div
                key={toast.id}
                layout
                initial={{ opacity: 0, y: 16, scale: 0.96 }}
                animate={{ opacity: 1, y: 0, scale: 1 }}
                exit={{ opacity: 0, x: 40, transition: { duration: 0.15 } }}
                transition={{ type: 'spring', stiffness: 460, damping: 34 }}
                className={`toast toast-${toast.kind} pointer-events-auto flex items-start gap-3 rounded-xl border bg-popover p-3.5 pr-2.5 text-sm text-popover-foreground shadow-xl shadow-black/10`}
                role={toast.kind === 'error' ? 'alert' : 'status'}
              >
                <Icon className={cn('mt-px size-4.5 shrink-0', TONE[toast.kind])} aria-hidden="true" />
                <span className="flex-1 leading-snug">{toast.text}</span>
                <button
                  type="button"
                  className="cursor-pointer rounded-md border-0 bg-transparent p-0.5 text-muted-foreground transition-colors hover:text-foreground"
                  aria-label={t('Dismiss notification')}
                  onClick={() => dismiss(toast.id)}
                >
                  <X className="size-4" aria-hidden="true" />
                </button>
              </motion.div>
            );
          })}
        </AnimatePresence>
      </div>
    </ToastContext.Provider>
  );
}

export function useToast() {
  const show = useContext(ToastContext);
  if (!show) throw new Error('useToast outside ToastProvider');
  return show;
}
