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
  applied: string[];
  emitSystem: (dark: boolean) => void;
  settings: ReturnType<typeof createSettingsStore>;
}

function makeSettings(overrides: { store?: KeyValueStore | null; dark?: boolean } = {}): Harness {
  const store = overrides.store === undefined ? new MemoryStore() : (overrides.store as MemoryStore);
  const applied: string[] = [];
  const listeners: ((dark: boolean) => void)[] = [];
  let dark = overrides.dark ?? false;

  const settings = createSettingsStore({
    store,
    systemDark: () => dark,
    watchSystem: (listener) => {
      listeners.push(listener);
      return () => {
        const index = listeners.indexOf(listener);
        if (index >= 0) listeners.splice(index, 1);
      };
    },
    apply: (resolved) => applied.push(resolved),
  });

  return {
    store,
    applied,
    emitSystem: (next: boolean) => {
      dark = next;
      for (const listener of [...listeners]) listener(next);
    },
    settings,
  };
}

describe('settings store reads', () => {
  test('defaults are System theme with sound on', () => {
    const { settings, applied } = makeSettings({ dark: true });
    const state = settings.getState();
    expect(state.settings).toEqual({ theme: 'system', sound: true });
    expect(state.status).toBe('ready');
    expect(state.resolvedTheme).toBe('dark');
    expect(applied).toEqual(['dark']);
  });

  test('a stored record is read and applied', () => {
    const store = new MemoryStore();
    store.values.set(SETTINGS_KEY, JSON.stringify({ theme: 'light', sound: false }));
    const { settings } = makeSettings({ store, dark: true });
    expect(settings.getState().settings).toEqual({ theme: 'light', sound: false });
    expect(settings.getState().resolvedTheme).toBe('light');
  });

  test('corrupt bytes fall back to defaults and are preserved', () => {
    const store = new MemoryStore();
    store.values.set(SETTINGS_KEY, '{"theme":');
    const { settings } = makeSettings({ store });
    const state = settings.getState();
    expect(state.status).toBe('corrupt');
    expect(state.corruptRaw).toBe('{"theme":');
    expect(state.settings).toEqual({ theme: 'system', sound: true });
    expect(store.values.get(SETTINGS_KEY)).toBe('{"theme":');
  });

  test('unavailable storage keeps defaults', () => {
    const { settings } = makeSettings({ store: null });
    expect(settings.getState().status).toBe('unavailable');
    expect(settings.getState().settings).toEqual({ theme: 'system', sound: true });
  });
});

describe('settings store writes', () => {
  test('setting a theme persists and applies it', () => {
    const { settings, store, applied } = makeSettings({ dark: false });
    expect(settings.setTheme('dark')).toEqual({ ok: true });
    expect(settings.getState().settings.theme).toBe('dark');
    expect(settings.getState().resolvedTheme).toBe('dark');
    expect(JSON.parse(store.values.get(SETTINGS_KEY) ?? '{}')).toEqual({ theme: 'dark', sound: true });
    expect(applied.at(-1)).toBe('dark');
  });

  test('setting sound persists without touching the theme', () => {
    const { settings, store } = makeSettings();
    expect(settings.setSound(false)).toEqual({ ok: true });
    expect(settings.getState().settings).toEqual({ theme: 'system', sound: false });
    expect(JSON.parse(store.values.get(SETTINGS_KEY) ?? '{}')).toEqual({ theme: 'system', sound: false });
  });

  test('a failed write keeps the previous state', () => {
    const { settings, store } = makeSettings();
    settings.setTheme('light');
    store.failWrites = true;
    expect(settings.setTheme('dark')).toEqual({ ok: false, code: 'storage_failed' });
    expect(settings.getState().settings.theme).toBe('light');
  });

  test('unavailable storage refuses writes without throwing', () => {
    const { settings } = makeSettings({ store: null });
    expect(settings.setTheme('dark')).toEqual({ ok: false, code: 'unavailable' });
    expect(settings.getState().settings.theme).toBe('system');
  });
});

describe('settings store system theme', () => {
  test('System follows system changes', () => {
    const { settings, emitSystem } = makeSettings({ dark: false });
    expect(settings.getState().resolvedTheme).toBe('light');
    emitSystem(true);
    expect(settings.getState().resolvedTheme).toBe('dark');
  });

  test('an explicit theme ignores system changes', () => {
    const { settings, emitSystem } = makeSettings({ dark: false });
    settings.setTheme('light');
    emitSystem(true);
    expect(settings.getState().resolvedTheme).toBe('light');
  });

  test('returning to System re-applies the current system value', () => {
    const { settings, emitSystem } = makeSettings({ dark: false });
    settings.setTheme('light');
    emitSystem(true);
    settings.setTheme('system');
    expect(settings.getState().resolvedTheme).toBe('dark');
  });
});

describe('settings store subscription', () => {
  test('subscribers are notified on change and can unsubscribe', () => {
    const { settings, emitSystem } = makeSettings();
    const listener = vi.fn();
    const unsubscribe = settings.subscribe(listener);
    settings.setSound(false);
    expect(listener).toHaveBeenCalled();
    listener.mockClear();
    unsubscribe();
    emitSystem(true);
    expect(listener).not.toHaveBeenCalled();
  });

  test('refresh picks up an external storage change', () => {
    const { settings, store } = makeSettings();
    store.values.set(SETTINGS_KEY, JSON.stringify({ theme: 'dark', sound: false }));
    settings.refresh();
    expect(settings.getState().settings).toEqual({ theme: 'dark', sound: false });
  });
});
