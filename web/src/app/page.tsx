import { Suspense, type ReactNode } from 'react';
import { Explorer } from '@/components/explorer/Explorer';
import { Skeleton } from '@/components/ui/Skeleton';
import { curatedRecipes } from '@/core/catalog';

/** Reserved-size skeleton for the static shell before the island hydrates. */
function ExplorerFallback(): ReactNode {
  return (
    <div role="status">
      <span className="sr-only">Loading recipes</span>
      <Skeleton className="h-10 w-40" />
      <Skeleton className="mt-8 h-64 w-full rounded-featured" />
      <Skeleton className="mt-8 h-12 w-full" />
      <div className="mt-10 grid gap-4 sm:grid-cols-2 lg:grid-cols-3 lg:gap-6">
        <Skeleton className="h-40 w-full" />
        <Skeleton className="h-40 w-full" />
        <Skeleton className="h-40 w-full" />
      </div>
    </div>
  );
}

export default function HomePage(): ReactNode {
  const curated = curatedRecipes();
  return (
    <Suspense fallback={<ExplorerFallback />}>
      <Explorer curated={curated} />
    </Suspense>
  );
}
