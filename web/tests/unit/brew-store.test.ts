import { describe, expect, test } from 'vitest';
import { createBrewStore, type AnnounceEvent, type BrewState } from '@/platform/brew-store';
import { SESSION_KEY, type KeyValueStore } from '@/platform/storage';
import type { LockManagerLike } from '@/platform/locks';
import type { Recipe } from '@/core/model';

class MemoryStore implements KeyValueStore {
  readonly values = new Map<string, string>();

  getItem(key: string): string | null {
    return this.values.get(key) ?? null;
  }

  setItem(key: string, value: string): void {
    this.values.set(key, value);
  }

  removeItem(key: string): void {
    this.values.delete(key);
  }
}

class FakeLockManager implements LockManagerLike {
  readonly held = new Set<string>();
  blocked = false;

  async request(
    name: string,
    options: { ifAvailable?: boolean; mode?: 'exclusive' | 'shared' },
    callback: (lock: { name: string } | null) => Promise<void> | void,
  ): Promise<void> {
    if (this.blocked || this.held.has(name)) {
      if (options.ifAvailable === true) {
        await callback(null);
        return;
      }
      throw new Error('lock held');
    }
    this.held.add(name);
    try {
      await callback({ name });
    } finally {
      this.held.delete(name);
    }
  }
}

const pourOver: Recipe = {
  id: 'custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192',
  title: 'Bench pour',
  summary: 'Two pours.',
  category: 'pour-over',
  temperature: 'hot',
  doseGrams: 20,
  method: {
    brewer: 'v60',
    hotWaterGrams: 300,
    waterTempCelsius: 94,
    grind: 'medium',
    durationSeconds: 120,
    stages: [
      { atSeconds: 0, kind: 'pour', label: 'Bloom', instruction: 'Wet the bed.', cumulativeWaterGrams: 60 },
      { atSeconds: 45, kind: 'pour', label: 'Main pour', instruction: 'Pour.', cumulativeWaterGrams: 300 },
    ],
  },
  preparation: ['Prepare.'],
  assembly: ['Serve.'],
};

function makeBrew(overrides: { locks?: FakeLockManager | null; store?: MemoryStore | null } = {}) {
  const memory: MemoryStore = overrides.store ?? new MemoryStore();
  const locks: FakeLockManager = overrides.locks ?? new FakeLockManager();
  const storeForDeps: KeyValueStore | null = overrides.store === undefined ? memory : overrides.store;
  const locksForDeps: LockManagerLike | null = overrides.locks === undefined ? locks : overrides.locks;
  const cues: string[] = [];
  const cancels: string[] = [];
  const announcements: AnnounceEvent[] = [];
  let mono = 1000;
  let wall = 1_700_000_000_000;

  const brew = createBrewStore({
    store: storeForDeps,
    locks: locksForDeps,
    clock: {
      monoNow: () => mono,
      wallNow: () => wall,
      timeOriginEpochMs: () => 1_700_000_000_000,
    },
    audio: {
      cue: (kind) => cues.push(kind),
      cancel: () => cancels.push('cancel'),
    },
    announce: (event) => announcements.push(event),
    newSessionId: () => 'session-1',
  });

  return {
    brew,
    memory,
    locks,
    cues,
    cancels,
    announcements,
    advance: (ms: number) => {
      mono += ms;
      wall += ms;
    },
    state: (): BrewState => brew.getState(),
  };
}

