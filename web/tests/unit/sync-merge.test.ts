import { describe, expect, test } from 'vitest';
import { mergeForArrival } from '@/core/sync/merge';
import { emptyLibrary, type LibraryRecord } from '@/core/library';
import { MAX_CUSTOM_RECIPES, MAX_FAVORITE_IDS } from '@/core/library';
import type { CustomRecipe } from '@/core/model';

const BASE = '2026-01-02T03:04:05.006Z';

function recipe(id: string, updatedAt: string, title = id): CustomRecipe {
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
    createdAt: BASE,
    updatedAt,
  };
}

function library(recipes: CustomRecipe[], favoriteIds: string[] = []): LibraryRecord {
  return { revision: 3, recipes, favoriteIds };
}

const CURATED = ['latte'];

describe('mergeForArrival - recipes', () => {
  test('a record on only one side is added, never removed', () => {
    const merged = mergeForArrival(library([]), library([recipe('custom-a', BASE)]), new Set(), CURATED);
    expect(merged.ok).toBe(true);
    if (!merged.ok) return;
    expect(merged.value.preview.merged.recipes.map((r) => r.id)).toEqual(['custom-a']);
    expect(merged.value.summary.recipesAdded).toBe(1);
    expect(merged.value.summary.recipesChanged).toBe(0);
  });

  test('the later updatedAt wins and an exact tie keeps the device copy', () => {
    const mine = recipe('custom-a', '2026-01-01T00:00:00.000Z', 'Mine');
    const same = recipe('custom-a', '2026-01-01T00:00:00.000Z', 'Same');
    const newer = recipe('custom-a', '2026-01-03T00:00:00.000Z', 'Newer');

    const tie = mergeForArrival(library([mine]), library([same]), new Set(), CURATED);
    expect(tie.ok).toBe(true);
    if (!tie.ok) return;
    expect(tie.value.preview.merged.recipes[0]?.title).toBe('Mine');
    expect(tie.value.summary.recipesChanged).toBe(0);

    const later = mergeForArrival(library([mine]), library([newer]), new Set(), CURATED);
    expect(later.ok).toBe(true);
    if (!later.ok) return;
    expect(later.value.preview.merged.recipes[0]?.title).toBe('Newer');
    expect(later.value.summary.recipesChanged).toBe(1);
  });

  test('the device revision is kept so the caller writes through the revision guard', () => {
    const merged = mergeForArrival(library([recipe('custom-a', BASE)]), library([]), new Set(), CURATED);
    expect(merged.ok).toBe(true);
    if (!merged.ok) return;
    expect(merged.value.preview.merged.revision).toBe(3);
  });

  test('an account-side deletion is honoured only for an id the device has seen', () => {
    const seen = recipe('custom-seen', BASE);
    const unseen = recipe('custom-unseen', BASE);
    const merged = mergeForArrival(
      library([seen, unseen]),
      library([]),
      new Set(['custom-seen']),
      CURATED,
    );
    expect(merged.ok).toBe(true);
    if (!merged.ok) return;
    expect(merged.value.preview.merged.recipes.map((r) => r.id)).toEqual(['custom-unseen']);
    expect(merged.value.summary.deletionsHonoured).toBe(1);
  });

  test('the synced ids after a merge are exactly the records that remain', () => {
    const seen = recipe('custom-seen', BASE);
    const merged = mergeForArrival(library([seen]), library([]), new Set(['custom-seen']), CURATED);
    expect(merged.ok).toBe(true);
    if (!merged.ok) return;
    expect([...merged.value.syncedIds]).toEqual([]);
  });
});

describe('mergeForArrival - favorites', () => {
  test('favorites are the union, limited to ids either side can resolve', () => {
    const merged = mergeForArrival(
      library([], ['latte']),
      library([], ['latte', 'custom-known', 'custom-unknown']),
      new Set(),
      CURATED,
    );
    expect(merged.ok).toBe(true);
    if (!merged.ok) return;
    // 'latte' was already a favorite; 'custom-known' resolves only if a recipe
    // carries it, so with no recipes neither addition is possible.
    expect(merged.value.preview.merged.favoriteIds).toEqual(['latte']);
    expect(merged.value.summary.favoritesAdded).toBe(0);
    expect(merged.value.preview.favoritesSkipped).toEqual(['custom-known', 'custom-unknown']);
  });

  test('a favorite that resolves after the merge is added', () => {
    const merged = mergeForArrival(
      library([]),
      library([recipe('custom-a', BASE)], ['custom-a']),
      new Set(),
      CURATED,
    );
    expect(merged.ok).toBe(true);
    if (!merged.ok) return;
    expect(merged.value.preview.merged.favoriteIds).toEqual(['custom-a']);
    expect(merged.value.summary.favoritesAdded).toBe(1);
  });

  test('a deletion removes the local favorite of the deleted record', () => {
    const seen = recipe('custom-seen', BASE);
    const merged = mergeForArrival(
      library([seen], ['custom-seen']),
      library([], []),
      new Set(['custom-seen']),
      CURATED,
    );
    expect(merged.ok).toBe(true);
    if (!merged.ok) return;
    expect(merged.value.preview.merged.favoriteIds).toEqual([]);
  });

  test('a favorite on a deleted id is not reintroduced by the remote side', () => {
    const seen = recipe('custom-seen', BASE);
    const merged = mergeForArrival(
      library([seen], []),
      library([], ['custom-seen']),
      new Set(['custom-seen']),
      CURATED,
    );
    expect(merged.ok).toBe(true);
    if (!merged.ok) return;
    expect(merged.value.preview.merged.favoriteIds).toEqual([]);
  });
});

describe('mergeForArrival - limits', () => {
  test('more recipes than the limit is a refusal, not a partial merge', () => {
    const many = Array.from({ length: MAX_CUSTOM_RECIPES + 1 }, (_, i) =>
      recipe(`custom-${i}`, BASE),
    );
    const merged = mergeForArrival(library([]), library(many), new Set(), CURATED);
    expect(merged.ok).toBe(false);
  });

  test('more favorites than the limit is a refusal', () => {
    const ids = Array.from({ length: MAX_FAVORITE_IDS + 1 }, (_, i) => `custom-${i}`);
    const merged = mergeForArrival(
      library([], ids),
      emptyLibrary() as LibraryRecord,
      new Set(),
      CURATED,
    );
    expect(merged.ok).toBe(false);
  });
});
