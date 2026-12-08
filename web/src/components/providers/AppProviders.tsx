'use client';

import {
  createContext,
  useContext,
  useEffect,
  useMemo,
  useSyncExternalStore,
  type ReactNode,
} from 'react';
import { createAnnouncer, announcementText, type Announcer } from '@/platform/announcer';
import { createCuePlayer, type CuePlayer } from '@/platform/audio';
import { createBrewStore, type BrewState, type BrewStore } from '@/platform/brew-store';
import { createBrowserClock } from '@/platform/clock';
import { createLibraryStore, type LibraryStore, type LibraryStoreState } from '@/platform/library-store';
import { getLockManager } from '@/platform/locks';
import { createSettingsStore, type SettingsState, type SettingsStore } from '@/platform/settings-store';
import { browserTransport } from '@/platform/sync/fetch-transport';
import { createAccountStore, type AccountState, type AccountStore } from '@/platform/sync/account-store';
import { getBrowserStore } from '@/platform/storage';
import { createScreenWakeLock } from '@/platform/wake-lock';
import { emptyLibrary } from '@/core/library';

export interface AppStores {
  library: LibraryStore;
  brew: BrewStore;
  settings: SettingsStore;
  account: AccountStore;
  audio: CuePlayer;
  announcer: Announcer;
  curatedIds: readonly string[];
}

const StoreContext = createContext<AppStores | null>(null);

const SERVER_LIBRARY_STATE: LibraryStoreState = {
  status: 'ready',
  library: emptyLibrary(),
  corruptRaw: null,
  canWrite: false,
  blockedReason: 'none',
};

const SERVER_SETTINGS_STATE: SettingsState = {
  settings: { theme: 'system', sound: true },
  resolvedTheme: 'light',
  status: 'ready',
  corruptRaw: null,
};

const SERVER_ACCOUNT_STATE: AccountState = {
  configured: false,
  session: null,
  status: 'unavailable',
  busy: false,
  message: null,
  statusText: 'Your recipes stay on this device.',
};

const SERVER_BREW_STATE: BrewState = {
  phase: 'empty',
  ownership: 'none',
  recipe: null,
  doseTenths: null,
  scaled: null,
  timer: {
    status: 'idle',
    sessionId: null,
    accumulatedMs: 0,
    startMonoMs: null,
    elapsedMs: 0,
    stageIndex: 0,
    lastCueIndex: 0,
  },
  context: null,
  locksUnsupported: false,
  conflict: 'none',
  restored: false,
};

const noopSubscribe = (): (() => void) => () => undefined;