describe('brew store lifecycle', () => {
  test('prepare enters a ready state without persisting an idle session', async () => {
    const { brew, memory, state } = makeBrew();
    const result = await brew.prepare(pourOver, 200);
    expect(result.status).toBe('ready');
    expect(state().phase).toBe('ready');
    expect(state().ownership).toBe('owner');
    expect(state().scaled?.hotWaterTenths).toBe(3000);
    expect(memory.values.get(SESSION_KEY)).toBeUndefined();
  });

  test('prepare refuses a dose that collapses the schedule', async () => {
    const { brew } = makeBrew();
    const tiny: Recipe = {
      id: 'custom-6d2b1f77-8c4a-4b2e-9f3d-1a2b3c4d5e6f',
      title: 'Collapse fixture',
      summary: 'A large dose with a tiny finishing increment.',
      category: 'pour-over',
      temperature: 'hot',
      doseGrams: 100,
      method: {
        brewer: 'v60',
        hotWaterGrams: 200,
        waterTempCelsius: 94,
        grind: 'medium',
        durationSeconds: 120,
        stages: [
          { atSeconds: 0, kind: 'pour', label: 'Main', instruction: 'Pour.', cumulativeWaterGrams: 199.9 },
          { atSeconds: 60, kind: 'pour', label: 'Finish', instruction: 'Top up.', cumulativeWaterGrams: 200 },
        ],
      },
      preparation: ['Prepare.'],
      assembly: ['Serve.'],
    };
    const result = await brew.prepare(tiny, 50);
    expect(result.status).toBe('too_small');
  });

  test('start writes a running snapshot and freezes the scaled results', async () => {
    const { brew, memory, state } = makeBrew();
    await brew.prepare(pourOver, 200);
    await brew.start();
    expect(state().phase).toBe('running');
    const raw = memory.values.get(SESSION_KEY);
    expect(raw).toBeDefined();
    const snapshot = JSON.parse(raw ?? '{}');
    expect(snapshot.state).toBe('running');
    expect(snapshot.doseTenths).toBe(200);
    expect(snapshot.recipe.id).toBe(pourOver.id);
  });

  test('start is refused without a prepared session', async () => {
    const { brew } = makeBrew();
    await brew.start();
    expect(brew.getState().phase).toBe('empty');
  });

  test('ticks advance the clock and deliver a cue once per boundary', async () => {
    const { brew, cues, announcements, advance } = makeBrew();
    await brew.prepare(pourOver, 200);
    await brew.start();

    advance(44_999);
    brew.tick();
    expect(cues).toEqual([]);

    advance(1);
    brew.tick();
    expect(cues).toEqual(['stage']);
    expect(announcements.some((event) => event.kind === 'stage' && event.label === 'Main pour')).toBe(true);

    advance(1);
    brew.tick();
    expect(cues).toEqual(['stage']);
  });

  test('a late tick crossing several boundaries delivers only the latest cue', async () => {
    const { brew, cues, advance } = makeBrew();
    await brew.prepare(pourOver, 200);
    await brew.start();
    advance(125_000);
    brew.tick();
    expect(cues).toEqual(['finish']);
  });

  test('pause persists a paused snapshot and freezes advancement', async () => {
    const { brew, memory, state, advance } = makeBrew();
    await brew.prepare(pourOver, 200);
    await brew.start();
    advance(10_000);
    brew.tick();
    brew.pause();

    expect(state().phase).toBe('paused');
    expect(JSON.parse(memory.values.get(SESSION_KEY) ?? '{}').state).toBe('paused');

    advance(100_000);
    brew.tick();
    expect(state().timer.elapsedMs).toBe(10_000);
  });

  test('resume continues and persists a running snapshot', async () => {
    const { brew, memory, state, advance } = makeBrew();
    await brew.prepare(pourOver, 200);
    await brew.start();
    advance(10_000);
    brew.tick();
    brew.pause();
    brew.resume();

    expect(state().phase).toBe('running');
    expect(JSON.parse(memory.values.get(SESSION_KEY) ?? '{}').state).toBe('running');

    advance(5_000);
    brew.tick();
    expect(state().timer.elapsedMs).toBe(15_000);
  });

  test('automatic finish keeps the snapshot and delivers one finish cue', async () => {
    const { brew, memory, cues, state, advance } = makeBrew();
    await brew.prepare(pourOver, 200);
    await brew.start();
    advance(120_000);
    brew.tick();

    expect(state().phase).toBe('finished');
    expect(cues).toEqual(['finish']);
    expect(JSON.parse(memory.values.get(SESSION_KEY) ?? '{}').state).toBe('finished');

    advance(10_000);
    brew.tick();
    expect(cues).toEqual(['finish']);
  });

  test('finishing early persists a finished snapshot without a cue', async () => {
    const { brew, memory, cues, state, advance } = makeBrew();
    await brew.prepare(pourOver, 200);
    await brew.start();
    advance(5_000);
    brew.tick();
    brew.finishEarly();

    expect(state().phase).toBe('finished');
    expect(cues).toEqual([]);
    expect(JSON.parse(memory.values.get(SESSION_KEY) ?? '{}').state).toBe('finished');
  });

  test('reset clears the snapshot, releases ownership and empties the screen', async () => {
    const { brew, memory, locks, state } = makeBrew();
    await brew.prepare(pourOver, 200);
    await brew.start();
    brew.reset();
    await new Promise((resolve) => setTimeout(resolve, 0));

    expect(state().phase).toBe('empty');
    expect(memory.values.get(SESSION_KEY)).toBeUndefined();
    expect(locks.held.has('cuppa.brew.owner')).toBe(false);
  });

  test('start over returns to ready for the same frozen recipe', async () => {
    const { brew, state } = makeBrew();
    await brew.prepare(pourOver, 200);
    await brew.start();
    brew.finishEarly();
    brew.startOver();

    expect(state().phase).toBe('ready');
    expect(state().recipe?.id).toBe(pourOver.id);
    expect(state().timer.status).toBe('idle');
  });

  test('the display only updates when seconds, stage or state change', async () => {
    const { brew, advance } = makeBrew();
    await brew.prepare(pourOver, 200);
    await brew.start();

    advance(100);
    brew.tick();
    const first = brew.getState();
    advance(100);
    brew.tick();
    expect(brew.getState()).toBe(first);
  });

  test('saveSnapshot persists the current state on a visibility change', async () => {
    const { brew, memory, advance } = makeBrew();
    await brew.prepare(pourOver, 200);
    await brew.start();
    advance(7_000);
    brew.tick();
    brew.saveSnapshot();

    const snapshot = JSON.parse(memory.values.get(SESSION_KEY) ?? '{}');
    expect(snapshot.elapsedMsAtSave).toBe(7000);
    expect(snapshot.runningAnchorMonotonicMs).toBeDefined();
  });
});

