/**
 * Screen wake lock. While a brew is live the screen should not dim, so a
 * glance at the clock does not need a wake-up tap.
 *
 * Best-effort and silent: the browser may refuse (battery saver, an untrusted
 * page) or not support the API at all (iOS Safari before 16.4). A refusal or a
 * missing API changes nothing, shows nothing and writes nothing. Never throws.
 */

export interface WakeLockSentinelLike {
  readonly released: boolean;
  release(): Promise<void>;
  addEventListener(type: 'release', listener: () => void): void;
}

export interface WakeLockRequester {
  request(type: 'screen'): Promise<WakeLockSentinelLike>;
}

export interface ScreenWakeLockOptions {
  /** Omit to use `navigator.wakeLock` when the browser has it; `null` is unsupported. */
  requester?: WakeLockRequester | null;
  isVisible?: () => boolean;
  /** Subscribes to visibility changes and returns an unsubscribe. */
  onVisibility?: (listener: () => void) => () => void;
}

export interface ScreenWakeLock {
  setActive(active: boolean): void;
  dispose(): void;
}

function defaultRequester(): WakeLockRequester | null {
  if (typeof navigator === 'undefined') return null;
  const candidate = (navigator as Navigator & { wakeLock?: WakeLockRequester }).wakeLock;
  return candidate ?? null;
}

function defaultIsVisible(): boolean {
  if (typeof document === 'undefined') return false;
  return document.visibilityState === 'visible';
}

function defaultOnVisibility(listener: () => void): () => void {
  if (typeof document === 'undefined') return () => undefined;
  document.addEventListener('visibilitychange', listener);
  return () => {
    document.removeEventListener('visibilitychange', listener);
  };
}

export function createScreenWakeLock(options: ScreenWakeLockOptions = {}): ScreenWakeLock {
  const requester = options.requester === undefined ? defaultRequester() : options.requester;
  const isVisible = options.isVisible ?? defaultIsVisible;
  const onVisibility = options.onVisibility ?? defaultOnVisibility;

  let active = false;
  let disposed = false;
  let pending = false;
  let sentinel: WakeLockSentinelLike | null = null;

  const release = (target: WakeLockSentinelLike): void => {
    try {
      void target.release().catch(() => undefined);
    } catch {
      /* already released */
    }
  };

  const acquire = (): void => {
    if (requester === null || sentinel !== null || pending || !isVisible()) return;
    pending = true;
    let request: Promise<WakeLockSentinelLike>;
    try {
      request = requester.request('screen');
    } catch {
      pending = false;
      return;
    }
    void request.then(
      (next) => {
        pending = false;
        // The lock may no longer be wanted by the time the request resolves.
        if (disposed || !active) {
          release(next);
          return;
        }
        sentinel = next;
        try {
          next.addEventListener('release', () => {
            if (sentinel === next) sentinel = null;
          });
        } catch {
          /* a sentinel without events still holds the lock */
        }
      },
      () => {
        pending = false;
      },
    );
  };

  const onVisible = (): void => {
    if (active) acquire();
  };

  const unsubscribe = onVisibility(onVisible);

  return {
    setActive(next: boolean): void {
      if (disposed) return;
      active = next;
      if (next) {
        acquire();
        return;
      }
      const held = sentinel;
      sentinel = null;
      if (held !== null) release(held);
    },

    dispose(): void {
      if (disposed) return;
      disposed = true;
      active = false;
      unsubscribe();
      const held = sentinel;
      sentinel = null;
      if (held !== null) release(held);
    },
  };
}
