import type { HTMLAttributes, FormHTMLAttributes } from 'react';
import { cn } from '../../lib/utils';

type CardProps =
  | ({ as?: 'div' | 'section' } & HTMLAttributes<HTMLElement>)
  | ({ as: 'form' } & FormHTMLAttributes<HTMLFormElement>);

/** A surface. The class `card` stays as a stable hook for tests and browser checks. */
export function Card({ as = 'div', className, ...props }: CardProps) {
  const Comp = as as 'div';
  return (
    <Comp
      className={cn('card rounded-xl border bg-card p-5 text-card-foreground shadow-sm', className)}
      {...(props as HTMLAttributes<HTMLDivElement>)}
    />
  );
}

/** Title row of a card: heading on the left, actions on the right. */
export function CardHeader({ className, ...props }: HTMLAttributes<HTMLDivElement>) {
  return <div className={cn('mb-4 flex flex-wrap items-center justify-between gap-3 [&_h2]:m-0', className)} {...props} />;
}

export function CardDescription({ className, ...props }: HTMLAttributes<HTMLParagraphElement>) {
  return <p className={cn('text-sm text-muted-foreground', className)} {...props} />;
}
