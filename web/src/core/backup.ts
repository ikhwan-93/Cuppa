import { fail, issue, ok, type Result } from './errors';
import {
  MAX_CUSTOM_RECIPES,
  MAX_FAVORITE_IDS,
  type LibraryRecord,
} from './library';
import type { Backup, CustomRecipe } from './model';

export type { LibraryRecord } from './library';

export const MAX_BACKUP_BYTES = 2 * 1024 * 1024;

export interface ImportPreview {
  added: CustomRecipe[];
  replaced: CustomRecipe[];
  /** Local ids kept because the incoming record was older or the same. */
  kept: string[];
  favoritesAdded: string[];
  /** Syntactically valid ids that do not resolve after the merge. */
  favoritesSkipped: string[];
  merged: LibraryRecord;
}

function compareIds(a: string, b: string): number {
  return a < b ? -1 : a > b ? 1 : 0;
}

/**
 * Full merge preview. Nothing is written until the user confirms; committing
 * the returned `merged` record is a single storage update.
 */
export function prepareImport(
  current: LibraryRecord,
  incoming: Backup,
  curatedIds: readonly string[],
): Result<ImportPreview> {
  const added: CustomRecipe[] = [];
  const replaced: CustomRecipe[] = [];
  const kept: string[] = [];

  const mergedRecipes: CustomRecipe[] = [...current.recipes];
  const indexById = new Map(mergedRecipes.map((recipe, index) => [recipe.id, index]));

  for (const incomingRecipe of incoming.recipes) {
    const localIndex = indexById.get(incomingRecipe.id);
    if (localIndex === undefined) {
      indexById.set(incomingRecipe.id, mergedRecipes.length);
      mergedRecipes.push(incomingRecipe);
      added.push(incomingRecipe);
      continue;
    }
    const local = mergedRecipes[localIndex];
    if (local === undefined) continue;
    if (incomingRecipe.updatedAt > local.updatedAt) {
      mergedRecipes[localIndex] = incomingRecipe;
      replaced.push(incomingRecipe);
    } else {
      kept.push(incomingRecipe.id);
    }
  }

  const known = new Set<string>([...curatedIds, ...mergedRecipes.map((recipe) => recipe.id)]);
  const mergedFavorites = [...current.favoriteIds];
  const existingFavorites = new Set(mergedFavorites);
  const favoritesAdded: string[] = [];
  const favoritesSkipped: string[] = [];

  for (const id of incoming.favoriteIds) {
    if (existingFavorites.has(id)) continue;
    if (known.has(id)) {
      existingFavorites.add(id);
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
    added,
    replaced,
    kept,
    favoritesAdded,
    favoritesSkipped,
    merged: {
      revision: current.revision,
      recipes: mergedRecipes,
      favoriteIds: mergedFavorites,
    },
  });
}

export interface ExportResult {
  json: string;
  fileName: string;
  byteLength: number;
}

/**
 * Exports only committed valid custom recipes and favorites that still
 * resolve. Timestamps and text are already canonical on committed records.
 */
export function exportBackup(
  library: LibraryRecord,
  curatedIds: readonly string[],
  exportedAt: string,
): Result<ExportResult> {
  const known = new Set<string>([...curatedIds, ...library.recipes.map((recipe) => recipe.id)]);
  const recipes = [...library.recipes].sort((a, b) => compareIds(a.id, b.id));
  const favoriteIds = [...new Set(library.favoriteIds.filter((id) => known.has(id)))].sort(compareIds);

  const backup: Backup = {
    format: 'cuppa-backup',
    schemaVersion: 1,
    exportedAt,
    recipes,
    favoriteIds,
  };

  const json = `${JSON.stringify(backup, null, 2)}\n`;
  const byteLength = new TextEncoder().encode(json).byteLength;
  if (byteLength > MAX_BACKUP_BYTES) {
    return fail([issue('', 'limit_exceeded')]);
  }

  return ok({
    json,
    fileName: `cuppa-backup-${exportedAt.slice(0, 10)}.json`,
    byteLength,
  });
}
