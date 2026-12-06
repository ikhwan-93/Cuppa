import { describe, expect, test } from 'vitest';
import { createLibraryStore, type LibraryStoreState } from '@/platform/library-store';
import { LIBRARY_KEY, type KeyValueStore } from '@/platform/storage';
import { prepareImport } from '@/core/backup';
import type { CustomRecipe } from '@/core/model';
import type { LockManagerLike } from '@/platform/locks';

class MemoryStore implements KeyValueStore {
  readonly values = new Map<string, string>();
  quotaError = false;

  getItem(key: string): string | null {
    return this.values.get(key) ?? null;
  }

  setItem(key: string, value: string): void {
    if (this.quotaError) {
      const error = new Error('quota');
      error.name = 'QuotaExceededError';
      throw error;
    }
    this.values.set(key, value);
  }

  removeItem(key: string): void {
    this.values.delete(key);
  }
}

class FakeLockManager implements LockManagerLike {
  readonly held = new Set<string>();

  async request(
    name: string,
    options: { ifAvailable?: boolean; mode?: 'exclusive' | 'shared' },
    callback: (lock: { name: string } | null) => Promise<void> | void,
  ): Promise<void> {
    if (this.held.has(name)) {
      if (options.ifAvailable === true) {
        await callback(null);
        return;
      }
      throw new Error('lock held');
    }
    this.held.add(name);
    try {
      await callback({ name });
    } finally {
      this.held.delete(name);
    }
  }
}

const recipe: CustomRecipe = {
  id: 'custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192',
  title: 'Bench test',
  summary: 'A short bench note.',
  category: 'espresso',
  temperature: 'hot',
  doseGrams: 18,
  method: { yieldGrams: 36, waterTempCelsius: 93, shotTargetSeconds: 28 },
  preparation: ['Prepare.'],
  assembly: ['Serve.'],
  createdAt: '2026-01-02T03:04:05.006Z',
  updatedAt: '2026-01-02T03:04:05.006Z',
};

const CURATED_IDS = ['latte', 'hoffmann-ultimate-v60'];

function makeStore(overrides: { store?: MemoryStore | null; locks?: FakeLockManager | null } = {}) {
  const memory: MemoryStore = overrides.store ?? new MemoryStore();
  const locks: FakeLockManager = overrides.locks ?? new FakeLockManager();
  const libraryStore = createLibraryStore({
    store: overrides.store === undefined ? memory : overrides.store,
    locks: overrides.locks === undefined ? locks : overrides.locks,
    curatedIds: CURATED_IDS,
    now: () => new Date('2026-02-02T02:02:02.002Z'),
  });
  return { memory, locks, libraryStore };
}

function stateOf(store: ReturnType<typeof makeStore>['libraryStore']): LibraryStoreState {
  return store.getState();
}

describe('library store reads', () => {
  test('starts empty and ready', () => {
    const { libraryStore } = makeStore();
    const state = stateOf(libraryStore);
    expect(state.status).toBe('ready');
    expect(state.library).toEqual({ revision: 0, recipes: [], favoriteIds: [] });
    expect(state.canWrite).toBe(true);
  });

  test('corrupt bytes surface a warning and block writes', () => {
    const memory = new MemoryStore();
    memory.values.set(LIBRARY_KEY, '{"revision":');
    const { libraryStore } = makeStore({ store: memory });
    const state = stateOf(libraryStore);
    expect(state.status).toBe('corrupt');
    expect(state.corruptRaw).toBe('{"revision":');
    expect(state.canWrite).toBe(false);
    expect(memory.values.get(LIBRARY_KEY)).toBe('{"revision":');
  });

  test('unavailable storage blocks writes but keeps browsing', () => {
    const { libraryStore } = makeStore({ store: null });
    const state = stateOf(libraryStore);
    expect(state.status).toBe('unavailable');
    expect(state.canWrite).toBe(false);
    expect(state.blockedReason).toBe('storage_unavailable');
  });

  test('missing Web Locks blocks persistent writes', () => {
    const { libraryStore } = makeStore({ locks: null });
    const state = stateOf(libraryStore);
    expect(state.status).toBe('ready');
    expect(state.canWrite).toBe(false);
    expect(state.blockedReason).toBe('locks_unsupported');
  });
});

