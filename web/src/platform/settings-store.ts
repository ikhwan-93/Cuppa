import {
  DEFAULT_SETTINGS,
  readSettings,
  writeSettings,
  type KeyValueStore,
  type Settings,
  type WriteOutcome,
} from './storage';

export interface SettingsState {
  settings: Settings;
  status: 'ready' | 'corrupt' | 'unavailable';
  corruptRaw: string | null;
}

export interface SettingsStoreDeps {
  store: KeyValueStore | null;
}

export interface SettingsStore {
  getState(): SettingsState;
  subscribe(listener: () => void): () => void;
  setSound(sound: boolean): WriteOutcome;
  refresh(): void;
  dispose(): void;
}

export function createSettingsStore(deps: SettingsStoreDeps): SettingsStore {
  const listeners = new Set<() => void>();

  const compute = (): SettingsState => {
    const outcome = readSettings(deps.store);
    const settings = outcome.kind === 'ok' ? outcome.value : DEFAULT_SETTINGS;
    return {
      settings,
      status:
        outcome.kind === 'corrupt'
          ? 'corrupt'
          : outcome.kind === 'unavailable'
            ? 'unavailable'
            : 'ready',
      corruptRaw: outcome.kind === 'corrupt' ? outcome.raw : null,
    };
  };

  let state = compute();

  const notify = (): void => {
    for (const listener of listeners) listener();
  };

  const setState = (next: SettingsState): void => {
    const changed =
      next.settings.sound !== state.settings.sound || next.status !== state.status;
    state = next;
    if (changed) notify();
  };

  const commit = (next: Settings): WriteOutcome => {
    const written = writeSettings(deps.store, next);
    if (!written.ok) return written;
    setState(compute());
    return { ok: true };
  };

  return {
    getState: () => state,

    subscribe(listener: () => void): () => void {
      listeners.add(listener);
      return () => {
        listeners.delete(listener);
      };
    },

    setSound(sound: boolean): WriteOutcome {
      return commit({ ...state.settings, sound });
    },

    refresh(): void {
      setState(compute());
    },

    dispose(): void {
      listeners.clear();
    },
  };
}
