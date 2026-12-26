import { forwardRef, type InputHTMLAttributes } from 'react';
import { cn } from '../../lib/utils';

/** The browser's own checkbox or radio in the theme's colour. */
export const Checkbox = forwardRef<HTMLInputElement, InputHTMLAttributes<HTMLInputElement>>(
  ({ className, type = 'checkbox', ...props }, ref) => (
    <input
      ref={ref}
      type={type}
      className={cn('size-4 shrink-0 cursor-pointer accent-primary disabled:cursor-not-allowed disabled:opacity-50', className)}
      {...props}
    />
  ),
);
Checkbox.displayName = 'Checkbox';
