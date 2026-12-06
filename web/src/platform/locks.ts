/**
 * Web Locks wrappers. `localStorage` is never used as a fabricated mutex; when
 * Web Locks are unavailable, persistent writes and import are disabled.
 */

export interface LockManagerLike {
  request(
    name: string,
    options: { ifAvailable?: boolean; mode?: 'exclusive' | 'shared' },
    callback: (lock: { name: string } | null) => Promise<void> | void,
  ): Promise<void>;
}

export type LockResult<T> =
  | { ok: true; value: T }
  | { ok: false; reason: 'unsupported' | 'failed' };

export interface OwnershipResult {
  owned: boolean;
  unsupported: boolean;
  release(): void;
}

export const LIBRARY_WRITE_LOCK = 'cuppa.library.write';
export const BREW_OWNER_LOCK = 'cuppa.brew.owner';

export function getLockManager(): LockManagerLike | null {
  if (typeof navigator === 'undefined') return null;
  const locks = (navigator as Navigator & { locks?: LockManagerLike }).locks;
  return locks ?? null;
}

export async function withExclusiveLock<T>(
  name: string,
  run: () => Promise<T>,
  manager: LockManagerLike | null = getLockManager(),
): Promise<LockResult<T>> {
  if (manager === null) return { ok: false, reason: 'unsupported' };

  let value: T | undefined;
  let failed = false;
  try {
    await manager.request(name, { mode: 'exclusive' }, async () => {
      value = await run();
    });
  } catch {
    failed = true;
  }

  if (failed) return { ok: false, reason: 'failed' };
  return { ok: true, value: value as T };
}

/** Holds an exclusive lock until `release()` is called. */
export function acquireOwnership(
  name: string,
  manager: LockManagerLike | null = getLockManager(),
): Promise<OwnershipResult> {
  if (manager === null) {
    return Promise.resolve({ owned: false, unsupported: true, release: () => undefined });
  }

  return new Promise<OwnershipResult>((resolve) => {
    let settled = false;
    let release: () => void = () => undefined;

    const settle = (owned: boolean): void => {
      if (settled) return;
      settled = true;
      resolve({ owned, unsupported: false, release: () => release() });
    };

    void manager
      .request(name, { ifAvailable: true, mode: 'exclusive' }, (lock) => {
        if (lock === null) {
          settle(false);
          return Promise.resolve();
        }
        return new Promise<void>((resolveHeld) => {
          release = () => {
            release = () => undefined;
            resolveHeld();
          };
          settle(true);
        });
      })
      .catch(() => settle(false));
  });
}
