import { validateCustomRecipe } from '@/core/validate';
import type { LibraryRecord } from '@/core/library';
import { mergeForArrival } from '@/core/sync/merge';
import { SupabaseAuth, type AuthOutcome } from './auth';
import {
  EMPTY_SYNC_STATE,
  type AccountSession,
  type SyncRequest,
  type SyncReply,
  type SyncState,
  type SyncStatus,
  type SyncTransport,
} from './contracts';

export interface LibrarySyncDeps {
  transport: SyncTransport;
  baseUrl: string;
  anonKey: string;
  /** The persisted session, or null when signed out. Read per call. */
  session: () => AccountSession | null;
  /** Persists a refreshed session, or clears it when null. */
  replaceSession: (session: AccountSession | null) => void;
  /** The device library as it stands. */
  readLibrary: () => LibraryRecord;
  /**
   * Writes a merge result through the revision-guarded store. `expectedRevision`
   * is the device revision the merge was built on; false refuses.
   */
  applyMerge: (merged: LibraryRecord, expectedRevision: number) => Promise<boolean> | boolean;
  readState: () => SyncState;
  writeState: (state: SyncState) => void;
  /** The bundled catalog ids, so a stock favorite survives a merge. */
  curatedIds: () => readonly string[];
}

/** The account copy plus the revision a write must be built on. */
interface Remote {
  revision: number;
  record: LibraryRecord;
  hasRow: boolean;
}

type Pull = { ok: true; remote: Remote } | { ok: false; status: SyncStatus };

type Push = { kind: 'accepted' } | { kind: 'refused' } | { kind: 'stopped'; status: SyncStatus };

type Outcome = { kind: 'reply'; status: number; body: string } | { kind: 'offline' } | { kind: 'unauthorized' };

/**
 * Pull, merge, write and push against the account's single library row.
 *
 * The row's `revision` is the guard: a write carries the revision it was built
 * on, the server refuses a stale one, and the cycle is retried once after a
 * fresh pull. A failure never changes the device library.
 */
export class LibrarySync {
  private readonly deps: LibrarySyncDeps;
  private readonly auth: SupabaseAuth;
  /** Set by the last failure so the caller reports the real reason. */
  private lastStatus: SyncStatus = 'offline';

  constructor(deps: LibrarySyncDeps) {
    this.deps = deps;
    this.auth = new SupabaseAuth({ transport: deps.transport, baseUrl: deps.baseUrl, anonKey: deps.anonKey });
  }

  get configured(): boolean {
    return this.deps.baseUrl.length > 0 && this.deps.anonKey.length > 0;
  }

  /** Sign-in and app start: pull, merge silently, write locally, then push. */
  async syncOnArrival(): Promise<SyncStatus> {
    if (!this.configured) return 'unavailable';
    const session = this.deps.session();
    if (session === null) return 'signedOut';

    const first = await this.pull(session);
    if (!first.ok) return first.status;
    let pulled = first.remote;

    for (let attempt = 0; attempt < 2; attempt += 1) {
      const merged = await this.mergeAndWrite(pulled);
      if (merged === null) return this.lastStatus;

      const pushed = await this.push(session, pulled, merged);
      if (pushed.kind === 'accepted') return 'synced';
      if (pushed.kind === 'stopped') return pushed.status;
      if (attempt === 0) {
        const again = await this.pull(session);
        if (!again.ok) return again.status;
        pulled = again.remote;
      }
    }
    return 'notOnAccount';
  }

  /**
   * The hook after a local save, delete or favorite change. It never changes
   * the device library; a refused push is a status the next sync resolves.
   */
  async pushAfterLocalWrite(): Promise<SyncStatus> {
    if (!this.configured) return 'unavailable';
    const session = this.deps.session();
    if (session === null) return 'signedOut';
    const stored = this.deps.readState();
    if (!stored.hasAccountCopy) return this.syncOnArrival();

    const local = this.deps.readLibrary();
    const remote: Remote = {
      revision: stored.remoteRevision,
      record: { revision: stored.remoteRevision, recipes: [], favoriteIds: [] },
      hasRow: true,
    };
    const pushed = await this.push(session, remote, local);
    if (pushed.kind === 'accepted') return 'synced';
    if (pushed.kind === 'stopped') return pushed.status;
    return 'notOnAccount';
  }

