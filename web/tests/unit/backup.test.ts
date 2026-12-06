import { describe, expect, test } from 'vitest';
import {
  exportBackup,
  prepareImport,
  type LibraryRecord,
} from '@/core/backup';
import {
  emptyLibrary,
  mergeLibrary,
  nextUpdatedAt,
  newCustomId,
  sortLibrary,
  toggleFavorite,
} from '@/core/library';
import type { Backup, CuratedRecipe, CustomRecipe } from '@/core/model';

const CURATED_IDS = ['hoffmann-ultimate-v60', 'latte'] as const;

function custom(id: string, updatedAt: string, title = 'Bench'): CustomRecipe {
  return {
    id,
    title,
    summary: 'A short bench note.',
    category: 'espresso',
    temperature: 'hot',
    doseGrams: 18,
    method: { yieldGrams: 36, waterTempCelsius: 93, shotTargetSeconds: 28 },
    preparation: ['Prepare.'],
    assembly: ['Serve.'],
    createdAt: '2026-01-01T00:00:00.000Z',
    updatedAt,
  };
}

const ID_A = 'custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192';
const ID_B = 'custom-6d2b1f77-8c4a-4b2e-9f3d-1a2b3c4d5e6f';

function backup(recipes: CustomRecipe[], favoriteIds: string[] = []): Backup {
  return {
    format: 'cuppa-backup',
    schemaVersion: 1,
    exportedAt: '2026-03-04T05:06:07.008Z',
    recipes,
    favoriteIds,
  };
}

