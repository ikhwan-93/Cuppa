import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { describe, expect, test } from 'vitest';
import {
  createSessionSnapshot,
  displayedSeconds,
  initialTimerState,
  reduceTimer,
  restoreSessionSnapshot,
  timerBoundaries,
  type TimerContext,
  type TimerState,
} from '@/core/timer';
import type { Recipe } from '@/core/model';

const fixture = JSON.parse(
  readFileSync(fileURLToPath(new URL('../../../shared/fixtures/timer.json', import.meta.url)), 'utf8'),
) as {
  pourOver: TimerContext;
  espresso: TimerContext;
  boundary: {
    boundariesMs: number[];
    durationMs: number;
    finishIndex: number;
    before: { nowMonoMs: number; crossed: boolean };
    at: { nowMonoMs: number; crossed: boolean };
  };
};

const pourOver = fixture.pourOver;
const espresso = fixture.espresso;

function started(ctx: TimerContext = pourOver, startMonoMs = 1000, sessionId = 'session-1'): TimerState {
  return reduceTimer(initialTimerState(), { type: 'start', sessionId, nowMonoMs: startMonoMs }, ctx).state;
}

describe('timer state machine', () => {
  test('starts idle with the first stage previewed', () => {
    const state = initialTimerState();
    expect(state.status).toBe('idle');
    expect(state.stageIndex).toBe(0);
    expect(state.elapsedMs).toBe(0);
    expect(state.lastCueIndex).toBe(0);
  });

  test('start captures the monotonic anchor and emits no cue', () => {
    const result = reduceTimer(initialTimerState(), { type: 'start', sessionId: 's1', nowMonoMs: 5000 }, pourOver);
    expect(result.state.status).toBe('running');
    expect(result.state.startMonoMs).toBe(5000);
    expect(result.state.sessionId).toBe('s1');
    expect(result.cues).toEqual([]);
  });

  test('start is ignored when a session is already active', () => {
    const running = started();
    const result = reduceTimer(running, { type: 'start', sessionId: 's2', nowMonoMs: 9000 }, pourOver);
    expect(result.state.sessionId).toBe('session-1');
    expect(result.state.status).toBe('running');
  });

  test('running elapsed derives from the anchor, not from tick count', () => {
    const running = started(pourOver, 1000);
    const a = reduceTimer(running, { type: 'tick', nowMonoMs: 1000 + 1000 }, pourOver).state;
    const b = reduceTimer(a, { type: 'tick', nowMonoMs: 1000 + 30_000 }, pourOver).state;
    expect(a.elapsedMs).toBe(1000);
    expect(b.elapsedMs).toBe(30_000);
  });

  test('pause materializes elapsed and freezes advancement', () => {
    const running = started(pourOver, 1000);
    const paused = reduceTimer(running, { type: 'pause', nowMonoMs: 1000 + 20_000 }, pourOver).state;
    expect(paused.status).toBe('paused');
    expect(paused.elapsedMs).toBe(20_000);
    expect(paused.startMonoMs).toBeNull();

    const ticked = reduceTimer(paused, { type: 'tick', nowMonoMs: 1000 + 500_000 }, pourOver);
    expect(ticked.state.elapsedMs).toBe(20_000);
    expect(ticked.cues).toEqual([]);
  });

  test('resume continues from the materialized elapsed', () => {
    const running = started(pourOver, 1000);
    const paused = reduceTimer(running, { type: 'pause', nowMonoMs: 21_000 }, pourOver).state;
    const resumed = reduceTimer(paused, { type: 'resume', nowMonoMs: 60_000 }, pourOver);
    expect(resumed.state.status).toBe('running');
    expect(resumed.state.elapsedMs).toBe(20_000);
    const ticked = reduceTimer(resumed.state, { type: 'tick', nowMonoMs: 65_000 }, pourOver).state;
    expect(ticked.elapsedMs).toBe(25_000);
  });

  test('resume marks already crossed boundaries handled without catch-up cues', () => {
    const running = started(pourOver, 0);
    const paused = reduceTimer(running, { type: 'pause', nowMonoMs: 80_000 }, pourOver).state;
    const resumed = reduceTimer(paused, { type: 'resume', nowMonoMs: 90_000 }, pourOver);
    expect(resumed.cues).toEqual([]);
    expect(resumed.state.lastCueIndex).toBe(2);
  });

  test('automatic finish happens once at duration', () => {
    const running = started(pourOver, 0);
    const first = reduceTimer(running, { type: 'tick', nowMonoMs: pourOver.durationMs }, pourOver);
    expect(first.state.status).toBe('finished');
    expect(first.cues).toEqual([{ kind: 'finish', boundaryIndex: pourOver.finishIndex }]);

    const second = reduceTimer(first.state, { type: 'tick', nowMonoMs: pourOver.durationMs + 10_000 }, pourOver);
    expect(second.cues).toEqual([]);
    expect(second.state.status).toBe('finished');
  });

  test('elapsed is capped at duration', () => {
    const running = started(pourOver, 0);
    const late = reduceTimer(running, { type: 'tick', nowMonoMs: pourOver.durationMs * 3 }, pourOver).state;
    expect(late.elapsedMs).toBe(pourOver.durationMs);
  });

  test('pause after the duration has passed finishes instead of pausing', () => {
    const running = started(pourOver, 0);
    const result = reduceTimer(running, { type: 'pause', nowMonoMs: pourOver.durationMs + 5 }, pourOver);
    expect(result.state.status).toBe('finished');
    expect(result.cues).toEqual([]);
  });

  test('early finish keeps elapsed and emits no cue', () => {
    const running = started(pourOver, 0);
    const result = reduceTimer(running, { type: 'finishEarly', nowMonoMs: 12_000 }, pourOver);
    expect(result.state.status).toBe('finished');
    expect(result.state.elapsedMs).toBe(12_000);
    expect(result.cues).toEqual([]);
  });

  test('early finish works from paused', () => {
    const running = started(pourOver, 0);
    const paused = reduceTimer(running, { type: 'pause', nowMonoMs: 12_000 }, pourOver).state;
    const result = reduceTimer(paused, { type: 'finishEarly', nowMonoMs: 99_000 }, pourOver);
    expect(result.state.status).toBe('finished');
    expect(result.state.elapsedMs).toBe(12_000);
  });

  test('reset returns to idle from every non-idle state and is idempotent', () => {
    const running = started(pourOver, 0);
    const paused = reduceTimer(running, { type: 'pause', nowMonoMs: 5000 }, pourOver).state;
    const finished = reduceTimer(running, { type: 'finishEarly', nowMonoMs: 5000 }, pourOver).state;

    for (const state of [running, paused, finished]) {
      const reset = reduceTimer(state, { type: 'reset' }, pourOver).state;
      expect(reset).toEqual(initialTimerState());
    }

    const twice = reduceTimer(initialTimerState(), { type: 'reset' }, pourOver).state;
    expect(twice).toEqual(initialTimerState());
  });

  test('stage index follows the latest boundary at or before elapsed', () => {
    const running = started(pourOver, 0);
    expect(reduceTimer(running, { type: 'tick', nowMonoMs: 44_999 }, pourOver).state.stageIndex).toBe(0);
    expect(reduceTimer(running, { type: 'tick', nowMonoMs: 45_000 }, pourOver).state.stageIndex).toBe(1);
    expect(reduceTimer(running, { type: 'tick', nowMonoMs: 75_000 }, pourOver).state.stageIndex).toBe(2);
    expect(reduceTimer(running, { type: 'tick', nowMonoMs: 105_000 }, pourOver).state.stageIndex).toBe(3);
  });
});

