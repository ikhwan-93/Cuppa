'use client';

import { AppLink as Link } from '@/components/ui/AppLink';
import { Icon } from '@/components/ui/Icon';
import { usePathname, useRouter, useSearchParams } from 'next/navigation';
import type { ReactNode } from 'react';

/**
 * The sample's two circular header actions. On the explorer they are the two
 * actions this app actually has: add a recipe and filter to favourites. Doc 03
 * keeps the explorer free of search in v1, so the reference's magnifier is not
 * reproduced here.
 */
export function ExploreActions(): ReactNode {
  const pathname = usePathname();
  const searchParams = useSearchParams();
  const router = useRouter();

  if (pathname !== '/') return null;

  const favoritesOnly = searchParams.get('favorites') === '1';

  const toggleFavorites = (): void => {
    const params = new URLSearchParams(searchParams.toString());
    if (favoritesOnly) params.delete('favorites');
    else params.set('favorites', '1');
    const query = params.toString();
    router.replace(query === '' ? pathname : `${pathname}?${query}`, { scroll: false });
  };

  return (
    <div className="flex items-center gap-2">
      <Link href="/my-recipes/new" className="icon-disc" aria-label="New recipe">
        <span className="icon-disc-face glass-pill">
          <Icon name="plus" />
        </span>
      </Link>
      <button
        type="button"
        className="icon-disc"
        aria-label="Favorites only"
        aria-pressed={favoritesOnly}
        onClick={toggleFavorites}
      >
        <span className="icon-disc-face glass-pill" data-pressed={favoritesOnly ? 'true' : 'false'}>
          <Icon name="heart" filled={favoritesOnly} />
        </span>
      </button>
    </div>
  );
}