describe('prepareImport', () => {
  test('adds missing custom ids', () => {
    const current: LibraryRecord = { revision: 3, recipes: [], favoriteIds: [] };
    const result = prepareImport(current, backup([custom(ID_A, '2026-02-01T00:00:00.000Z')]), CURATED_IDS);
    expect(result.ok).toBe(true);
    if (!result.ok) return;
    expect(result.value.added.map((r) => r.id)).toEqual([ID_A]);
    expect(result.value.replaced).toEqual([]);
    expect(result.value.kept).toEqual([]);
    expect(result.value.merged.recipes.map((r) => r.id)).toEqual([ID_A]);
    expect(result.value.merged.revision).toBe(3);
  });

  test('replaces only for a strictly newer updatedAt', () => {
    const current: LibraryRecord = {
      revision: 1,
      recipes: [custom(ID_A, '2026-02-01T00:00:00.000Z', 'Local')],
      favoriteIds: [],
    };
    const newer = prepareImport(current, backup([custom(ID_A, '2026-03-01T00:00:00.000Z', 'Remote')]), CURATED_IDS);
    expect(newer.ok).toBe(true);
    if (!newer.ok) return;
    expect(newer.value.replaced.map((r) => r.id)).toEqual([ID_A]);
    expect(newer.value.merged.recipes[0]?.title).toBe('Remote');

    const older = prepareImport(current, backup([custom(ID_A, '2026-01-01T00:00:00.000Z', 'Remote')]), CURATED_IDS);
    expect(older.ok).toBe(true);
    if (!older.ok) return;
    expect(older.value.replaced).toEqual([]);
    expect(older.value.kept).toEqual([ID_A]);
    expect(older.value.merged.recipes[0]?.title).toBe('Local');
  });

  test('keeps the local version when timestamps are equal', () => {
    const stamp = '2026-02-01T00:00:00.000Z';
    const current: LibraryRecord = { revision: 1, recipes: [custom(ID_A, stamp, 'Local')], favoriteIds: [] };
    const result = prepareImport(current, backup([custom(ID_A, stamp, 'Remote')]), CURATED_IDS);
    expect(result.ok).toBe(true);
    if (!result.ok) return;
    expect(result.value.kept).toEqual([ID_A]);
    expect(result.value.merged.recipes[0]?.title).toBe('Local');
  });

  test('unions favorites and counts unresolved ids after the merge', () => {
    const current: LibraryRecord = { revision: 1, recipes: [], favoriteIds: ['latte'] };
    const result = prepareImport(
      current,
      backup([custom(ID_A, '2026-02-01T00:00:00.000Z')], ['hoffmann-ultimate-v60', ID_A, 'unknown-slug']),
      CURATED_IDS,
    );
    expect(result.ok).toBe(true);
    if (!result.ok) return;
    expect(result.value.favoritesAdded.sort()).toEqual([ID_A, 'hoffmann-ultimate-v60'].sort());
    expect(result.value.favoritesSkipped).toEqual(['unknown-slug']);
    expect(result.value.merged.favoriteIds).toContain('latte');
    expect(result.value.merged.favoriteIds).not.toContain('unknown-slug');
  });

  test('a newer remote edit does not clear a favorite', () => {
    const current: LibraryRecord = {
      revision: 1,
      recipes: [custom(ID_A, '2026-02-01T00:00:00.000Z')],
      favoriteIds: [ID_A],
    };
    const result = prepareImport(current, backup([custom(ID_A, '2026-03-01T00:00:00.000Z')]), CURATED_IDS);
    expect(result.ok).toBe(true);
    if (!result.ok) return;
    expect(result.value.merged.favoriteIds).toEqual([ID_A]);
  });

  test('importing twice is idempotent', () => {
    const incoming = backup([custom(ID_A, '2026-02-01T00:00:00.000Z')], [ID_A]);
    const first = prepareImport(emptyLibrary(), incoming, CURATED_IDS);
    expect(first.ok).toBe(true);
    if (!first.ok) return;
    const second = prepareImport(first.value.merged, incoming, CURATED_IDS);
    expect(second.ok).toBe(true);
    if (!second.ok) return;
    expect(second.value.added).toEqual([]);
    expect(second.value.replaced).toEqual([]);
    expect(second.value.favoritesAdded).toEqual([]);
    expect(second.value.merged.recipes).toEqual(first.value.merged.recipes);
    expect(second.value.merged.favoriteIds).toEqual(first.value.merged.favoriteIds);
  });

  test('rejects a merge that exceeds the custom recipe bound', () => {
    const existing = Array.from({ length: 500 }, (_, i) =>
      custom(`custom-00000000-0000-4000-8000-${String(i).padStart(12, '0')}`, '2026-01-01T00:00:00.000Z'),
    );
    const current: LibraryRecord = { revision: 1, recipes: existing, favoriteIds: [] };
    const result = prepareImport(current, backup([custom(ID_A, '2026-02-01T00:00:00.000Z')]), CURATED_IDS);
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues[0]?.code).toBe('limit_exceeded');
  });

  test('rejects a merge that exceeds the favorite bound', () => {
    const ids = Array.from({ length: 1500 }, (_, i) => `fav-${i}`);
    const current: LibraryRecord = { revision: 1, recipes: [], favoriteIds: ids };
    const result = prepareImport(current, backup([], ['latte']), CURATED_IDS);
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues[0]?.code).toBe('limit_exceeded');
  });

  test('never rewrites ids or merges titles', () => {
    const current: LibraryRecord = { revision: 1, recipes: [custom(ID_A, '2026-02-01T00:00:00.000Z', 'Same title')], favoriteIds: [] };
    const result = prepareImport(current, backup([custom(ID_B, '2026-02-01T00:00:00.000Z', 'Same title')]), CURATED_IDS);
    expect(result.ok).toBe(true);
    if (!result.ok) return;
    expect(result.value.merged.recipes).toHaveLength(2);
  });
});

