'use client';

import { useCallback, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import { useHydrated, useLibrary } from '@/components/providers/AppProviders';
import { isModifiedClick } from '@/components/library/clicks';
import { RecipeCard } from '@/components/explorer/RecipeCard';
import { StorageNotice } from '@/components/shell/StorageNotice';
import { ButtonLink } from '@/components/ui/Button';
import { LoadingBlock } from '@/components/ui/Skeleton';
import type { EditorMode } from '@/components/editor/EditorForm';
import { sortLibrary } from '@/core/library';
import type { AnyRecipe, CustomRecipe } from '@/core/model';
import { CustomActions } from './CustomActions';
import { RecipeEditorDialog } from './RecipeEditorDialog';

interface EditorState {
  mode: EditorMode;
  source?: AnyRecipe;
}

export function headingIdFor(id: string): string {
  return `recipe-heading-${id}`;
}

/**
 * Custom recipe list. Add and Edit are real links to full pages; an unmodified
 * in-app click opens the modal editor instead.
 */
export function MyRecipes(): ReactNode {
  const hydrated = useHydrated();
  const { library } = useLibrary();
  const [editor, setEditor] = useState<EditorState | null>(null);
  const [focusId, setFocusId] = useState<string | null>(null);
  const focusedId = useRef<string | null>(null);

  const recipes = useMemo(
    () => (hydrated ? sortLibrary([], library.recipes) : []),
    [hydrated, library.recipes],
  );

  const closeEditor = useCallback((): void => setEditor(null), []);

  const onSaved = useCallback((recipe: CustomRecipe): void => {
    setEditor(null);
    setFocusId(recipe.id);
  }, []);

  // Focus the saved card once it exists. A single animation frame is not
  // enough: the store publish can commit after the next frame, and focusing a
  // missing element silently does nothing (Firefox loses this race, Chromium
  // wins it). The effect re-runs until the heading is there, then stops.
  useEffect(() => {
    if (focusId === null) {
      focusedId.current = null;
      return;
    }
    if (focusedId.current === focusId) return;
    const target = document.getElementById(headingIdFor(focusId));
    if (target === null) return;
    focusedId.current = focusId;
    target.focus();
  }, [focusId, recipes]);

  return (
    <>
      <StorageNotice />
      <div className="flex flex-wrap items-end justify-between gap-4">
        <h1 className="type-display">My recipes</h1>
        {/* One primary action per screen: the empty state carries its own
            Add recipe, so the header action appears only once there is a list. */}
        {!hydrated || recipes.length > 0 ? (
          <ButtonLink
            href="/my-recipes/new"
            variant="primary"
            icon="plus"
            onClick={(event) => {
              if (isModifiedClick(event)) return;
              event.preventDefault();
              setEditor({ mode: 'add' });
            }}
          >
            Add recipe
          </ButtonLink>
        ) : null}
      </div>

      {!hydrated ? (
        <LoadingBlock className="mt-8" label="Loading your recipes" />
      ) : recipes.length === 0 ? (
        <div className="glass-card mt-8 p-4 sm:p-5 lg:p-6">
          <p className="text-secondaryInk">No custom recipes yet</p>
          <p className="type-meta mt-2 text-mutedInk">
            Recipes you add or duplicate are stored in this browser.
          </p>
          <div className="mt-4">
            <ButtonLink
              href="/my-recipes/new"
              variant="primary"
              icon="plus"
              onClick={(event) => {
                if (isModifiedClick(event)) return;
                event.preventDefault();
                setEditor({ mode: 'add' });
              }}
            >
              Add recipe
            </ButtonLink>
          </div>
        </div>
      ) : (
        <ul className="mt-8 grid gap-4 sm:grid-cols-2 lg:grid-cols-3 lg:gap-6">
          {recipes.map((recipe) => {
            const custom = recipe as CustomRecipe;
            return (
              <li key={custom.id}>
                <RecipeCard
                  recipe={custom}
                  headingId={headingIdFor(custom.id)}
                  actions={
                    <CustomActions
                      recipe={custom}
                      onEdit={(target) => setEditor({ mode: 'edit', source: target })}
                      onDeleted={() => setFocusId(null)}
                    />
                  }
                />
              </li>
            );
          })}
        </ul>
      )}

      {focusId !== null ? <span className="sr-only">Saved.</span> : null}

      <RecipeEditorDialog
        open={editor !== null}
        mode={editor?.mode ?? 'add'}
        source={editor?.source}
        onClose={closeEditor}
        onSaved={onSaved}
      />
    </>
  );
}
