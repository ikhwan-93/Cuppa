import { fail, issue, ok, type Result } from '../errors';
import { MAX_CUSTOM_RECIPES, MAX_FAVORITE_IDS, type LibraryRecord } from '../library';
import type { ImportPreview } from '../backup';
import type { CustomRecipe } from '../model';

/** What one arrival merge did, counted for the summary the tests pin. */
export interface ArrivalSummary {
  recipesAdded: number;
  recipesChanged: number;
  favoritesAdded: number;
  deletionsHonoured: number;
}

/** The merged library, what arrived, and the ids the device now knows. */
export interface ArrivalMerge {
  preview: ImportPreview;
  summary: ArrivalSummary;
  syncedIds: string[];
}

/**
 * The spec's merge, applied silently on sign-in and on each pull. Mirrors the
 * Android `mergeForArrival` exactly:
 *
 * - Same id on both sides: the later `updatedAt` wins; an exact tie keeps the
 *   device copy so a pull never churns the revision.
 * - A record on only one side is added, never removed, on the first merge.
 * - Favorites are the union, limited to ids either side can resolve.
 * - An account-side deletion is honoured only for an id in `lastSyncedIds`:
 *   the device has seen that record on the account, so its absence there is a
 *   deletion. An unseen local record is kept, because the device cannot know a
 *   deletion was meant for it.
 *
 * The merged library keeps the device's revision, so the caller writes it
 * through the revision-checked store and a stale preview is refused.
 */
export function mergeForArrival(
  local: LibraryRecord,
  remote: LibraryRecord,
  lastSyncedIds: ReadonlySet<string>,
  curatedIds: readonly string[],
): Result<ArrivalMerge> {
  const added: CustomRecipe[] = [];
  const replaced: CustomRecipe[] = [];
  const kept: string[] = [];

  const mergedRecipes: CustomRecipe[] = [...local.recipes];
  const indexById = new Map(mergedRecipes.map((recipe, index) => [recipe.id, index]));

  for (const incoming of remote.recipes) {
    const localIndex = indexById.get(incoming.id);
    if (localIndex === undefined) {
      indexById.set(incoming.id, mergedRecipes.length);
      mergedRecipes.push(incoming);
      added.push(incoming);
      continue;
    }
    const mine = mergedRecipes[localIndex];
    if (mine === undefined) continue;
    if (incoming.updatedAt > mine.updatedAt) {
      mergedRecipes[localIndex] = incoming;
      replaced.push(incoming);
    } else {
      kept.push(incoming.id);
    }
  }

  // A record the device has seen on the account, now absent there, was
  // deleted on the account; remove it and its favourite with it.
  const remoteIds = new Set(remote.recipes.map((recipe) => recipe.id));
  const deletedIds = new Set(
    mergedRecipes.map((recipe) => recipe.id).filter((id) => lastSyncedIds.has(id) && !remoteIds.has(id)),
  );
  if (deletedIds.size > 0) {
    const keptRecipes = mergedRecipes.filter((recipe) => !deletedIds.has(recipe.id));
    mergedRecipes.length = 0;
    mergedRecipes.push(...keptRecipes);
  }

  const known = new Set<string>(curatedIds);
  for (const recipe of mergedRecipes) known.add(recipe.id);

  const mergedFavorites = local.favoriteIds.filter((id) => !deletedIds.has(id));
  const seenFavorites = new Set(mergedFavorites);
  const favoritesAdded: string[] = [];
  const favoritesSkipped: string[] = [];

  for (const id of remote.favoriteIds) {
    if (deletedIds.has(id)) continue;
    if (seenFavorites.has(id)) continue;
    if (known.has(id)) {
      seenFavorites.add(id);
      mergedFavorites.push(id);
      favoritesAdded.push(id);
    } else {
      favoritesSkipped.push(id);
    }
  }

  if (mergedRecipes.length > MAX_CUSTOM_RECIPES) {
    return fail([issue('/recipes', 'limit_exceeded')]);
  }
  if (mergedFavorites.length > MAX_FAVORITE_IDS) {
    return fail([issue('/favoriteIds', 'limit_exceeded')]);
  }

  return ok({
    preview: {
      added,
      replaced,
      kept,
      favoritesAdded,
      favoritesSkipped,
      merged: {
        revision: local.revision,
        recipes: mergedRecipes,
        favoriteIds: mergedFavorites,
      },
    },
    summary: {
      recipesAdded: added.length,
      recipesChanged: replaced.length,
      favoritesAdded: favoritesAdded.length,
      deletionsHonoured: deletedIds.size,
    },
    syncedIds: mergedRecipes.map((recipe) => recipe.id),
  });
}