describe('exportBackup', () => {
  test('sorts recipes by id and favorites lexicographically', () => {
    const library: LibraryRecord = {
      revision: 9,
      recipes: [custom(ID_B, '2026-02-01T00:00:00.000Z'), custom(ID_A, '2026-02-01T00:00:00.000Z')],
      favoriteIds: ['latte', ID_A, 'hoffmann-ultimate-v60'],
    };
    const result = exportBackup(library, CURATED_IDS, '2026-03-04T05:06:07.008Z');
    expect(result.ok).toBe(true);
    if (!result.ok) return;
    expect(result.value.fileName).toBe('cuppa-backup-2026-03-04.json');
    const parsed = JSON.parse(result.value.json) as Backup;
    expect(parsed.format).toBe('cuppa-backup');
    expect(parsed.schemaVersion).toBe(1);
    expect(parsed.exportedAt).toBe('2026-03-04T05:06:07.008Z');
    expect(parsed.recipes.map((r) => r.id)).toEqual([ID_A, ID_B].sort());
    expect(parsed.favoriteIds).toEqual([...parsed.favoriteIds].sort());
    expect(parsed).not.toHaveProperty('revision');
  });

  test('drops favorites that no longer resolve', () => {
    const library: LibraryRecord = { revision: 1, recipes: [], favoriteIds: ['latte', 'gone-slug'] };
    const result = exportBackup(library, CURATED_IDS, '2026-03-04T05:06:07.008Z');
    expect(result.ok).toBe(true);
    if (!result.ok) return;
    const parsed = JSON.parse(result.value.json) as Backup;
    expect(parsed.favoriteIds).toEqual(['latte']);
  });

  test('exports an empty library', () => {
    const result = exportBackup(emptyLibrary(), CURATED_IDS, '2026-01-01T00:00:00.000Z');
    expect(result.ok).toBe(true);
    if (!result.ok) return;
    expect(result.value.fileName).toBe('cuppa-backup-2026-01-01.json');
  });

  test('fails explicitly when the encoding exceeds 2 MiB', () => {
    const recipes = Array.from({ length: 400 }, (_, i) => ({
      ...custom(`custom-00000000-0000-4000-8000-${String(i).padStart(12, '0')}`, '2026-01-01T00:00:00.000Z'),
      summary: 'x'.repeat(180),
      preparation: Array.from({ length: 12 }, () => 'y'.repeat(280)),
      assembly: Array.from({ length: 12 }, () => 'z'.repeat(280)),
    }));
    const library: LibraryRecord = { revision: 1, recipes, favoriteIds: [] };
    const result = exportBackup(library, CURATED_IDS, '2026-01-01T00:00:00.000Z');
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues[0]?.code).toBe('limit_exceeded');
  });
});

describe('library helpers', () => {
  const curated = [
    { id: 'latte', title: 'Latte' },
    { id: 'hoffmann-ultimate-v60', title: 'Hoffmann' },
  ] as unknown as CuratedRecipe[];

  test('sortLibrary keeps curated order then newest custom first, ties by id', () => {
    const customRecipes = [
      custom(ID_B, '2026-01-01T00:00:00.000Z'),
      custom(ID_A, '2026-03-01T00:00:00.000Z'),
      custom('custom-11111111-1111-4111-8111-111111111111', '2026-03-01T00:00:00.000Z'),
    ];
    const sorted = sortLibrary(curated, customRecipes);
    expect(sorted.map((r) => r.id)).toEqual([
      'latte',
      'hoffmann-ultimate-v60',
      'custom-11111111-1111-4111-8111-111111111111',
      ID_A,
      ID_B,
    ]);
  });

  test('toggleFavorite adds then removes', () => {
    const once = toggleFavorite(emptyLibrary(), 'latte');
    expect(once.favoriteIds).toEqual(['latte']);
    const twice = toggleFavorite(once, 'latte');
    expect(twice.favoriteIds).toEqual([]);
  });

  test('newCustomId uses the custom namespace and a v4 uuid', () => {
    const id = newCustomId();
    expect(id.startsWith('custom-')).toBe(true);
    expect(id).toMatch(
      /^custom-[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/,
    );
  });

  test('nextUpdatedAt never moves backwards', () => {
    const previous = custom(ID_A, '2026-05-05T05:05:05.005Z');
    const later = nextUpdatedAt(previous, '2026-01-01T00:00:00.000Z');
    expect(later.ok).toBe(true);
    if (later.ok) expect(later.value).toBe('2026-05-05T05:05:05.006Z');
  });

  test('nextUpdatedAt rejects an overflow', () => {
    const previous = custom(ID_A, '9999-12-31T23:59:59.999Z');
    const result = nextUpdatedAt(previous, '9999-12-31T23:59:59.999Z');
    expect(result.ok).toBe(false);
  });

  test('mergeLibrary applies an import preview atomically', () => {
    const current = emptyLibrary();
    const preview = prepareImport(current, backup([custom(ID_A, '2026-02-01T00:00:00.000Z')], [ID_A]), CURATED_IDS);
    expect(preview.ok).toBe(true);
    if (!preview.ok) return;
    const merged = mergeLibrary(current, preview.value.merged);
    expect(merged.revision).toBe(current.revision + 1);
    expect(merged.recipes).toEqual(preview.value.merged.recipes);
  });
});
