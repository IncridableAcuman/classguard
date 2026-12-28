import { motion, useReducedMotion } from 'framer-motion';
import { ShieldCheck } from 'lucide-react';

/**
 * A full-screen wait with the ClassGuard shield: signing in, signing out and loading the session. The shield
 * breathes inside a turning guard ring and two pulses; reduced motion keeps the shield still.
 */
export function GuardLoader({ label }: { label: string }) {
  const still = useReducedMotion();
  return (
    <motion.div
      className="fixed inset-0 z-[100] grid place-items-center bg-background/85 backdrop-blur-md"
      role="status"
      aria-live="polite"
      initial={{ opacity: 0 }}
      animate={{ opacity: 1 }}
      transition={{ duration: 0.2 }}
    >
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 bg-[radial-gradient(40%_40%_at_50%_45%,oklch(0.55_0.22_264/0.18),transparent)]"
      />
      <div className="relative flex flex-col items-center">
        <div aria-hidden="true" className="relative grid size-32 place-items-center">
          {!still && [0, 0.9].map((delay) => (
            <motion.span
              key={delay}
              className="absolute inset-4 rounded-full border-2 border-primary/40"
              initial={{ scale: 0.7, opacity: 0.8 }}
              animate={{ scale: 1.5, opacity: 0 }}
              transition={{ duration: 1.8, delay, repeat: Infinity, ease: 'easeOut' }}
            />
          ))}
          <motion.span
            className="absolute inset-0 rounded-full bg-[conic-gradient(from_0deg,transparent_0deg,var(--color-primary)_90deg,oklch(0.6_0.2_300)_160deg,transparent_200deg)] [mask:radial-gradient(farthest-side,transparent_calc(100%-3px),black_calc(100%-3px))]"
            animate={still ? undefined : { rotate: 360 }}
            transition={{ duration: 1.4, repeat: Infinity, ease: 'linear' }}
          />
          <motion.span
            className="relative inline-grid size-18 place-items-center rounded-2xl bg-linear-to-br from-primary via-indigo-500 to-violet-500 text-white shadow-xl shadow-primary/40 ring-1 ring-white/25"
            animate={still ? undefined : { scale: [1, 1.07, 1] }}
            transition={{ duration: 1.6, repeat: Infinity, ease: 'easeInOut' }}
          >
            <ShieldCheck className="size-9" strokeWidth={2.1} />
          </motion.span>
        </div>
        <span className="mt-6 text-lg font-semibold tracking-tight text-foreground">ClassGuard</span>
        <span className="mt-1 flex items-center gap-1 text-sm text-muted-foreground">
          {label}
          {!still && (
            <span aria-hidden="true" className="inline-flex gap-0.5">
              {[0, 0.2, 0.4].map((delay) => (
                <motion.span
                  key={delay}
                  className="size-1 rounded-full bg-primary"
                  animate={{ opacity: [0.2, 1, 0.2] }}
                  transition={{ duration: 1.2, delay, repeat: Infinity }}
                />
              ))}
            </span>
          )}
        </span>
        <span aria-hidden="true" className="mt-5 block h-1 w-40 overflow-hidden rounded-full bg-muted">
          <motion.span
            className="block h-full w-1/3 rounded-full bg-linear-to-r from-primary to-violet-500"
            animate={still ? undefined : { x: ['-100%', '300%'] }}
            transition={{ duration: 1.3, repeat: Infinity, ease: 'easeInOut' }}
          />
        </span>
      </div>
    </motion.div>
  );
}