describe('cue delivery', () => {
  const ctx: TimerContext = {
    boundariesMs: fixture.boundary.boundariesMs,
    durationMs: fixture.boundary.durationMs,
    finishIndex: fixture.boundary.finishIndex,
  };

  test('a cue does not fire one millisecond early', () => {
    const running = started(ctx, 0);
    const before = reduceTimer(running, { type: 'tick', nowMonoMs: fixture.boundary.before.nowMonoMs }, ctx);
    expect(before.cues).toEqual([]);
    expect(before.state.stageIndex).toBe(0);
  });

  test('a cue fires on the exact boundary', () => {
    const running = started(ctx, 0);
    const at = reduceTimer(running, { type: 'tick', nowMonoMs: fixture.boundary.at.nowMonoMs }, ctx);
    expect(at.cues).toEqual([{ kind: 'stage', boundaryIndex: 1 }]);
  });

  test('a duplicate tick at the same instant is idempotent', () => {
    const running = started(ctx, 0);
    const first = reduceTimer(running, { type: 'tick', nowMonoMs: 45_000 }, ctx);
    const second = reduceTimer(first.state, { type: 'tick', nowMonoMs: 45_000 }, ctx);
    expect(second.cues).toEqual([]);
    expect(second.state).toEqual(first.state);
  });

  test('a late wake crossing several boundaries plays only the latest cue', () => {
    const running = started(pourOver, 0);
    const result = reduceTimer(running, { type: 'tick', nowMonoMs: 120_000 }, pourOver);
    expect(result.cues).toEqual([{ kind: 'stage', boundaryIndex: 3 }]);
    expect(result.state.lastCueIndex).toBe(3);
  });

  test('a late wake that also finishes plays only the finish cue', () => {
    const running = started(pourOver, 0);
    const result = reduceTimer(running, { type: 'tick', nowMonoMs: pourOver.durationMs + 1 }, pourOver);
    expect(result.cues).toEqual([{ kind: 'finish', boundaryIndex: pourOver.finishIndex }]);
  });

  test('ticks while paused never deliver cues', () => {
    const running = started(pourOver, 0);
    const paused = reduceTimer(running, { type: 'pause', nowMonoMs: 46_000 }, pourOver).state;
    const result = reduceTimer(paused, { type: 'tick', nowMonoMs: 200_000 }, pourOver);
    expect(result.cues).toEqual([]);
    expect(result.state.elapsedMs).toBe(46_000);
  });

  test('espresso finishes at the shot target with finish index 1', () => {
    const running = started(espresso, 0);
    const result = reduceTimer(running, { type: 'tick', nowMonoMs: espresso.durationMs }, espresso);
    expect(result.cues).toEqual([{ kind: 'finish', boundaryIndex: 1 }]);
  });
});

