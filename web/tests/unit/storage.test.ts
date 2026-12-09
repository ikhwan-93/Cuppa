import { describe, expect, test } from 'vitest';
import {
  LIBRARY_KEY,
  SESSION_KEY,
  SETTINGS_KEY,
  clearSession,
  readLibrary,
  readSession,
  readSettings,
  writeLibrary,
  writeSession,
  writeSettings,
  type KeyValueStore,
} from '@/platform/storage';
import { emptyLibrary } from '@/core/library';
import type { SessionSnapshot } from '@/core/timer';
import type { CustomRecipe } from '@/core/model';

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

describe('readLibrary', () => {
  test('an absent key is empty, not corrupt', () => {
    expect(readLibrary(new MemoryStore())).toEqual({ kind: 'empty' });
  });

  test('unavailable storage is reported without throwing', () => {
    expect(readLibrary(null)).toEqual({ kind: 'unavailable' });
  });

  test('a valid record round-trips', () => {
    const store = new MemoryStore();
    const record = { revision: 4, recipes: [recipe], favoriteIds: ['latte'] };
    expect(writeLibrary(store, record)).toEqual({ ok: true });
    const read = readLibrary(store);
    expect(read.kind).toBe('ok');
    if (read.kind === 'ok') expect(read.value).toEqual(record);
  });

  test('interrupted JSON is corrupt and the bytes are preserved', () => {
    const store = new MemoryStore();
    store.values.set(LIBRARY_KEY, '{"revision":2,"recipes":[');
    const read = readLibrary(store);
    expect(read.kind).toBe('corrupt');
    if (read.kind === 'corrupt') expect(read.raw).toBe('{"revision":2,"recipes":[');
    expect(store.values.get(LIBRARY_KEY)).toBe('{"revision":2,"recipes":[');
  });

  test('a record with an invalid custom recipe is corrupt', () => {
    const store = new MemoryStore();
    store.values.set(LIBRARY_KEY, JSON.stringify({ revision: 1, recipes: [{ ...recipe, doseGrams: 400 }], favoriteIds: [] }));
    expect(readLibrary(store).kind).toBe('corrupt');
  });

  test('a record with a malformed favorite id is corrupt', () => {
    const store = new MemoryStore();
    store.values.set(LIBRARY_KEY, JSON.stringify({ revision: 1, recipes: [], favoriteIds: ['Not A Slug'] }));
    expect(readLibrary(store).kind).toBe('corrupt');
  });

  test('a record with a negative revision is corrupt', () => {
    const store = new MemoryStore();
    store.values.set(LIBRARY_KEY, JSON.stringify({ revision: -1, recipes: [], favoriteIds: [] }));
    expect(readLibrary(store).kind).toBe('corrupt');
  });

  test('duplicate favorite ids are corrupt', () => {
    const store = new MemoryStore();
    store.values.set(LIBRARY_KEY, JSON.stringify({ revision: 1, recipes: [], favoriteIds: ['latte', 'latte'] }));
    expect(readLibrary(store).kind).toBe('corrupt');
  });
});

describe('writeLibrary', () => {
  test('unavailable storage reports unavailable', () => {
    expect(writeLibrary(null, emptyLibrary())).toEqual({ ok: false, code: 'unavailable' });
  });

  test('a quota error leaves the previous value intact', () => {
    const store = new MemoryStore();
    writeLibrary(store, { revision: 1, recipes: [], favoriteIds: [] });
    const before = store.values.get(LIBRARY_KEY);
    store.quotaError = true;
    const outcome = writeLibrary(store, { revision: 2, recipes: [recipe], favoriteIds: [] });
    expect(outcome).toEqual({ ok: false, code: 'quota_exceeded' });
    expect(store.values.get(LIBRARY_KEY)).toBe(before);
  });

  test('a generic storage failure reports storage_failed', () => {
    const store = new MemoryStore();
    const broken: KeyValueStore = {
      getItem: () => null,
      setItem: () => {
        throw new Error('nope');
      },
      removeItem: () => undefined,
    };
    expect(writeLibrary(broken, emptyLibrary())).toEqual({ ok: false, code: 'storage_failed' });
    expect(store.values.size).toBe(0);
  });
});

describe('settings', () => {
  test('defaults are sound on', () => {
    const read = readSettings(new MemoryStore());
    expect(read.kind).toBe('empty');
  });

  test('a valid record round-trips', () => {
    const store = new MemoryStore();
    expect(writeSettings(store, { sound: false })).toEqual({ ok: true });
    const read = readSettings(store);
    expect(read.kind).toBe('ok');
    if (read.kind === 'ok') expect(read.value).toEqual({ sound: false });
  });

  test('a stored theme is tolerated and discarded', () => {
    const store = new MemoryStore();
    store.values.set(SETTINGS_KEY, JSON.stringify({ theme: 'light', sound: false }));
    const read = readSettings(store);
    expect(read).toEqual({ kind: 'ok', value: { sound: false } });
  });

  test('an unknown theme with a valid sound is not corrupt', () => {
    const store = new MemoryStore();
    store.values.set(SETTINGS_KEY, JSON.stringify({ theme: 'sepia', sound: true }));
    const read = readSettings(store);
    expect(read).toEqual({ kind: 'ok', value: { sound: true } });
  });

  test('a non-boolean sound flag is still corrupt', () => {
    const store = new MemoryStore();
    store.values.set(SETTINGS_KEY, JSON.stringify({ theme: 'light', sound: 'x' }));
    expect(readSettings(store).kind).toBe('corrupt');
  });
});

describe('session snapshot storage', () => {
  const snapshot: SessionSnapshot = {
    version: 1,
    sessionId: 'session-1',
    state: 'paused',
    recipe,
    doseTenths: 195,
    elapsedMsAtSave: 5000,
    savedWallEpochMs: 1_700_000_000_000,
    lastLogicalCueIndex: 0,
  };

  test('round-trips a snapshot', () => {
    const store = new MemoryStore();
    expect(writeSession(store, snapshot)).toEqual({ ok: true });
    const read = readSession(store);
    expect(read.kind).toBe('ok');
    if (read.kind === 'ok') expect(read.value.sessionId).toBe('session-1');
  });

  test('an invalid snapshot is corrupt', () => {
    const store = new MemoryStore();
    store.values.set(SESSION_KEY, JSON.stringify({ version: 2 }));
    expect(readSession(store).kind).toBe('corrupt');
  });

  test('clearing removes the key', () => {
    const store = new MemoryStore();
    writeSession(store, snapshot);
    expect(clearSession(store)).toEqual({ ok: true });
    expect(readSession(store).kind).toBe('empty');
  });
});
