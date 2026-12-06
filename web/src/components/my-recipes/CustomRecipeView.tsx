'use client';

import { AppLink as Link } from '@/components/ui/AppLink';
import { useSearchParams } from 'next/navigation';
import type { ReactNode } from 'react';
import { useHydrated, useLibrary } from '@/components/providers/AppProviders';
import { RecipeDetail } from '@/components/recipe/RecipeDetail';
import { LoadingBlock } from '@/components/ui/Skeleton';
import { isCustomId } from '@/core/validate';

/** Custom recipe detail. A malformed or missing ID stays in the shell. */
export function CustomRecipeView(): ReactNode {
  const params = useSearchParams();
  const hydrated = useHydrated();
  const { library } = useLibrary();
  const id = params.get('id');

  if (!hydrated) return <LoadingBlock label="Loading your recipe" />;

  const recipe = id !== null && isCustomId(id) ? library.recipes.find((entry) => entry.id === id) : undefined;

  if (recipe === undefined) {
    return (
      <div className="reading-column">
        <h1 className="type-recipe-title">Recipe not found</h1>
        <p className="mt-4 text-secondaryInk">
          This recipe is not in this browser. It may have been deleted, or the link may be incomplete.
        </p>
        <p className="mt-6">
          <Link href="/my-recipes" className="btn btn-primary">
            Back to My recipes
          </Link>
        </p>
      </div>
    );
  }

  return <RecipeDetail key={recipe.id} recipe={recipe} allowDuplicate={false} />;
}
