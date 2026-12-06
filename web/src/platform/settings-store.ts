import {
  DEFAULT_SETTINGS,
  readSettings,
  writeSettings,
  type KeyValueStore,
  type Settings,
  type WriteOutcome,
} from './storage';

export type ResolvedTheme = 'light' | 'dark';

export interface SettingsState {
  settings: Settings;
  resolvedTheme: ResolvedTheme;
  status: 'ready' | 'corrupt' | 'unavailable';
  corruptRaw: string | null;
}

export interface SettingsStoreDeps {
  store: KeyValueStore | null;
  /** Current system preference; defaults to `prefers-color-scheme`. */
  systemDark?: () => boolean;
  /** Subscribes to system preference changes; returns an unsubscribe. */
  watchSystem?: (listener: (dark: boolean) => void) => () => void;
  /** Applies the resolved theme to the document. */
  apply?: (resolved: ResolvedTheme) => void;
}

export interface SettingsStore {
  getState(): SettingsState;
  subscribe(listener: () => void): () => void;
  setTheme(theme: Settings['theme']): WriteOutcome;
  setSound(sound: boolean): WriteOutcome;
  refresh(): void;
  dispose(): void;
}

function defaultSystemDark(): boolean {
  if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') return false;
  return window.matchMedia('(prefers-color-scheme: dark)').matches;
}

function defaultWatchSystem(listener: (dark: boolean) => void): () => void {
  if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') return () => undefined;
  const query = window.matchMedia('(prefers-color-scheme: dark)');
  const handler = (event: MediaQueryListEvent): void => listener(event.matches);
  query.addEventListener('change', handler);
  return () => query.removeEventListener('change', handler);
}

function defaultApply(resolved: ResolvedTheme): void {
  if (typeof document === 'undefined') return;
  const root = document.documentElement;
  root.dataset.theme = resolved;
  root.style.colorScheme = resolved;
}

export function createSettingsStore(deps: SettingsStoreDeps): SettingsStore {
  const listeners = new Set<() => void>();
  const systemDark = deps.systemDark ?? defaultSystemDark;
  const apply = deps.apply ?? defaultApply;

  const compute = (): SettingsState => {
    const outcome = readSettings(deps.store);
    const settings = outcome.kind === 'ok' ? outcome.value : DEFAULT_SETTINGS;
    const resolvedTheme: ResolvedTheme =
      settings.theme === 'system' ? (systemDark() ? 'dark' : 'light') : settings.theme;
    return {
      settings,
      resolvedTheme,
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
  apply(state.resolvedTheme);

  const notify = (): void => {
    for (const listener of listeners) listener();
  };

  const setState = (next: SettingsState): void => {
    const changed =
      next.settings.theme !== state.settings.theme ||
      next.settings.sound !== state.settings.sound ||
      next.resolvedTheme !== state.resolvedTheme ||
      next.status !== state.status;
    state = next;
    if (changed) {
      apply(state.resolvedTheme);
      notify();
    }
  };

  const stopWatching = (deps.watchSystem ?? defaultWatchSystem)((dark) => {
    if (state.settings.theme !== 'system') return;
    setState({
      ...state,
      resolvedTheme: dark ? 'dark' : 'light',
    });
  });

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

    setTheme(theme: Settings['theme']): WriteOutcome {
      return commit({ ...state.settings, theme });
    },

    setSound(sound: boolean): WriteOutcome {
      return commit({ ...state.settings, sound });
    },

    refresh(): void {
      setState(compute());
    },

    dispose(): void {
      stopWatching();
      listeners.clear();
    },
  };
}
