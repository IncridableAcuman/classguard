import type { LabelHTMLAttributes } from 'react';
import { cn } from '../../lib/utils';

/** A label around its field: the first child is the visible label text, then the input, then any help. */
export function Field({ className, ...props }: LabelHTMLAttributes<HTMLLabelElement>) {
  return (
    <label
      className={cn('mb-4 flex flex-col gap-1.5 [&>span:first-child]:text-sm [&>span:first-child]:font-medium', className)}
      {...props}
    />
  );
}
