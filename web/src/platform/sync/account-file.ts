import type { KeyValueStore } from '../storage';
import {
  EMPTY_SYNC_STATE,
  type AccountSession,
  type SyncState,
} from './contracts';

/** The one key: session and arrival bookkeeping, apart from settings and the library. */
export const ACCOUNT_KEY = 'cuppa.account.v1';

export interface AccountFile {
  /** The stored session, or null when signed out or the file is unreadable. */
  session(): AccountSession | null;
  /** Persists a session; `null` clears it. */
  replace(session: AccountSession | null): void;
  /** The ids the device knew after the last successful sync. */
  state(): SyncState;
  write(state: SyncState): void;
  /** Sign-out: drop both, in one write. */
  clear(): void;
}

interface Stored {
  session?: AccountSession | null;
  state?: SyncState | null;
}

/**
 * The account file. Storage is optional so a blocked browser still signs in for
 * this visit; a corrupt file reads as signed out and is never rewritten by a
 * read, so the bytes stay available for a later export.
 */
export function createAccountFile(store: KeyValueStore | null): AccountFile {
  let memory: Stored = {};

  const read = (): Stored => {
    if (store === null) return memory;
    let raw: string | null;
    try {
      raw = store.getItem(ACCOUNT_KEY);
    } catch {
      return memory;
    }
    if (raw === null) return {};
    let parsed: unknown;
    try {
      parsed = JSON.parse(raw) as unknown;
    } catch {
      return {};
    }
    if (typeof parsed !== 'object' || parsed === null || Array.isArray(parsed)) return {};
    const record = parsed as Record<string, unknown>;
    return { session: readSession(record.session), state: readState(record.state) };
  };

  const write = (next: Stored): void => {
    memory = next;
    if (store === null) return;
    try {
      store.setItem(ACCOUNT_KEY, JSON.stringify(next));
    } catch {
      // A full or blocked store keeps the value in memory for this visit.
    }
  };

  return {
    session(): AccountSession | null {
      return read().session ?? null;
    },

    replace(session: AccountSession | null): void {
      const current = read();
      write({ session, state: session === null ? null : (current.state ?? null) });
    },

    state(): SyncState {
      return read().state ?? EMPTY_SYNC_STATE;
    },

    write(state: SyncState): void {
      const current = read();
      write({ session: current.session ?? null, state });
    },

    clear(): void {
      write({ session: null, state: null });
      if (store === null) return;
      // A cleared file still names both fields as absent; keeping the object
      // shape means a later read cannot mistake it for corrupt bytes.
      try {
        store.setItem(ACCOUNT_KEY, JSON.stringify({ session: null, state: null }));
      } catch {
        // Nothing more to do: the in-memory copy is already clear.
      }
    },
  };
}

function readSession(value: unknown): AccountSession | null {
  if (typeof value !== 'object' || value === null || Array.isArray(value)) return null;
  const candidate = value as Record<string, unknown>;
  const userId = candidate.userId;
  const email = candidate.email;
  const accessToken = candidate.accessToken;
  const refreshToken = candidate.refreshToken;
  const expiresAtEpochSeconds = candidate.expiresAtEpochSeconds;
  if (typeof userId !== 'string' || userId.length === 0) return null;
  if (typeof email !== 'string') return null;
  if (typeof accessToken !== 'string' || accessToken.length === 0) return null;
  if (typeof refreshToken !== 'string' || refreshToken.length === 0) return null;
  if (typeof expiresAtEpochSeconds !== 'number' || !Number.isFinite(expiresAtEpochSeconds)) return null;
  return { userId, email, accessToken, refreshToken, expiresAtEpochSeconds };
}

function readState(value: unknown): SyncState | null {
  if (typeof value !== 'object' || value === null || Array.isArray(value)) return null;
  const candidate = value as Record<string, unknown>;
  const syncedIds = candidate.syncedIds;
  const remoteRevision = candidate.remoteRevision;
  const hasAccountCopy = candidate.hasAccountCopy;
  if (!Array.isArray(syncedIds) || !syncedIds.every((id) => typeof id === 'string')) return null;
  if (typeof remoteRevision !== 'number' || !Number.isInteger(remoteRevision) || remoteRevision < 0) return null;
  if (typeof hasAccountCopy !== 'boolean') return null;
  return { syncedIds, remoteRevision, hasAccountCopy };
}
