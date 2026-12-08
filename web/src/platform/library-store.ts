import { mergeLibrary, emptyLibrary, toggleFavorite, upsertCustom, deleteCustom, type LibraryRecord } from '../core/library';
import { LIBRARY_WRITE_LOCK, withExclusiveLock, type LockManagerLike } from './locks';
import { clearLibrary, readLibrary, writeLibrary, type KeyValueStore } from './storage';
import type { CustomRecipe } from '../core/model';
import type { ImportPreview } from '../core/backup';

export type WriteRefusal =
  | 'unavailable'
  | 'locks_unsupported'
  | 'corrupt'
  | 'conflict'
  | 'quota_exceeded'
  | 'storage_failed'
  | 'limit_exceeded';

export type StoreWriteResult =
  | { ok: true; value: LibraryRecord }
  | { ok: false; reason: WriteRefusal };

export interface LibraryStoreState {
  status: 'ready' | 'corrupt' | 'unavailable';
  library: LibraryRecord;
  corruptRaw: string | null;
  canWrite: boolean;
  blockedReason: 'none' | 'storage_unavailable' | 'locks_unsupported' | 'corrupt';
}

export interface LibraryStoreDeps {
  store: KeyValueStore | null;
  locks: LockManagerLike | null;
  curatedIds: readonly string[];
  now?: () => Date;
  /**
   * Called after a save, delete or favorite change succeeds, so sync can push
   * it. Never called for an import or a refused write: those are not local
   * edits the device is responsible for sending.
   */
  onLocalWrite?: () => void;
}

export interface LibraryStore {
  getState(): LibraryStoreState;
  subscribe(listener: () => void): () => void;
  refresh(): void;
  toggleFavorite(id: string): Promise<StoreWriteResult>;
  saveCustom(recipe: CustomRecipe, options: { baseUpdatedAt: string | null }): Promise<StoreWriteResult>;
  deleteCustom(id: string): Promise<StoreWriteResult>;
  commitImport(preview: ImportPreview, expectedRevision: number): Promise<StoreWriteResult>;
  resetLocalData(): Promise<StoreWriteResult>;
}

type Mutation = (
  current: LibraryRecord,
) =>
  | { ok: true; value: Pick<LibraryRecord, 'recipes' | 'favoriteIds'> }
  | { ok: false; reason: WriteRefusal };

export function createLibraryStore(deps: LibraryStoreDeps): LibraryStore {
  const listeners = new Set<() => void>();

  const compute = (): LibraryStoreState => {
    const outcome = readLibrary(deps.store);
    if (outcome.kind === 'unavailable') {
      return {
        status: 'unavailable',
        library: emptyLibrary(),
        corruptRaw: null,
        canWrite: false,
        blockedReason: 'storage_unavailable',
      };
    }
    if (outcome.kind === 'corrupt') {
      return {
        status: 'corrupt',
        library: emptyLibrary(),
        corruptRaw: outcome.raw,
        canWrite: false,
        blockedReason: 'corrupt',
      };
    }
    const library = outcome.kind === 'ok' ? outcome.value : emptyLibrary();
    if (deps.locks === null) {
      return {
        status: 'ready',
        library,
        corruptRaw: null,
        canWrite: false,
        blockedReason: 'locks_unsupported',
      };
    }
    return { status: 'ready', library, corruptRaw: null, canWrite: true, blockedReason: 'none' };
  };

  let state = compute();

  const notify = (): void => {
    for (const listener of listeners) listener();
  };

  const setState = (next: LibraryStoreState): void => {
    state = next;
    notify();
  };

  const refuse = (reason: WriteRefusal): StoreWriteResult => ({ ok: false, reason });

  const mutate = async (mutation: Mutation, localWrite = false): Promise<StoreWriteResult> => {
    if (deps.store === null) return refuse('unavailable');
    if (deps.locks === null) return refuse('locks_unsupported');

    const locked = await withExclusiveLock(
      LIBRARY_WRITE_LOCK,
      async (): Promise<StoreWriteResult> => {
        const latest = readLibrary(deps.store);
        if (latest.kind === 'corrupt') return refuse('corrupt');
        if (latest.kind === 'unavailable') return refuse('unavailable');
        const current = latest.kind === 'ok' ? latest.value : emptyLibrary();

        const outcome = mutation(current);
        if (!outcome.ok) return outcome;

        const next = mergeLibrary(current, outcome.value);
        const written = writeLibrary(deps.store, next);
        if (!written.ok) {
          return refuse(written.code === 'quota_exceeded' ? 'quota_exceeded' : 'storage_failed');
        }
        return { ok: true, value: next };
      },
      deps.locks,
    );

    if (!locked.ok) {
      return refuse(locked.reason === 'unsupported' ? 'locks_unsupported' : 'storage_failed');
    }

    if (locked.value.ok) {
      setState(compute());
      if (localWrite && locked.value.ok) deps.onLocalWrite?.();
    }
    return locked.value;
  };

  return {
    getState: () => state,

    subscribe(listener: () => void): () => void {
      listeners.add(listener);
      return () => {
        listeners.delete(listener);
      };
    },

    refresh(): void {
      setState(compute());
    },

    toggleFavorite(id: string): Promise<StoreWriteResult> {
      return mutate((current) => ({ ok: true, value: toggleFavorite(current, id) }), true);
    },

    saveCustom(recipe: CustomRecipe, options: { baseUpdatedAt: string | null }): Promise<StoreWriteResult> {
      return mutate((current) => {
        const existing = current.recipes.find((candidate) => candidate.id === recipe.id);
        if (options.baseUpdatedAt === null) {
          if (existing !== undefined) return refuse('conflict');
          if (current.recipes.length >= 500) return refuse('limit_exceeded');
          return { ok: true, value: upsertCustom(current, recipe) };
        }
        if (existing === undefined || existing.updatedAt !== options.baseUpdatedAt) {
          return refuse('conflict');
        }
        return { ok: true, value: upsertCustom(current, recipe) };
      }, true);
    },

    deleteCustom(id: string): Promise<StoreWriteResult> {
      return mutate((current) => ({ ok: true, value: deleteCustom(current, id) }), true);
    },

    commitImport(preview: ImportPreview, expectedRevision: number): Promise<StoreWriteResult> {
      return mutate((current) => {
        if (current.revision !== expectedRevision) return refuse('conflict');
        return {
          ok: true,
          value: { recipes: preview.merged.recipes, favoriteIds: preview.merged.favoriteIds },
        };
      });
    },

    async resetLocalData(): Promise<StoreWriteResult> {
      if (deps.store === null) return refuse('unavailable');
      const cleared = clearLibrary(deps.store);
      if (!cleared.ok) {
        return refuse(cleared.code === 'unavailable' ? 'unavailable' : 'storage_failed');
      }
      const next = compute();
      setState(next);
      return { ok: true, value: next.library };
    },
  };
}
