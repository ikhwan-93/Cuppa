import type { ReactNode } from 'react';

export function ResultCount({ count }: { count: number }): ReactNode {
  return (
    <p className="type-meta text-mutedInk">
      {count} {count === 1 ? 'recipe' : 'recipes'}
    </p>
  );
}