  /** Sign out: drop the device's tokens and leave its recipes alone. */
  async signOut(): Promise<void> {
    const session = this.deps.session();
    this.deps.replaceSession(null);
    if (this.configured && session !== null) await this.auth.signOut(session.accessToken);
  }

  // ---- pull ---------------------------------------------------------------

  private async pull(session: AccountSession): Promise<Pull> {
    const outcome = await this.call(session, {
      method: 'GET',
      url: `${this.deps.baseUrl}/rest/v1/cuppa_library?select=library,revision`,
      headers: this.headers(session),
    });
    if (outcome.kind === 'offline') return { ok: false, status: 'offline' };
    if (outcome.kind === 'unauthorized') return { ok: false, status: 'signedOut' };
    if (outcome.status < 200 || outcome.status > 299) {
      this.lastStatus = outcome.status === 401 ? 'signedOut' : 'notOnAccount';
      return { ok: false, status: this.lastStatus };
    }

    const rows = parseArray(outcome.body);
    const row = rows?.[0];
    if (rows === null || row === undefined) {
      // No row yet: the account is empty and the first push inserts it.
      return { ok: true, remote: { revision: 0, record: { revision: 0, recipes: [], favoriteIds: [] }, hasRow: false } };
    }
    if (!isObject(row)) return { ok: false, status: this.notOnAccount() };

    const revision = row.revision;
    if (typeof revision !== 'number' || !Number.isInteger(revision) || revision < 0) {
      return { ok: false, status: this.notOnAccount() };
    }
    const stored = row.library;
    if (!isObject(stored)) return { ok: false, status: this.notOnAccount() };

    const wires = stored.recipes;
    const favoriteIds = stored.favoriteIds;
    if (!Array.isArray(wires) || !Array.isArray(favoriteIds)) {
      return { ok: false, status: this.notOnAccount() };
    }

    const recipes: LibraryRecord["recipes"] = [];
    for (const wire of wires) {
      // A record this build cannot validate refuses the pull rather than being
      // dropped, so a newer app's recipe never silently disappears.
      const validated = validateCustomRecipe(wire);
      if (!validated.ok) return { ok: false, status: this.notOnAccount() };
      recipes.push(validated.value);
    }

    const favorites: string[] = [];
    for (const id of favoriteIds) {
      if (typeof id !== 'string') return { ok: false, status: this.notOnAccount() };
      favorites.push(id);
    }

    return {
      ok: true,
      remote: { revision, record: { revision, recipes, favoriteIds: favorites }, hasRow: true },
    };
  }

  // ---- merge --------------------------------------------------------------

  private async mergeAndWrite(pulled: Remote): Promise<LibraryRecord | null> {
    const local = this.deps.readLibrary();
    const stored = this.deps.readState();
    const merged = mergeForArrival(local, pulled.record, new Set(stored.syncedIds), this.deps.curatedIds());
    if (!merged.ok) {
      this.lastStatus = 'notOnAccount';
      return null;
    }
    // An unchanged merge is not a write: a pull that changes nothing must not
    // churn the device revision, so the next push still carries the same guard.
    if (sameContent(local, merged.value.preview.merged)) return local;
    if (!(await this.deps.applyMerge(merged.value.preview.merged, local.revision))) {
      this.lastStatus = 'notOnAccount';
      return null;
    }
    return merged.value.preview.merged;
  }

  // ---- push ---------------------------------------------------------------

