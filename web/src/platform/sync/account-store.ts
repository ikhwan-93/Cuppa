import type { ImportPreview } from '@/core/backup';
import type { LibraryRecord } from '@/core/library';
import type { KeyValueStore } from '../storage';
import type { LibraryStore } from '../library-store';
import { authSentence, SupabaseAuth, type AuthOutcome } from './auth';
import { createAccountFile, type AccountFile } from './account-file';
import { LibrarySync } from './library-sync';
import type { AccountSession, SyncStatus, SyncTransport } from './contracts';

/** The account endpoint this build was compiled with, or empty when absent. */
export const SUPABASE_URL = process.env.NEXT_PUBLIC_SUPABASE_URL ?? '';
export const SUPABASE_ANON_KEY = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY ?? '';

export type AccountState = {
  /** The build carries a URL and key; Settings hides the section when it does not. */
  configured: boolean;
  session: AccountSession | null;
  status: SyncStatus;
  busy: boolean;
  /** One sentence for the last refusal, shown in place of the status line. */
  message: string | null;
  statusText: string;
};

export interface AccountStore {
  getState(): AccountState;
  subscribe(listener: () => void): () => void;
  signIn(email: string, password: string): Promise<AuthOutcome>;
  signUp(email: string, password: string): Promise<AuthOutcome>;
  signOut(): Promise<void>;
  /** App start and opening Settings: pull and merge when signed in. */
  refresh(): Promise<void>;
  /** After a local save, delete or favorite change. */
  pushAfterLocalWrite(): Promise<void>;
}

export interface AccountStoreDeps {
  store: KeyValueStore | null;
  transport: SyncTransport;
  baseUrl?: string;
  anonKey?: string;
  library: LibraryStore;
  /** The bundled catalog's recipe ids, so a stock favorite survives a merge. */
  curatedIds: () => readonly string[];
  file?: AccountFile;
}

/**
 * The one account this device is signed in to, and the sync status the Settings
 * line shows. The library is passed in per call, so the store can be created
 * before the library it writes through.
 */
export function createAccountStore(deps: AccountStoreDeps): AccountStore {
  const listeners = new Set<() => void>();
  const file = deps.file ?? createAccountFile(deps.store);
  const baseUrl = deps.baseUrl ?? SUPABASE_URL;
  const anonKey = deps.anonKey ?? SUPABASE_ANON_KEY;
  const configured = baseUrl.length > 0 && anonKey.length > 0;

  const auth = new SupabaseAuth({ transport: deps.transport, baseUrl, anonKey });

  let session: AccountSession | null = file.session();
  let status: SyncStatus = session === null ? 'signedOut' : 'offline';
  let busy = false;
  let message: string | null = null;
  /** True once a session has existed in this visit, so a sign-out can say so. */
  let wasSignedIn = session !== null;

  const signedOutHere = (): boolean => session === null && wasSignedIn;

  const statusLine = (): string => {
    if (!configured) return 'Accounts are not configured in this build.';
    if (session === null) {
      return signedOutHere() ? 'Signed out. Your recipes stay on this device.' : 'Your recipes stay on this device.';
    }
    switch (status) {
      case 'synced':
        return 'Your recipes are in step with the account.';
      case 'offline':
        return 'No connection. Changes stay on this device until the next sync.';
      case 'signedOut':
        return 'Signed out. Your recipes stay on this device.';
      case 'notOnAccount':
        return 'Saved here, not yet on the account. The next sync will send it.';
      case 'unavailable':
        return 'Accounts are not configured in this build.';
    }
  };

  const build = (): AccountState => ({
    configured,
    session,
    status,
    busy,
    message,
    statusText: busy ? 'Syncing...' : (message ?? statusLine()),
  });

  // `useSyncExternalStore` compares snapshots by reference, so the same state
  // must be the same object until something actually changes.
  let snapshot = build();

  const notify = (): void => {
    snapshot = build();
    for (const listener of listeners) listener();
  };

  const setStatus = (next: SyncStatus): void => {
    status = next;
    message = null;
    notify();
  };

  const setStatusText = (next: SyncStatus, text: string | null): void => {
    status = next;
    message = text;
    notify();
  };

  const sync = (): LibrarySync =>
    new LibrarySync({
      transport: deps.transport,
      baseUrl,
      anonKey,
      session: () => session,
      replaceSession: (next) => {
        session = next;
        file.replace(next);
      },
      readLibrary: (): LibraryRecord => deps.library.getState().library,
      applyMerge: async (merged, expectedRevision) => {
        const preview: ImportPreview = {
          added: [],
          replaced: [],
          kept: [],
          favoritesAdded: [],
          favoritesSkipped: [],
          merged,
        };
        const outcome = await deps.library.commitImport(preview, expectedRevision);
        return outcome.ok;
      },
      readState: () => file.state(),
      writeState: (next) => file.write(next),
      curatedIds: deps.curatedIds,
    });

  const arrive = async (verb: () => Promise<SyncStatus>): Promise<SyncStatus> => {
    busy = true;
    notify();
    try {
      const next = await verb();
      busy = false;
      setStatus(next);
      return next;
    } catch {
      busy = false;
      setStatus('offline');
      return 'offline';
    }
  };

  const store: AccountStore = {
    getState: () => snapshot,

    subscribe(listener: () => void): () => void {
      listeners.add(listener);
      return () => {
        listeners.delete(listener);
      };
    },

    async signIn(email: string, password: string): Promise<AuthOutcome> {
      const outcome = await auth.signIn(email, password);
      if (outcome.kind !== 'signedIn') {
        message = authSentence(outcome);
        notify();
        return outcome;
      }
      session = outcome.session;
      wasSignedIn = true;
      file.replace(outcome.session);
      await arrive(() => sync().syncOnArrival());
      return outcome;
    },

    async signUp(email: string, password: string): Promise<AuthOutcome> {
      const outcome = await auth.signUp(email, password);
      if (outcome.kind !== 'signedIn') {
        message = authSentence(outcome);
        notify();
        return outcome;
      }
      session = outcome.session;
      wasSignedIn = true;
      file.replace(outcome.session);
      await arrive(() => sync().syncOnArrival());
      return outcome;
    },

    async signOut(): Promise<void> {
      const current = session;
      session = null;
      file.clear();
      setStatusText('signedOut', null);
      if (configured && current !== null) await auth.signOut(current.accessToken);
    },

    async refresh(): Promise<void> {
      if (session === null || busy) return;
      await arrive(() => sync().syncOnArrival());
    },

    async pushAfterLocalWrite(): Promise<void> {
      if (session === null || busy) return;
      await arrive(() => sync().pushAfterLocalWrite());
    },
  };

  return store;
}
