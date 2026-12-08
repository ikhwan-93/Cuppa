import { describe, expect, test } from 'vitest';
import { createScreenWakeLock, type ScreenWakeLock, type WakeLockSentinelLike } from '@/platform/wake-lock';

class FakeSentinel implements WakeLockSentinelLike {
  released = false;
  releaseCalls = 0;
  private readonly listeners: Array<() => void> = [];

  release(): Promise<void> {
    this.releaseCalls += 1;
    this.released = true;
    for (const listener of this.listeners) listener();
    return Promise.resolve();
  }

  addEventListener(_type: 'release', listener: () => void): void {
    this.listeners.push(listener);
  }

  /** Simulates the browser releasing the lock, e.g. when the tab is hidden. */
  browserRelease(): void {
    this.released = true;
    for (const listener of this.listeners) listener();
  }
}

class FakeRequester {
  readonly requested: string[] = [];
  readonly sentinels: FakeSentinel[] = [];
  reject = false;

  request(type: 'screen'): Promise<WakeLockSentinelLike> {
    this.requested.push(type);
    if (this.reject) return Promise.reject(new Error('refused'));
    const sentinel = new FakeSentinel();
    this.sentinels.push(sentinel);
    return Promise.resolve(sentinel);
  }
}

interface Harness {
  lock: ScreenWakeLock;
  requester: FakeRequester;
  setVisible(value: boolean): void;
  fireVisibility(): void;
  removals(): number;
}

function harness(): Harness {
  const requester = new FakeRequester();
  let visible = true;
  let removals = 0;
  let listener: (() => void) | null = null;

  const lock = createScreenWakeLock({
    requester,
    isVisible: () => visible,
    onVisibility: (next) => {
      listener = next;
      return () => {
        removals += 1;
        listener = null;
      };
    },
  });

  return {
    lock,
    requester,
    setVisible(value: boolean) {
      visible = value;
    },
    fireVisibility() {
      listener?.();
    },
    removals: () => removals,
  };
}

const flush = (): Promise<void> => new Promise((resolve) => setTimeout(resolve, 0));

describe('createScreenWakeLock', () => {
  test('an active lock is requested once', async () => {
    const h = harness();
    h.lock.setActive(true);
    await flush();
    h.lock.setActive(true);
    await flush();
    expect(h.requester.requested).toEqual(['screen']);
    expect(h.requester.sentinels).toHaveLength(1);
  });

  test('going inactive releases the held sentinel, and active again re-requests', async () => {
    const h = harness();
    h.lock.setActive(true);
    await flush();
    h.lock.setActive(false);
    await flush();
    expect(h.requester.sentinels[0]?.releaseCalls).toBe(1);
    h.lock.setActive(true);
    await flush();
    expect(h.requester.requested).toEqual(['screen', 'screen']);
  });

  test('a browser release is re-acquired when the page becomes visible again', async () => {
    const h = harness();
    h.lock.setActive(true);
    await flush();
    h.requester.sentinels[0]?.browserRelease();
    h.fireVisibility();
    await flush();
    expect(h.requester.requested).toEqual(['screen', 'screen']);
  });

  test('a refused request never throws and holds nothing', async () => {
    const h = harness();
    h.requester.reject = true;
    expect(() => h.lock.setActive(true)).not.toThrow();
    await flush();
    expect(() => h.lock.setActive(false)).not.toThrow();
    await flush();
    expect(h.requester.requested).toEqual(['screen']);
  });

  test('an unsupported browser is a no-op', async () => {
    const lock = createScreenWakeLock({
      requester: null,
      isVisible: () => true,
      onVisibility: () => () => undefined,
    });
    expect(() => lock.setActive(true)).not.toThrow();
    await flush();
    expect(() => lock.dispose()).not.toThrow();
  });

  test('dispose releases the sentinel and stops listening', async () => {
    const h = harness();
    h.lock.setActive(true);
    await flush();
    h.lock.dispose();
    await flush();
    expect(h.requester.sentinels[0]?.releaseCalls).toBe(1);
    expect(h.removals()).toBe(1);
  });

  test('nothing is requested while the page is hidden', async () => {
    const h = harness();
    h.setVisible(false);
    h.lock.setActive(true);
    await flush();
    expect(h.requester.requested).toEqual([]);
    h.setVisible(true);
    h.fireVisibility();
    await flush();
    expect(h.requester.requested).toEqual(['screen']);
  });
});
