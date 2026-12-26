import type { HTMLAttributes, ReactNode } from 'react';
import { cva, type VariantProps } from 'class-variance-authority';
import { CircleAlert, Info, TriangleAlert } from 'lucide-react';
import { cn } from '../../lib/utils';

const alertVariants = cva('my-3 flex gap-3 rounded-lg border px-4 py-3 text-sm [&>svg]:mt-0.5 [&>svg]:size-4 [&>svg]:shrink-0', {
  variants: {
    variant: {
      info: 'border-info/20 bg-info/5 text-foreground [&>svg]:text-info',
      warning: 'border-warning/30 bg-warning/10 text-foreground [&>svg]:text-warning',
      destructive: 'border-destructive/20 bg-destructive/5 text-destructive',
    },
  },
  defaultVariants: { variant: 'info' },
});

const ICONS = { info: Info, warning: TriangleAlert, destructive: CircleAlert };

/** A message in the page. `as="p"` keeps it a paragraph where the text is one sentence. */
export function Alert({
  as = 'div',
  variant = 'info',
  className,
  children,
  icon = true,
  ...props
}: HTMLAttributes<HTMLElement> & VariantProps<typeof alertVariants> & { as?: 'div' | 'p'; icon?: boolean; children?: ReactNode }) {
  const Icon = ICONS[variant ?? 'info'];
  const Comp = as as 'div';
  return (
    <Comp className={cn(alertVariants({ variant }), className)} {...props}>
      {icon && <Icon aria-hidden="true" />}
      <span className="min-w-0 flex-1">{children}</span>
    </Comp>
  );
}

/** The answer to a form: what went wrong, said once, with role="alert" by default. */
export function FormError({ className, ...props }: HTMLAttributes<HTMLParagraphElement>) {
  return (
    <p
      role="alert"
      className={cn('my-2 rounded-lg border border-destructive/20 bg-destructive/5 px-3 py-2 text-sm text-destructive', className)}
      {...props}
    />
  );
}