describe('brew store recovery', () => {
  test('a committed snapshot restores as owner without catch-up cues', async () => {
    const first = makeBrew();
    await first.brew.prepare(pourOver, 200);
    await first.brew.start();
    first.advance(46_000);
    first.brew.tick();
    first.brew.saveSnapshot();

    const second = makeBrew({ store: first.memory });
    await second.brew.restore();

    expect(second.state().phase).toBe('running');
    expect(second.state().ownership).toBe('owner');
    expect(second.cues).toEqual([]);
    expect(second.state().timer.elapsedMs).toBe(46_000);
  });

  test('a second tab observes read-only while the owner holds the lock', async () => {
    const first = makeBrew();
    await first.brew.prepare(pourOver, 200);
    await first.brew.start();

    const second = makeBrew({ store: first.memory, locks: first.locks });
    await second.brew.restore();

    expect(second.state().ownership).toBe('observer');
    const before = second.state();
    await second.brew.start();
    expect(second.state()).toBe(before);
  });

  test('prepare with an active session in another tab reports a conflict', async () => {
    const first = makeBrew();
    await first.brew.prepare(pourOver, 200);
    await first.brew.start();

    const second = makeBrew({ store: first.memory, locks: first.locks });
    const result = await second.brew.prepare(pourOver, 200);
    expect(result.status).toBe('observe');
    expect(second.state().conflict).toBe('active_session');
  });

  test('an invalid snapshot is discarded and the screen stays empty', async () => {
    const memory = new MemoryStore();
    memory.values.set(SESSION_KEY, JSON.stringify({ version: 2 }));
    const { brew, state } = makeBrew({ store: memory });
    await brew.restore();

    expect(state().phase).toBe('empty');
    expect(memory.values.get(SESSION_KEY)).toBeUndefined();
  });

  test('without Web Locks the timer stays local and persists nothing', async () => {
    const { brew, memory, state } = makeBrew({ locks: null });
    const result = await brew.prepare(pourOver, 200);
    expect(result.status).toBe('ready');
    expect(state().locksUnsupported).toBe(true);

    await brew.start();
    expect(state().phase).toBe('running');
    expect(memory.values.get(SESSION_KEY)).toBeUndefined();
  });

  test('an external storage event updates an observing tab', async () => {
    const first = makeBrew();
    await first.brew.prepare(pourOver, 200);
    await first.brew.start();

    const second = makeBrew({ store: first.memory, locks: first.locks });
    await second.brew.restore();
    expect(second.state().phase).toBe('running');

    first.brew.pause();
    second.brew.handleStorageEvent();
    expect(second.state().phase).toBe('paused');
  });
});