describe('library store writes', () => {
  test('toggling a favorite persists and increments the revision once', async () => {
    const { libraryStore, memory } = makeStore();
    await libraryStore.toggleFavorite('latte');
    expect(stateOf(libraryStore).library.favoriteIds).toEqual(['latte']);
    expect(stateOf(libraryStore).library.revision).toBe(1);
    const raw = memory.values.get(LIBRARY_KEY);
    expect(raw).toBeDefined();
    expect(JSON.parse(raw ?? '{}').favoriteIds).toEqual(['latte']);
  });

  test('saving a custom recipe persists it', async () => {
    const { libraryStore } = makeStore();
    const result = await libraryStore.saveCustom(recipe, { baseUpdatedAt: null });
    expect(result.ok).toBe(true);
    expect(stateOf(libraryStore).library.recipes).toHaveLength(1);
  });

  test('an edit against a stale base updatedAt reports a conflict', async () => {
    const { libraryStore } = makeStore();
    await libraryStore.saveCustom(recipe, { baseUpdatedAt: null });

    const edited: CustomRecipe = { ...recipe, title: 'Edited', updatedAt: '2026-03-03T03:03:03.003Z' };
    const stale = await libraryStore.saveCustom(edited, { baseUpdatedAt: '2026-01-01T00:00:00.000Z' });
    expect(stale.ok).toBe(false);
    if (!stale.ok) expect(stale.reason).toBe('conflict');
    expect(stateOf(libraryStore).library.recipes[0]?.title).toBe('Bench test');
  });

  test('an edit of a deleted record reports a conflict', async () => {
    const { libraryStore } = makeStore();
    const result = await libraryStore.saveCustom(recipe, { baseUpdatedAt: recipe.updatedAt });
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.reason).toBe('conflict');
  });

  test('deleting removes the recipe and its favorite atomically', async () => {
    const { libraryStore } = makeStore();
    await libraryStore.saveCustom(recipe, { baseUpdatedAt: null });
    await libraryStore.toggleFavorite(recipe.id);
    await libraryStore.deleteCustom(recipe.id);
    const state = stateOf(libraryStore);
    expect(state.library.recipes).toEqual([]);
    expect(state.library.favoriteIds).toEqual([]);
  });

  test('a quota error leaves the previous value and state intact', async () => {
    const { libraryStore, memory } = makeStore();
    await libraryStore.toggleFavorite('latte');
    memory.quotaError = true;
    const result = await libraryStore.toggleFavorite('hoffmann-ultimate-v60');
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.reason).toBe('quota_exceeded');
    expect(stateOf(libraryStore).library.favoriteIds).toEqual(['latte']);
  });

  test('writes are refused when storage is unavailable', async () => {
    const { libraryStore } = makeStore({ store: null });
    const result = await libraryStore.toggleFavorite('latte');
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.reason).toBe('unavailable');
  });

  test('writes are refused when Web Locks are unsupported', async () => {
    const { libraryStore } = makeStore({ locks: null });
    const result = await libraryStore.toggleFavorite('latte');
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.reason).toBe('locks_unsupported');
  });
});

describe('library store import', () => {
  test('commits a preview inside the write lock', async () => {
    const { libraryStore } = makeStore();
    const incoming = {
      format: 'cuppa-backup' as const,
      schemaVersion: 1 as const,
      exportedAt: '2026-03-04T05:06:07.008Z',
      recipes: [recipe],
      favoriteIds: ['latte'],
    };
    const preview = prepareImport(stateOf(libraryStore).library, incoming, CURATED_IDS);
    expect(preview.ok).toBe(true);
    if (!preview.ok) return;

    const result = await libraryStore.commitImport(preview.value, stateOf(libraryStore).library.revision);
    expect(result.ok).toBe(true);
    const state = stateOf(libraryStore);
    expect(state.library.recipes).toHaveLength(1);
    expect(state.library.favoriteIds).toEqual(['latte']);
    expect(state.library.revision).toBe(1);
  });

  test('a stale preview revision is rejected and nothing is written', async () => {
    const { libraryStore } = makeStore();
    const incoming = {
      format: 'cuppa-backup' as const,
      schemaVersion: 1 as const,
      exportedAt: '2026-03-04T05:06:07.008Z',
      recipes: [recipe],
      favoriteIds: [],
    };
    const preview = prepareImport(stateOf(libraryStore).library, incoming, CURATED_IDS);
    expect(preview.ok).toBe(true);
    if (!preview.ok) return;

    await libraryStore.toggleFavorite('latte');
    const result = await libraryStore.commitImport(preview.value, 0);
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.reason).toBe('conflict');
    expect(stateOf(libraryStore).library.recipes).toEqual([]);
  });
});

describe('library store recovery', () => {
  test('resetting local data clears the corrupt value', async () => {
    const memory = new MemoryStore();
    memory.values.set(LIBRARY_KEY, 'not json');
    const { libraryStore } = makeStore({ store: memory });
    expect(stateOf(libraryStore).status).toBe('corrupt');

    const result = await libraryStore.resetLocalData();
    expect(result.ok).toBe(true);
    expect(stateOf(libraryStore).status).toBe('ready');
    expect(memory.values.get(LIBRARY_KEY)).toBeUndefined();
  });

  test('an external storage event refreshes the state', async () => {
    const { libraryStore, memory } = makeStore();
    memory.values.set(
      LIBRARY_KEY,
      JSON.stringify({ revision: 7, recipes: [], favoriteIds: ['latte'] }),
    );
    libraryStore.refresh();
    expect(stateOf(libraryStore).library.revision).toBe(7);
    expect(stateOf(libraryStore).library.favoriteIds).toEqual(['latte']);
  });

  test('subscribers are notified on change', async () => {
    const { libraryStore } = makeStore();
    let calls = 0;
    const unsubscribe = libraryStore.subscribe(() => {
      calls += 1;
    });
    await libraryStore.toggleFavorite('latte');
    expect(calls).toBeGreaterThan(0);
    unsubscribe();
  });
});
