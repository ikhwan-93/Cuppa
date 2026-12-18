'use client';

import { useRouter, useSearchParams } from 'next/navigation';
import { useState, type ReactNode } from 'react';
import { recipeHref } from '@/components/labels';
import type { CuratedRecipe } from '@/core/model';
import { EditorForm } from './EditorForm';
import { UnsavedGuardDialog, useUnsavedGuard } from './useUnsavedGuard';

export interface NewRecipeEditorProps {
  /** Passed from the server so the catalog never enters a client bundle. */
  curated: readonly CuratedRecipe[];
}

/** Full-page editor for a blank recipe or a duplicate of a curated slug. */
export function NewRecipeEditor({ curated }: NewRecipeEditorProps): ReactNode {
  const router = useRouter();
  const params = useSearchParams();
  const [dirty, setDirty] = useState(false);
  const guard = useUnsavedGuard(dirty);

  const from = params.get('from');
  const source = from === null ? undefined : curated.find((recipe) => recipe.id === from);
  const mode = source === undefined ? 'add' : 'duplicate';

  return (
    <div className="reading-column">
      <h1 className="type-recipe-title">{mode === 'duplicate' ? 'Duplicate recipe' : 'Add recipe'}</h1>
      {from !== null && source === undefined ? (
        <p role="status" className="mt-4 text-secondaryInk">
          That recipe could not be found, so a blank recipe was started.
        </p>
      ) : null}
      {mode === 'duplicate' ? (
        <p className="type-meta mt-2 text-mutedInk">
          Saving creates your own copy with a new ID. The original recipe is unchanged.
        </p>
      ) : null}

      <div className="mt-8">
        <EditorForm
          key={source?.id ?? 'blank'}
          mode={mode}
          source={source}
          onDirtyChange={setDirty}
          onSaved={(recipe) => router.push(recipeHref(recipe.id))}
          onCancel={() => guard.request('/my-recipes')}
        />
      </div>

      <UnsavedGuardDialog guard={guard} />
    </div>
  );
}
