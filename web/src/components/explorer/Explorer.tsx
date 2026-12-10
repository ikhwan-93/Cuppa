'use client';

import { usePathname, useRouter, useSearchParams } from 'next/navigation';
import { useState, type ReactNode } from 'react';
import { useHydrated, useLibrary, useStores } from '@/components/providers/AppProviders';
import { StorageNotice } from '@/components/shell/StorageNotice';
import { Button } from '@/components/ui/Button';
import { recipeHref } from '@/components/labels';
import { sortLibrary } from '@/core/library';
import type { CuratedRecipe } from '@/core/model';
import { toTenths } from '@/core/tenths';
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
  const { brew } = useStores();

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

  /** The sample starts the featured recipe straight from its card. */
  const startFeatured = async (recipe: CuratedRecipe): Promise<void> => {
    const result = await brew.prepare(recipe, toTenths(recipe.doseGrams));
    // An active session still needs the recipe page's choice dialog, so a
    // non-ready answer falls through to the full detail screen.
    router.push(result.status === 'ready' ? '/brew' : recipeHref(recipe.id));
  };

  return (
    <>
      <StorageNotice />
      <h1 className="sr-only">Explore</h1>

      <ExplorerFilters
        category={category}
        temperature={temperature}
        favoritesOnly={favoritesOnly}
        onCategory={(value) => apply({ ...filters, category: value })}
        onTemperature={(value) => apply({ ...filters, temperature: value })}
        onClear={clearAll}
      />

      {featured === undefined ? null : (
        <div className="mt-3">
          <FeaturedSpread recipe={featured} onStart={() => void startFeatured(featured)} />
        </div>
      )}

      <section aria-labelledby="results-heading" className="mt-5">
        <h2 id="results-heading" className="sr-only">
          Recipes
        </h2>
        <div className="mb-2 flex justify-end">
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
