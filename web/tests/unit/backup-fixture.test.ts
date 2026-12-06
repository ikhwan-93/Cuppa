import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { describe, expect, test } from 'vitest';
import { MAX_BACKUP_BYTES, exportBackup, prepareImport, type LibraryRecord } from '@/core/backup';
import type { IssueCode } from '@/core/errors';
import { MAX_CUSTOM_RECIPES, MAX_FAVORITE_IDS } from '@/core/library';
import type { Backup, CustomRecipe } from '@/core/model';
import { parseImportBytes, validateBackup, validateCustomRecipe } from '@/core/validate';

/**
 * Drives the shared vectors in `shared/fixtures/backup.json` so web, Android
 * and iOS are held to the same backup and merge contract. Cases that need
 * generated bulk data (byte ceiling, record ceilings) stay in `backup.test.ts`.
 */
interface SourceRef {
  revision: number;
  recipes: string[];
  favoriteIds: string[];
}

interface MergeCase {
  name: string;
  applyTwice?: boolean;
  current: SourceRef;
  incoming: { recipes: string[]; favoriteIds: string[] };
  expect: {
    added: string[];
    replaced: string[];
    kept: string[];
    favoritesAdded: string[];
    favoritesSkipped: string[];
    mergedRecipeNames: string[];
    mergedFavoriteIds: string[];
    mergedRevision: number;
  };
}

interface ExportCase {
  name: string;
  library: SourceRef;
  exportedAt: string;
  expect: { fileName: string; recipeIds: string[]; favoriteIds: string[] };
}

interface BackupFixture {
  curatedIds: string[];
  bounds: { maxCustomRecipes: number; maxFavoriteIds: number; maxBackupBytes: number };
  customRecipes: Record<string, CustomRecipe>;
  valid: { name: string; input: unknown }[];
  invalid: { name: string; input: unknown; code: IssueCode; path: string }[];
  merge: MergeCase[];
  export: ExportCase[];
}

const fixture = JSON.parse(
  readFileSync(fileURLToPath(new URL('../../../shared/fixtures/backup.json', import.meta.url)), 'utf8'),
) as unknown as BackupFixture;

const CURATED_IDS = fixture.curatedIds;

function named(name: string): CustomRecipe {
  const recipe = fixture.customRecipes[name];
  if (recipe === undefined) throw new Error(`unknown fixture recipe: ${name}`);
  return recipe;
}

function libraryOf(source: SourceRef): LibraryRecord {
  return {
    revision: source.revision,
    recipes: source.recipes.map(named),
    favoriteIds: [...source.favoriteIds],
  };
}

function backupOf(source: { recipes: string[]; favoriteIds: string[] }): Backup {
  return {
    format: 'cuppa-backup',
    schemaVersion: 1,
    exportedAt: '2026-03-04T05:06:07.008Z',
    recipes: source.recipes.map(named),
    favoriteIds: [...source.favoriteIds],
  };
}

describe('shared backup fixture', () => {
  test('declares the bounds the core enforces', () => {
    expect(fixture.bounds.maxCustomRecipes).toBe(MAX_CUSTOM_RECIPES);
    expect(fixture.bounds.maxFavoriteIds).toBe(MAX_FAVORITE_IDS);
    expect(fixture.bounds.maxBackupBytes).toBe(MAX_BACKUP_BYTES);
  });

  test('every named custom recipe validates', () => {
    for (const [name, recipe] of Object.entries(fixture.customRecipes)) {
      expect(validateCustomRecipe(recipe).ok, `${name} must validate`).toBe(true);
    }
  });
});

describe('shared backup validation vectors', () => {
  for (const vector of fixture.valid) {
    test(`accepts ${vector.name}`, () => {
      expect(validateBackup(vector.input).ok).toBe(true);
      // The same document must survive the framing reader an import goes through.
      const bytes = new TextEncoder().encode(JSON.stringify(vector.input));
      expect(parseImportBytes(bytes).ok).toBe(true);
    });
  }

  for (const vector of fixture.invalid) {
    test(`refuses ${vector.name}`, () => {
      const result = validateBackup(vector.input);
      expect(result.ok).toBe(false);
      if (result.ok) return;
      expect(result.issues).toContainEqual({ path: vector.path, code: vector.code });
    });
  }
});

describe('shared backup merge vectors', () => {
  for (const mergeCase of fixture.merge) {
    test(mergeCase.name, () => {
      const incoming = backupOf(mergeCase.incoming);
      const first = prepareImport(libraryOf(mergeCase.current), incoming, CURATED_IDS);
      expect(first.ok).toBe(true);
      if (!first.ok) return;

      const preview =
        mergeCase.applyTwice === true ? prepareImport(first.value.merged, incoming, CURATED_IDS) : first;
      expect(preview.ok).toBe(true);
      if (!preview.ok) return;

      expect(preview.value.added.map((recipe) => recipe.id)).toEqual(mergeCase.expect.added);
      expect(preview.value.replaced.map((recipe) => recipe.id)).toEqual(mergeCase.expect.replaced);
      expect(preview.value.kept).toEqual(mergeCase.expect.kept);
      expect(preview.value.favoritesAdded).toEqual(mergeCase.expect.favoritesAdded);
      expect(preview.value.favoritesSkipped).toEqual(mergeCase.expect.favoritesSkipped);
      expect(preview.value.merged.recipes).toEqual(mergeCase.expect.mergedRecipeNames.map(named));
      expect(preview.value.merged.favoriteIds).toEqual(mergeCase.expect.mergedFavoriteIds);
      expect(preview.value.merged.revision).toBe(mergeCase.expect.mergedRevision);

      if (mergeCase.applyTwice === true) {
        expect(preview.value.merged.recipes).toEqual(first.value.merged.recipes);
        expect(preview.value.merged.favoriteIds).toEqual(first.value.merged.favoriteIds);
      }
    });
  }
});

describe('shared backup export vectors', () => {
  for (const exportCase of fixture.export) {
    test(exportCase.name, () => {
      const result = exportBackup(libraryOf(exportCase.library), CURATED_IDS, exportCase.exportedAt);
      expect(result.ok).toBe(true);
      if (!result.ok) return;

      expect(result.value.fileName).toBe(exportCase.expect.fileName);
      const parsed = JSON.parse(result.value.json) as Backup;
      expect(parsed.recipes.map((recipe) => recipe.id)).toEqual(exportCase.expect.recipeIds);
      expect(parsed.favoriteIds).toEqual(exportCase.expect.favoriteIds);
      expect(parsed).not.toHaveProperty('revision');
      // Anything this app exports must be importable by the same app.
      expect(validateBackup(parsed).ok).toBe(true);
    });
  }
});
