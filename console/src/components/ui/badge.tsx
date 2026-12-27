import type { HTMLAttributes } from 'react';
import { cva, type VariantProps } from 'class-variance-authority';
import { cn } from '../../lib/utils';

// Light theme: the coloured text is darkened so it keeps 4.5:1 on its tinted background (WCAG 1.4.3, map 20.15).
export const badgeVariants = cva(
  'inline-flex items-center gap-1.5 whitespace-nowrap rounded-full px-2.5 py-0.5 text-xs font-medium ring-1 ring-inset transition-colors [&_svg]:size-3',
  {
    variants: {
      variant: {
        neutral: 'bg-muted text-muted-foreground ring-border',
        info: 'bg-info/10 text-[color-mix(in_oklch,var(--info),black_30%)] dark:text-info ring-info/20',
        success: 'bg-success/10 text-[color-mix(in_oklch,var(--success),black_30%)] dark:text-success ring-success/20',
        warning: 'bg-warning/10 text-[color-mix(in_oklch,var(--warning),black_30%)] dark:text-warning ring-warning/25',
        danger: 'bg-destructive/10 text-[color-mix(in_oklch,var(--destructive),black_30%)] dark:text-destructive ring-destructive/20',
        outline: 'bg-transparent text-muted-foreground ring-border',
      },
    },
    defaultVariants: { variant: 'neutral' },
  },
);

export interface BadgeProps extends HTMLAttributes<HTMLSpanElement>, VariantProps<typeof badgeVariants> {}

export function Badge({ className, variant, ...props }: BadgeProps) {
  return <span className={cn(badgeVariants({ variant }), className)} {...props} />;
}
