import { fail, issue, ok, type Result } from './errors';
import type { AnyRecipe, CuratedRecipe, CustomRecipe } from './model';

export interface LibraryRecord {
  revision: number;
  recipes: CustomRecipe[];
  favoriteIds: string[];
}

export const MAX_CUSTOM_RECIPES = 500;
export const MAX_FAVORITE_IDS = 1500;

export function emptyLibrary(): LibraryRecord {
  return { revision: 0, recipes: [], favoriteIds: [] };
}

/** Curated order first, then custom recipes by `updatedAt` descending, ties by id. */
export function sortLibrary(
  curated: readonly CuratedRecipe[],
  custom: readonly CustomRecipe[],
): AnyRecipe[] {
  const sortedCustom = [...custom].sort((a, b) => {
    if (a.updatedAt !== b.updatedAt) return a.updatedAt < b.updatedAt ? 1 : -1;
    return a.id < b.id ? -1 : a.id > b.id ? 1 : 0;
  });
  return [...curated, ...sortedCustom];
}

export function toggleFavorite(library: LibraryRecord, id: string): LibraryRecord {
  const exists = library.favoriteIds.includes(id);
  return {
    ...library,
    favoriteIds: exists
      ? library.favoriteIds.filter((favorite) => favorite !== id)
      : [...library.favoriteIds, id],
  };
}

/** Commits a prepared record and increments the revision exactly once. */
export function mergeLibrary(
  current: LibraryRecord,
  next: Pick<LibraryRecord, 'recipes' | 'favoriteIds'>,
): LibraryRecord {
  return {
    revision: current.revision + 1,
    recipes: next.recipes,
    favoriteIds: next.favoriteIds,
  };
}

export function upsertCustom(library: LibraryRecord, recipe: CustomRecipe): LibraryRecord {
  const index = library.recipes.findIndex((existing) => existing.id === recipe.id);
  const recipes =
    index >= 0
      ? library.recipes.map((existing, i) => (i === index ? recipe : existing))
      : [...library.recipes, recipe];
  return { ...library, recipes };
}

/** Removes a custom recipe and its favorite entry atomically. */
export function deleteCustom(library: LibraryRecord, id: string): LibraryRecord {
  return {
    ...library,
    recipes: library.recipes.filter((recipe) => recipe.id !== id),
    favoriteIds: library.favoriteIds.filter((favorite) => favorite !== id),
  };
}

export function findCustom(library: LibraryRecord, id: string): CustomRecipe | undefined {
  return library.recipes.find((recipe) => recipe.id === id);
}

export function newCustomId(): string {
  return `custom-${crypto.randomUUID()}`;
}

export function canonicalTimestamp(date: Date): string {
  return date.toISOString();
}

function bumpTimestamp(timestamp: string): string | null {
  const parsed = Date.parse(timestamp);
  if (Number.isNaN(parsed)) return null;
  const next = new Date(parsed + 1).toISOString();
  // Years beyond 9999 use an expanded ISO form; reject that overflow.
  if (!/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{3}Z$/.test(next)) return null;
  return next;
}

/** Edit sets `updatedAt = max(now, previous.updatedAt + 1 ms)`. */
export function nextUpdatedAt(previous: CustomRecipe | null, nowIso: string): Result<string> {
  if (previous === null) return ok(nowIso);
  const bumped = bumpTimestamp(previous.updatedAt);
  if (bumped === null) return fail([issue('/updatedAt', 'out_of_range')]);
  return ok(nowIso >= bumped ? nowIso : bumped);
}
