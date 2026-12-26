import type { HTMLAttributes, ReactNode } from 'react';
import { cn } from '../../lib/utils';

/** Title block of a page: heading and description on the left, actions on the right. */
export function PageHeader({ className, ...props }: HTMLAttributes<HTMLDivElement>) {
  return (
    <div
      className={cn('mb-6 flex flex-col items-start justify-between gap-4 sm:flex-row [&_h1+p]:mt-1 [&_h1+p]:max-w-2xl [&_h1+p]:text-sm', className)}
      {...props}
    />
  );
}

export function PageActions({ className, ...props }: HTMLAttributes<HTMLDivElement>) {
  return <div className={cn('flex flex-wrap items-center gap-2', className)} {...props} />;
}

export function Breadcrumb({ className, children, ...props }: HTMLAttributes<HTMLParagraphElement> & { children: ReactNode }) {
  return (
    <p
      className={cn(
        'mb-3 flex flex-wrap items-center gap-1 text-sm text-muted-foreground [&_a]:font-medium [&_a]:text-muted-foreground [&_a:hover]:text-foreground [&_a:hover]:no-underline',
        className,
      )}
      {...props}
    >
      {children}
    </p>
  );
}