  private async push(session: AccountSession, remote: Remote, record: LibraryRecord): Promise<Push> {
    const revision = remote.revision + 1;
    const request: SyncRequest = remote.hasRow
      ? {
          method: 'PATCH',
          url: `${this.deps.baseUrl}/rest/v1/cuppa_library?revision=eq.${remote.revision}`,
          headers: { ...this.headers(session), Prefer: 'return=representation' },
          body: JSON.stringify({ library: libraryWire(record), revision }),
        }
      : {
          method: 'POST',
          url: `${this.deps.baseUrl}/rest/v1/cuppa_library`,
          headers: { ...this.headers(session), Prefer: 'return=representation' },
          // The insert names its own owner. The table is meant to fill `user_id`
          // from `auth.uid()`, but a table created without that default refuses
          // the row, and the policy still decides ownership either way.
          body: JSON.stringify({ user_id: session.userId, library: libraryWire(record), revision }),
        };

    const outcome = await this.call(session, request);
    if (outcome.kind === 'offline') return { kind: 'stopped', status: 'offline' };
    if (outcome.kind === 'unauthorized') return { kind: 'stopped', status: 'signedOut' };
    if (outcome.status < 200 || outcome.status > 299) {
      this.lastStatus = outcome.status === 401 ? 'signedOut' : 'notOnAccount';
      return { kind: 'stopped', status: this.lastStatus };
    }

    // With `return=representation`, an empty array means the revision guard
    // matched no row: the write was refused, not applied.
    const rows = parseArray(outcome.body);
    if (rows !== null && rows.length === 0) return { kind: 'refused' };

    const returned = rows?.[0];
    const accepted =
      isObject(returned) && typeof returned.revision === 'number' && Number.isInteger(returned.revision)
        ? returned.revision
        : revision;

    this.deps.writeState({
      syncedIds: record.recipes.map((recipe) => recipe.id),
      remoteRevision: accepted,
      hasAccountCopy: true,
    });
    return { kind: 'accepted' };
  }

  // ---- auth ---------------------------------------------------------------

  /** One request; a 401 refreshes the session once, then signs out when refused. */
  private async call(session: AccountSession, request: SyncRequest): Promise<Outcome> {
    const first = await this.deps.transport.call(request);
    if (first.kind === 'offline') return { kind: 'offline' };
    if (first.status !== 401) return { kind: 'reply', status: first.status, body: first.body };

    const refreshed = await this.auth.refresh(session.refreshToken);
    if (refreshed.kind === 'offline') return { kind: 'offline' };
    if (isSignedIn(refreshed)) {
      this.deps.replaceSession(refreshed.session);
      const again = await this.deps.transport.call({
        ...request,
        headers: { ...request.headers, Authorization: `Bearer ${refreshed.session.accessToken}` },
      });
      if (again.kind === 'offline') return { kind: 'offline' };
      return { kind: 'reply', status: again.status, body: again.body };
    }

    // A rate limit is a wait, not a refusal: keep the session and try again later.
    if (refreshed.kind === 'rateLimited') return { kind: 'offline' };

    this.deps.replaceSession(null);
    return { kind: 'unauthorized' };
  }

  private headers(session: AccountSession): Record<string, string> {
    return {
      apikey: this.deps.anonKey,
      Authorization: `Bearer ${session.accessToken}`,
      Accept: 'application/json',
      'Content-Type': 'application/json',
    };
  }

  private notOnAccount(): SyncStatus {
    this.lastStatus = 'notOnAccount';
    return this.lastStatus;
  }
}

/** True when two records hold the same recipes and favorites, order aside. */
function sameContent(a: LibraryRecord, b: LibraryRecord): boolean {
  if (a.favoriteIds.length !== b.favoriteIds.length) return false;
  if (a.recipes.length !== b.recipes.length) return false;
  for (let i = 0; i < a.favoriteIds.length; i += 1) {
    if (a.favoriteIds[i] !== b.favoriteIds[i]) return false;
  }
  const byId = (record: LibraryRecord): string =>
    JSON.stringify([...record.recipes].sort((left, right) => (left.id < right.id ? -1 : left.id > right.id ? 1 : 0)));
  return byId(a) === byId(b);
}

/** The `library` column value, with the canonical record shape. */
function libraryWire(record: LibraryRecord): { recipes: LibraryRecord['recipes']; favoriteIds: string[] } {
  return { recipes: record.recipes, favoriteIds: record.favoriteIds };
}

function isSignedIn(outcome: AuthOutcome): outcome is Extract<AuthOutcome, { kind: 'signedIn' }> {
  return outcome.kind === 'signedIn';
}

function isObject(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function parseArray(body: string): unknown[] | null {
  let value: unknown;
  try {
    value = JSON.parse(body) as unknown;
  } catch {
    return null;
  }
  return Array.isArray(value) ? value : null;
}

export type { SyncReply };
export { EMPTY_SYNC_STATE };
