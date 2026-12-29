import { ShieldCheck } from 'lucide-react';
import { cn } from '../lib/utils';
import { t } from '../i18n';

export function Logo({ className, withName = true }: { className?: string; withName?: boolean }) {
  return (
    <span className={cn('flex items-center gap-2.5', className)}>
      <span
        aria-hidden="true"
        className="relative inline-grid size-9 place-items-center rounded-xl bg-linear-to-br from-primary via-indigo-500 to-violet-500 text-white shadow-lg shadow-primary/30 ring-1 ring-white/20"
      >
        <ShieldCheck className="size-5" strokeWidth={2.2} />
      </span>
      {withName && (
        <span className="flex flex-col leading-none">
          <span className="text-[0.95rem] font-semibold tracking-tight text-foreground">Guardix</span>
          <span className="mt-1 text-[0.68rem] font-medium uppercase tracking-[0.14em] text-muted-foreground">{t('Device management')}</span>
        </span>
      )}
    </span>
  );
}
