import type { ReactNode } from 'react';

export interface SkeletonProps {
  className?: string;
}

/** Reserved-size placeholder; static, with no ambient animation. */
export function Skeleton({ className }: SkeletonProps): ReactNode {
  return (
    <span
      aria-hidden="true"
      className={['block rounded-control bg-recessed', className ?? ''].filter((v) => v !== '').join(' ')}
    />
  );
}

export interface LoadingBlockProps {
  label: string;
  className?: string;
}

/** Skeleton plus localized text, shown until hydration reports local content. */
export function LoadingBlock({ label, className }: LoadingBlockProps): ReactNode {
  // A loading state reads as ongoing, so the label always ends with an ellipsis.
  const text = label.endsWith('…') || label.endsWith('...') ? label : `${label}…`;
  // The live region carries the text only: putting the placeholder boxes inside
  // it would announce decorative blocks alongside the label.
  return (
    <div className={className}>
      <span role="status" className="sr-only">
        {text}
      </span>
      <Skeleton className="h-6 w-40" />
      <Skeleton className="mt-3 h-4 w-64" />
    </div>
  );
}
