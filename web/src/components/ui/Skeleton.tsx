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
  return (
    <div role="status" className={className}>
      <span className="sr-only">{label}</span>
      <Skeleton className="h-6 w-40" />
      <Skeleton className="mt-3 h-4 w-64" />
    </div>
  );
}