describe('displayed seconds', () => {
  test('floors milliseconds to whole seconds', () => {
    expect(displayedSeconds(0)).toBe(0);
    expect(displayedSeconds(999)).toBe(0);
    expect(displayedSeconds(1000)).toBe(1);
    expect(displayedSeconds(44_999)).toBe(44);
  });
});

describe('timerBoundaries', () => {
  const seed = JSON.parse(
    readFileSync(fileURLToPath(new URL('../../../shared/recipes.json', import.meta.url)), 'utf8'),
  ) as { recipes: Recipe[] };

  test('pour-over boundaries come from stage times', () => {
    const recipe = seed.recipes.find((r) => r.id === 'kasuya-4-6');
    if (!recipe || recipe.category !== 'pour-over') throw new Error('missing fixture recipe');
    const ctx = timerBoundaries(recipe);
    expect(ctx.durationMs).toBe(210_000);
    expect(ctx.boundariesMs).toEqual([0, 45_000, 90_000, 135_000, 165_000]);
    expect(ctx.finishIndex).toBe(5);
  });

  test('espresso has a single extraction boundary and finish index 1', () => {
    const recipe = seed.recipes.find((r) => r.id === 'latte');
    if (!recipe || recipe.category !== 'espresso') throw new Error('missing fixture recipe');
    const ctx = timerBoundaries(recipe);
    expect(ctx.durationMs).toBe(28_000);
    expect(ctx.boundariesMs).toEqual([0]);
    expect(ctx.finishIndex).toBe(1);
  });
});

