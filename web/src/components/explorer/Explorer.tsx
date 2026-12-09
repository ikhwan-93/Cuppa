'use client';

import { usePathname, useRouter, useSearchParams } from 'next/navigation';
import { useState, type ReactNode } from 'react';
import { useHydrated, useLibrary } from '@/components/providers/AppProviders';
import { StorageNotice } from '@/components/shell/StorageNotice';
import { Button } from '@/components/ui/Button';
import { sortLibrary } from '@/core/library';
import type { CuratedRecipe } from '@/core/model';
import { ExplorerFilters, type CategoryFilter, type TemperatureFilter } from './ExplorerFilters';
import { FeaturedSpread } from './FeaturedSpread';
import { RecipeGrid } from './RecipeGrid';
import { ResultCount } from './ResultCount';

const FEATURED_ID = 'hoffmann-ultimate-v60';

function parseCategory(value: string | null): CategoryFilter {
  return value === 'espresso' || value === 'pour-over' ? value : 'all';
}

function parseTemperature(value: string | null): TemperatureFilter {
  return value === 'hot' || value === 'iced' ? value : 'all';
}

export function Explorer({ curated }: { curated: readonly CuratedRecipe[] }): ReactNode {
  const router = useRouter();
  const pathname = usePathname();
  const searchParams = useSearchParams();
  const hydrated = useHydrated();
  const { library } = useLibrary();

  const urlCategory = parseCategory(searchParams.get('category'));
  const urlTemperature = parseTemperature(searchParams.get('temp'));
  const urlFavorites = searchParams.get('favorites') === '1';

  // The URL drives the state on load, deep links and Back/Forward. A local copy
  // applies a choice immediately, so a controlled radio is never reset to its
  // previous value while the navigation is in flight.
  const [filters, setFilters] = useState({
    category: urlCategory,
    temperature: urlTemperature,
    favoritesOnly: urlFavorites,
  });
  const [synced, setSynced] = useState(filters);

  if (synced.category !== urlCategory || synced.temperature !== urlTemperature || synced.favoritesOnly !== urlFavorites) {
    const next = { category: urlCategory, temperature: urlTemperature, favoritesOnly: urlFavorites };
    setSynced(next);
    setFilters(next);
  }

  const { category, temperature, favoritesOnly } = filters;

  const apply = (next: typeof filters): void => {
    // `synced` keeps tracking the URL, so this optimistic value is replaced
    // only when the navigation lands or the history changes.
    setFilters(next);
    const params = new URLSearchParams(searchParams.toString());
    if (next.category === 'all') params.delete('category');
    else params.set('category', next.category);
    if (next.temperature === 'all') params.delete('temp');
    else params.set('temp', next.temperature);
    if (next.favoritesOnly) params.set('favorites', '1');
    else params.delete('favorites');
    const query = params.toString();
    router.replace(query === '' ? pathname : `${pathname}?${query}`, { scroll: false });
  };

  const custom = hydrated ? library.recipes : [];
  const favorites = hydrated ? library.favoriteIds : [];
  const merged = sortLibrary(curated, custom);

  const filtered = merged.filter(
    (recipe) =>
      (category === 'all' || recipe.category === category) &&
      (temperature === 'all' || recipe.temperature === temperature) &&
      (!favoritesOnly || favorites.includes(recipe.id)),
  );

  const unfiltered = category === 'all' && temperature === 'all' && !favoritesOnly;
  const featured = unfiltered ? curated.find((recipe) => recipe.id === FEATURED_ID) : undefined;

  const clearAll = (): void => apply({ category: 'all', temperature: 'all', favoritesOnly: false });

  return (
    <>
      <StorageNotice />
      <h1 className="type-display">Explore</h1>
      {featured !== undefined ? <FeaturedSpread recipe={featured} /> : null}

      <ExplorerFilters
        category={category}
        temperature={temperature}
        favoritesOnly={favoritesOnly}
        onCategory={(value) => apply({ ...filters, category: value })}
        onTemperature={(value) => apply({ ...filters, temperature: value })}
        onFavorites={(value) => apply({ ...filters, favoritesOnly: value })}
        onClear={clearAll}
      />

      <section aria-labelledby="results-heading" className="mt-10">
        <div className="mb-4 flex flex-wrap items-baseline justify-between gap-4">
          <h2 id="results-heading" className="type-section">
            Recipes
          </h2>
          <ResultCount count={filtered.length} />
        </div>

        {filtered.length > 0 ? (
          <RecipeGrid recipes={filtered} />
        ) : favoritesOnly && favorites.length === 0 ? (
          <div className="glass-card p-4 sm:p-5 lg:p-6">
            <p className="text-secondaryInk">No favorites yet.</p>
            <div className="mt-4">
              <Button variant="neutral" onClick={() => apply({ ...filters, favoritesOnly: false })}>
                Show all recipes
              </Button>
            </div>
          </div>
        ) : (
          <div className="glass-card p-4 sm:p-5 lg:p-6">
            <p className="text-secondaryInk">No recipes match these filters.</p>
            <div className="mt-4">
              <Button variant="neutral" onClick={clearAll}>
                Reset filters
              </Button>
            </div>
          </div>
        )}
      </section>
    </>
  );
}
