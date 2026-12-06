import rawCatalog from '../../../shared/recipes.json';
import { validateCatalog } from './validate';
import type { CuratedRecipe, RecipeCatalog } from './model';

let cached: RecipeCatalog | null = null;

/**
 * Server-side catalog access. The canonical JSON is validated on first use so
 * an invalid seed fails the build instead of shipping invented data.
 */
export function loadCatalog(): RecipeCatalog {
  if (cached !== null) return cached;
  const result = validateCatalog(rawCatalog, { release: true });
  if (!result.ok) {
    const first = result.issues[0];
    throw new Error(
      `Recipe catalog unavailable: ${first ? `${first.code} at ${first.path || '/'}` : 'invalid catalog'}`,
    );
  }
  cached = result.value;
  return cached;
}

export function curatedRecipes(): CuratedRecipe[] {
  return loadCatalog().recipes;
}

export function findCurated(id: string): CuratedRecipe | undefined {
  return loadCatalog().recipes.find((recipe) => recipe.id === id);
}

export function curatedIds(): string[] {
  return loadCatalog().recipes.map((recipe) => recipe.id);
}
