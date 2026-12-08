import { describe, expect, test } from 'vitest';
import { createLibraryStore } from '@/platform/library-store';
import type { KeyValueStore } from '@/platform/storage';
import type { LockManagerLike } from '@/platform/locks';

class MemoryStore implements KeyValueStore {
  readonly values = new Map<string, string>();
  getItem(key: string): string | null {
    return this.values.get(key) ?? null;
  }
  setItem(key: string, value: string): void {
    this.values.set(key, value);
  }
  removeItem(key: string): void {
    this.values.delete(key);
  }
}

const Locks: LockManagerLike = {
  async request(_name, _options, callback) {
    await callback({ name: 'library' });
  },
};

const RECIPE = {
  id: 'custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192',
  title: 'A recipe',
  summary: 'A short bench note.',
  category: 'espresso' as const,
  temperature: 'hot' as const,
  doseGrams: 18,
  method: { yieldGrams: 36, waterTempCelsius: 93, shotTargetSeconds: 28 },
  preparation: ['Prepare.'],
  assembly: ['Serve.'],
  createdAt: '2026-01-02T03:04:05.006Z',
  updatedAt: '2026-01-02T03:04:05.006Z',
};

describe('library store onLocalWrite', () => {
  test('a favorite change, a save and a delete each report once', async () => {
    const pushed: string[] = [];
    const library = createLibraryStore({
      store: new MemoryStore(),
      locks: Locks,
      curatedIds: ['latte'],
      onLocalWrite: () => {
        pushed.push('write');
      },
    });
    await library.toggleFavorite('latte');
    await library.saveCustom(RECIPE, { baseUpdatedAt: null });
    await library.deleteCustom(RECIPE.id);
    expect(pushed).toHaveLength(3);
  });

  test('a refused write reports nothing', async () => {
    const pushed: string[] = [];
    const library = createLibraryStore({
      store: null,
      locks: Locks,
      curatedIds: ['latte'],
      onLocalWrite: () => {
        pushed.push('write');
      },
    });
    const outcome = await library.toggleFavorite('latte');
    expect(outcome.ok).toBe(false);
    expect(pushed).toHaveLength(0);
  });

  test('an import is not a save, delete or favorite change', async () => {
    const pushed: string[] = [];
    const library = createLibraryStore({
      store: new MemoryStore(),
      locks: Locks,
      curatedIds: ['latte'],
      onLocalWrite: () => {
        pushed.push('write');
      },
    });
    await library.commitImport(
      { added: [], replaced: [], kept: [], favoritesAdded: [], favoritesSkipped: [], merged: { revision: 0, recipes: [], favoriteIds: [] } },
      0,
    );
    expect(pushed).toHaveLength(0);
  });
});
