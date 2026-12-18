'use client';

import { AppLink as Link } from '@/components/ui/AppLink';
import { useRouter, useSearchParams } from 'next/navigation';
import { useState, type ReactNode } from 'react';
import { useHydrated, useLibrary } from '@/components/providers/AppProviders';
import { recipeHref } from '@/components/labels';
import { LoadingBlock } from '@/components/ui/Skeleton';
import { isCustomId } from '@/core/validate';
import { EditorForm } from './EditorForm';
import { UnsavedGuardDialog, useUnsavedGuard } from './useUnsavedGuard';

/** Full-page editor for an existing custom recipe. */
export function EditRecipeEditor(): ReactNode {
  const router = useRouter();
  const params = useSearchParams();
  const hydrated = useHydrated();
  const { library } = useLibrary();
  const [dirty, setDirty] = useState(false);
  const guard = useUnsavedGuard(dirty);

  const id = params.get('id');
  const recipe = hydrated && id !== null && isCustomId(id) ? library.recipes.find((entry) => entry.id === id) : undefined;

  if (!hydrated) return <LoadingBlock label="Loading your recipe" />;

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

  return (
    <div className="reading-column">
      <h1 className="type-recipe-title">Edit recipe</h1>
      <div className="mt-8">
        <EditorForm
          key={recipe.id}
          mode="edit"
          source={recipe}
          onDirtyChange={setDirty}
          onSaved={(saved) => router.push(recipeHref(saved.id))}
          onCancel={() => guard.request('/my-recipes')}
        />
      </div>
      <UnsavedGuardDialog guard={guard} />
    </div>
  );
}