describe('session snapshots', () => {
  const recipe: Recipe = {
    id: 'custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192',
    title: 'Snapshot recipe',
    summary: 'Frozen for the session.',
    category: 'espresso',
    temperature: 'hot',
    doseGrams: 18,
    method: { yieldGrams: 36, waterTempCelsius: 93, shotTargetSeconds: 28 },
    preparation: ['Prepare.'],
    assembly: ['Serve.'],
  };

  const timeOriginEpochMs = 1_700_000_000_000;

  test('a running snapshot restores from a trusted monotonic anchor', () => {
    const running = started(espresso, 10_000);
    const ticked = reduceTimer(running, { type: 'tick', nowMonoMs: 15_000 }, espresso).state;
    const snapshot = createSessionSnapshot({
      state: ticked,
      recipe,
      doseTenths: 195,
      nowMonoMs: 15_000,
      nowWallEpochMs: timeOriginEpochMs + 15_000,
      timeOriginEpochMs,
    });

    const restored = restoreSessionSnapshot(snapshot, espresso, {
      monoMs: 20_000,
      wallEpochMs: timeOriginEpochMs + 20_000,
      timeOriginEpochMs,
    });
    expect(restored.ok).toBe(true);
    if (!restored.ok) return;
    expect(restored.state.status).toBe('running');
    expect(restored.state.elapsedMs).toBe(10_000);
    expect(restored.cues).toEqual([]);
  });

  test('an untrusted anchor falls back to the wall clock', () => {
    const running = started(espresso, 10_000);
    const ticked = reduceTimer(running, { type: 'tick', nowMonoMs: 15_000 }, espresso).state;
    const snapshot = createSessionSnapshot({
      state: ticked,
      recipe,
      doseTenths: 195,
      nowMonoMs: 15_000,
      nowWallEpochMs: timeOriginEpochMs + 15_000,
      timeOriginEpochMs,
    });

    const restored = restoreSessionSnapshot(snapshot, espresso, {
      monoMs: 0,
      wallEpochMs: timeOriginEpochMs + 25_000,
      timeOriginEpochMs: timeOriginEpochMs + 999,
    });
    expect(restored.ok).toBe(true);
    if (!restored.ok) return;
    expect(restored.state.elapsedMs).toBe(15_000);
  });

  test('a wall clock that jumped backwards never produces negative elapsed', () => {
    const running = started(espresso, 10_000);
    const snapshot = createSessionSnapshot({
      state: running,
      recipe,
      doseTenths: 195,
      nowMonoMs: 10_000,
      nowWallEpochMs: timeOriginEpochMs + 10_000,
      timeOriginEpochMs,
    });
    const restored = restoreSessionSnapshot(snapshot, espresso, {
      monoMs: 0,
      wallEpochMs: timeOriginEpochMs,
      timeOriginEpochMs: timeOriginEpochMs + 5,
    });
    expect(restored.ok).toBe(true);
    if (!restored.ok) return;
    expect(restored.state.elapsedMs).toBe(0);
  });

  test('recovery caps at duration and snaps to finished without cues', () => {
    const running = started(espresso, 0);
    const snapshot = createSessionSnapshot({
      state: running,
      recipe,
      doseTenths: 195,
      nowMonoMs: 0,
      nowWallEpochMs: timeOriginEpochMs,
      timeOriginEpochMs,
    });
    const restored = restoreSessionSnapshot(snapshot, espresso, {
      monoMs: 0,
      wallEpochMs: timeOriginEpochMs + 10_000_000,
      timeOriginEpochMs: timeOriginEpochMs + 1,
    });
    expect(restored.ok).toBe(true);
    if (!restored.ok) return;
    expect(restored.state.status).toBe('finished');
    expect(restored.state.elapsedMs).toBe(espresso.durationMs);
    expect(restored.cues).toEqual([]);
  });

  test('a paused snapshot restores paused with no advancement', () => {
    const running = started(espresso, 0);
    const paused = reduceTimer(running, { type: 'pause', nowMonoMs: 9_000 }, espresso).state;
    const snapshot = createSessionSnapshot({
      state: paused,
      recipe,
      doseTenths: 195,
      nowMonoMs: 9_000,
      nowWallEpochMs: timeOriginEpochMs + 9_000,
      timeOriginEpochMs,
    });
    const restored = restoreSessionSnapshot(snapshot, espresso, {
      monoMs: 900_000,
      wallEpochMs: timeOriginEpochMs + 900_000,
      timeOriginEpochMs,
    });
    expect(restored.ok).toBe(true);
    if (!restored.ok) return;
    expect(restored.state.status).toBe('paused');
    expect(restored.state.elapsedMs).toBe(9_000);
  });

  test('an idle state has no snapshot', () => {
    const snapshot = createSessionSnapshot({
      state: initialTimerState(),
      recipe,
      doseTenths: 195,
      nowMonoMs: 0,
      nowWallEpochMs: timeOriginEpochMs,
      timeOriginEpochMs,
    });
    expect(snapshot).toBeNull();
  });

  test('invalid snapshots are discarded', () => {
    const cases: unknown[] = [
      null,
      'nope',
      { version: 2 },
      { version: 1, sessionId: 's', state: 'running' },
      {
        version: 1,
        sessionId: 's',
        state: 'idle',
        recipe,
        doseTenths: 195,
        elapsedMsAtSave: 0,
        savedWallEpochMs: 1,
        lastLogicalCueIndex: 0,
      },
      {
        version: 1,
        sessionId: 's',
        state: 'running',
        recipe,
        doseTenths: 19.5,
        elapsedMsAtSave: 0,
        savedWallEpochMs: 1,
        lastLogicalCueIndex: 0,
      },
    ];
    for (const candidate of cases) {
      const restored = restoreSessionSnapshot(candidate, espresso, {
        monoMs: 0,
        wallEpochMs: 0,
        timeOriginEpochMs: 0,
      });
      expect(restored.ok).toBe(false);
    }
  });
});