export function AppProviders({
  curatedIds,
  children,
}: {
  curatedIds: readonly string[];
  children: ReactNode;
}): ReactNode {
  const stores = useMemo<AppStores>(() => {
    const store = getBrowserStore();
    const locks = getLockManager();
    const announcer = createAnnouncer();
    const settings = createSettingsStore({ store });
    const audio = createCuePlayer({ enabled: settings.getState().settings.sound });
    // The account store is created after the library it writes through, and the
    // library reports each local edit back to it. The hook reads the variable at
    // call time, so it is never stale and never undefined when invoked.
    let account: AccountStore | null = null;
    const library = createLibraryStore({
      store,
      locks,
      curatedIds,
      onLocalWrite: () => {
        void account?.pushAfterLocalWrite();
      },
    });
    account = createAccountStore({
      store,
      transport: browserTransport(),
      library,
      curatedIds: () => curatedIds,
    });
    const brew = createBrewStore({
      store,
      locks,
      clock: createBrowserClock(),
      audio,
      announce: (event) => announcer.say(announcementText(event)),
      newSessionId: () => crypto.randomUUID(),
    });
    return { library, brew, settings, account, audio, announcer, curatedIds };
  }, [curatedIds]);

  useEffect(() => {
    const { library, brew, settings, account, audio } = stores;

    // While a brew is live the screen should not dim, and a pull-to-refresh
    // must not reload the page mid-pour. Both are best-effort and silent: a
    // refused wake lock changes nothing, shows nothing and writes nothing.
    const wakeLock = createScreenWakeLock();
    const brewIsLive = (): boolean => {
      const current = brew.getState();
      return (
        (current.phase === 'running' || current.phase === 'paused') && current.ownership !== 'observer'
      );
    };
    const applyBrewLive = (): void => {
      const live = brewIsLive();
      wakeLock.setActive(live);
      document.documentElement.toggleAttribute('data-brew-live', live);
    };
    applyBrewLive();
    const unsubscribeWakeLock = brew.subscribe(applyBrewLive);

    const unsubscribeSettings = settings.subscribe(() => {
      audio.setEnabled(settings.getState().settings.sound);
    });

    const onStorage = (event: StorageEvent): void => {
      if (event.key === null || event.key === 'cuppa.library.v1') library.refresh();
      if (event.key === null || event.key === 'cuppa.settings.v1') settings.refresh();
      if (event.key === null || event.key === 'cuppa.session.v1') brew.handleStorageEvent();
    };

    const onVisibility = (): void => {
      if (document.hidden) {
        brew.saveSnapshot();
        return;
      }
      brew.tick();
    };

    const onPageHide = (): void => {
      brew.saveSnapshot();
      brew.releaseOwnership();
    };

    window.addEventListener('storage', onStorage);
    document.addEventListener('visibilitychange', onVisibility);
    window.addEventListener('pagehide', onPageHide);

    // App start: one quiet pull and merge when a session is stored. It never
    // blocks the first paint and never writes when signed out.
    void account.refresh();

    // Abortable tick loop aligned to the next displayed second. The store only
    // publishes when the visible second, stage or state changes.
    let tickTimer: ReturnType<typeof setTimeout> | null = null;
    const stopTicking = (): void => {
      if (tickTimer !== null) {
        clearTimeout(tickTimer);
        tickTimer = null;
      }
    };
    const scheduleTick = (): void => {
      stopTicking();
      const current = brew.getState();
      if (current.phase !== 'running' || current.ownership === 'observer') return;
      const delay = Math.max(50, 1000 - (current.timer.elapsedMs % 1000));
      tickTimer = setTimeout(() => {
        tickTimer = null;
        brew.tick();
        scheduleTick();
      }, delay);
    };
    const unsubscribeBrew = brew.subscribe(scheduleTick);

    void brew.restore().then(() => {
      scheduleTick();
      applyBrewLive();
    });

    return () => {
      unsubscribeSettings();
      unsubscribeBrew();
      unsubscribeWakeLock();
      wakeLock.dispose();
      document.documentElement.removeAttribute('data-brew-live');
      stopTicking();
      window.removeEventListener('storage', onStorage);
      document.removeEventListener('visibilitychange', onVisibility);
      window.removeEventListener('pagehide', onPageHide);
      settings.dispose();
    };
  }, [stores]);

  return <StoreContext.Provider value={stores}>{children}</StoreContext.Provider>;
}

export function useStores(): AppStores {
  const stores = useContext(StoreContext);
  if (stores === null) throw new Error('AppProviders is missing above this component');
  return stores;
}

/** True once the client has hydrated; server HTML never reads local content. */
export function useHydrated(): boolean {
  return useSyncExternalStore(
    noopSubscribe,
    () => true,
    () => false,
  );
}

export function useLibrary(): LibraryStoreState {
  const { library } = useStores();
  return useSyncExternalStore(
    library.subscribe,
    library.getState,
    () => SERVER_LIBRARY_STATE,
  );
}

export function useSettings(): SettingsState {
  const { settings } = useStores();
  return useSyncExternalStore(
    settings.subscribe,
    settings.getState,
    () => SERVER_SETTINGS_STATE,
  );
}

export function useBrew(): BrewState {
  const { brew } = useStores();
  return useSyncExternalStore(brew.subscribe, brew.getState, () => SERVER_BREW_STATE);
}

export function useAccount(): AccountState {
  const { account } = useStores();
  return useSyncExternalStore(account.subscribe, account.getState, () => SERVER_ACCOUNT_STATE);
}

export function useAnnouncement(): string {
  const { announcer } = useStores();
  return useSyncExternalStore(
    announcer.subscribe,
    announcer.getMessage,
    () => '',
  );
}
