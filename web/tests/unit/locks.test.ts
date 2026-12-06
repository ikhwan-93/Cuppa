import { describe, expect, test } from 'vitest';
import { acquireOwnership, withExclusiveLock, type LockManagerLike } from '@/platform/locks';

interface FakeLock {
  name: string;
}

class FakeLockManager implements LockManagerLike {
  readonly held = new Set<string>();
  readonly log: string[] = [];

  async request(
    name: string,
    options: { ifAvailable?: boolean; mode?: 'exclusive' | 'shared' },
    callback: (lock: FakeLock | null) => Promise<void> | void,
  ): Promise<void> {
    const available = !this.held.has(name);
    if (!available && options.ifAvailable === true) {
      this.log.push(`unavailable:${name}`);
      await callback(null);
      return;
    }
    if (!available) {
      throw new Error('lock held');
    }
    this.held.add(name);
    this.log.push(`acquire:${name}`);
    try {
      await callback({ name });
    } finally {
      this.held.delete(name);
      this.log.push(`release:${name}`);
    }
  }
}

describe('withExclusiveLock', () => {
  test('runs the callback while holding the lock', async () => {
    const manager = new FakeLockManager();
    const result = await withExclusiveLock('cuppa.library.write', async () => {
      expect(manager.held.has('cuppa.library.write')).toBe(true);
      return 42;
    }, manager);
    expect(result).toEqual({ ok: true, value: 42 });
    expect(manager.log).toEqual(['acquire:cuppa.library.write', 'release:cuppa.library.write']);
  });

  test('reports unsupported when Web Locks are missing', async () => {
    const result = await withExclusiveLock('cuppa.library.write', async () => 1, null);
    expect(result).toEqual({ ok: false, reason: 'unsupported' });
  });

  test('reports failure when the callback throws', async () => {
    const manager = new FakeLockManager();
    const result = await withExclusiveLock(
      'cuppa.library.write',
      async () => {
        throw new Error('boom');
      },
      manager,
    );
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.reason).toBe('failed');
  });
});

describe('acquireOwnership', () => {
  test('takes the lock when it is available and releases on demand', async () => {
    const manager = new FakeLockManager();
    const first = await acquireOwnership('cuppa.brew.owner', manager);
    expect(first.owned).toBe(true);

    const second = await acquireOwnership('cuppa.brew.owner', manager);
    expect(second.owned).toBe(false);

    first.release();
    await new Promise((resolve) => setTimeout(resolve, 0));
    const third = await acquireOwnership('cuppa.brew.owner', manager);
    expect(third.owned).toBe(true);
    third.release();
  });

  test('reports unsupported without Web Locks', async () => {
    const result = await acquireOwnership('cuppa.brew.owner', null);
    expect(result.owned).toBe(false);
    expect(result.unsupported).toBe(true);
  });
});
