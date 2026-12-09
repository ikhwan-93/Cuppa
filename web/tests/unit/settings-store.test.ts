import { describe, expect, test, vi } from 'vitest';
import { createSettingsStore } from '@/platform/settings-store';
import { SETTINGS_KEY, type KeyValueStore } from '@/platform/storage';

class MemoryStore implements KeyValueStore {
  readonly values = new Map<string, string>();
  failWrites = false;

  getItem(key: string): string | null {
    return this.values.get(key) ?? null;
  }

  setItem(key: string, value: string): void {
    if (this.failWrites) throw new Error('nope');
    this.values.set(key, value);
  }

  removeItem(key: string): void {
    this.values.delete(key);
  }
}

interface Harness {
  store: MemoryStore;
  settings: ReturnType<typeof createSettingsStore>;
}

function makeSettings(overrides: { store?: KeyValueStore | null } = {}): Harness {
  const store = overrides.store === undefined ? new MemoryStore() : (overrides.store as MemoryStore);

  const settings = createSettingsStore({ store });

  return { store, settings };
}

describe('settings store reads', () => {
  test('defaults are sound on', () => {
    const { settings } = makeSettings();
    const state = settings.getState();
    expect(state.settings).toEqual({ sound: true });
    expect(state.status).toBe('ready');
  });

  test('a stored record is read', () => {
    const store = new MemoryStore();
    store.values.set(SETTINGS_KEY, JSON.stringify({ sound: false }));
    const { settings } = makeSettings({ store });
    expect(settings.getState().settings).toEqual({ sound: false });
  });

  test('a stored theme is tolerated and discarded', () => {
    const store = new MemoryStore();
    store.values.set(SETTINGS_KEY, JSON.stringify({ theme: 'light', sound: false }));
    const { settings } = makeSettings({ store });
    const state = settings.getState();
    expect(state.status).toBe('ready');
    expect(state.settings).toEqual({ sound: false });
  });

  test('corrupt bytes fall back to defaults and are preserved', () => {
    const store = new MemoryStore();
    store.values.set(SETTINGS_KEY, '{"sound":');
    const { settings } = makeSettings({ store });
    const state = settings.getState();
    expect(state.status).toBe('corrupt');
    expect(state.corruptRaw).toBe('{"sound":');
    expect(state.settings).toEqual({ sound: true });
    expect(store.values.get(SETTINGS_KEY)).toBe('{"sound":');
  });

  test('unavailable storage keeps defaults', () => {
    const { settings } = makeSettings({ store: null });
    expect(settings.getState().status).toBe('unavailable');
    expect(settings.getState().settings).toEqual({ sound: true });
  });
});

describe('settings store writes', () => {
  test('setting sound persists', () => {
    const { settings, store } = makeSettings();
    expect(settings.setSound(false)).toEqual({ ok: true });
    expect(settings.getState().settings).toEqual({ sound: false });
    expect(JSON.parse(store.values.get(SETTINGS_KEY) ?? '{}')).toEqual({ sound: false });
  });

  test('a failed write keeps the previous state', () => {
    const { settings, store } = makeSettings();
    settings.setSound(false);
    store.failWrites = true;
    expect(settings.setSound(true)).toEqual({ ok: false, code: 'storage_failed' });
    expect(settings.getState().settings.sound).toBe(false);
  });

  test('unavailable storage refuses writes without throwing', () => {
    const { settings } = makeSettings({ store: null });
    expect(settings.setSound(false)).toEqual({ ok: false, code: 'unavailable' });
    expect(settings.getState().settings.sound).toBe(true);
  });
});

describe('settings store subscription', () => {
  test('subscribers are notified on change and can unsubscribe', () => {
    const { settings } = makeSettings();
    const listener = vi.fn();
    const unsubscribe = settings.subscribe(listener);
    settings.setSound(false);
    expect(listener).toHaveBeenCalled();
    listener.mockClear();
    unsubscribe();
    settings.setSound(true);
    expect(listener).not.toHaveBeenCalled();
  });

  test('refresh picks up an external storage change', () => {
    const { settings, store } = makeSettings();
    store.values.set(SETTINGS_KEY, JSON.stringify({ theme: 'dark', sound: false }));
    settings.refresh();
    expect(settings.getState().settings).toEqual({ sound: false });
  });
});
