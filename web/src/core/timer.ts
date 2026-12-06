import type { Recipe } from './model';

export type TimerStatus = 'idle' | 'running' | 'paused' | 'finished';

export interface TimerState {
  status: TimerStatus;
  sessionId: string | null;
  /** Elapsed materialized before the current running segment. */
  accumulatedMs: number;
  /** Monotonic anchor captured at the last start/resume. */
  startMonoMs: number | null;
  /** Materialized elapsed, used for display when not running. */
  elapsedMs: number;
  /** Index of the current stage; idle previews the first stage. */
  stageIndex: number;
  /** Highest boundary index already handled; cues are evaluated once. */
  lastCueIndex: number;
}

export interface TimerContext {
  durationMs: number;
  /** Stage start times in milliseconds, ascending. */
  boundariesMs: readonly number[];
  /** Boundary index that represents completion. */
  finishIndex: number;
}

export interface CueEvent {
  kind: 'stage' | 'finish';
  boundaryIndex: number;
}

export type TimerAction =
  | { type: 'start'; sessionId: string; nowMonoMs: number }
  | { type: 'pause'; nowMonoMs: number }
  | { type: 'resume'; nowMonoMs: number }
  | { type: 'tick'; nowMonoMs: number }
  | { type: 'finishEarly'; nowMonoMs: number }
  | { type: 'reset' };

export interface ReduceResult {
  state: TimerState;
  cues: CueEvent[];
}

export function initialTimerState(): TimerState {
  return {
    status: 'idle',
    sessionId: null,
    accumulatedMs: 0,
    startMonoMs: null,
    elapsedMs: 0,
    stageIndex: 0,
    lastCueIndex: 0,
  };
}

/** Elapsed seconds are the floor of elapsed milliseconds. */
export function displayedSeconds(elapsedMs: number): number {
  return Math.max(0, Math.floor(elapsedMs / 1000));
}

export function timerBoundaries(recipe: Recipe): TimerContext {
  if (recipe.category === 'pour-over') {
    const method = recipe.method;
    return {
      durationMs: method.durationSeconds * 1000,
      boundariesMs: method.stages.map((stage) => stage.atSeconds * 1000),
      finishIndex: method.stages.length,
    };
  }
  return {
    durationMs: recipe.method.shotTargetSeconds * 1000,
    boundariesMs: [0],
    finishIndex: 1,
  };
}

function materialize(state: TimerState, nowMonoMs: number, context: TimerContext): TimerState {
  if (state.status !== 'running' || state.startMonoMs === null) return state;
  const delta = Math.max(0, nowMonoMs - state.startMonoMs);
  const elapsedMs = Math.min(context.durationMs, state.accumulatedMs + delta);
  return { ...state, elapsedMs };
}

function currentBoundaryIndex(elapsedMs: number, context: TimerContext): number {
  if (elapsedMs >= context.durationMs) return context.finishIndex;
  let index = 0;
  for (let i = 0; i < context.boundariesMs.length; i += 1) {
    const boundary = context.boundariesMs[i];
    if (boundary !== undefined && boundary <= elapsedMs) index = i;
  }
  return Math.min(index, context.finishIndex);
}

function stageIndexFor(boundaryIndex: number, context: TimerContext): number {
  return Math.min(boundaryIndex, Math.max(0, context.boundariesMs.length - 1));
}

function advance(state: TimerState, nowMonoMs: number, context: TimerContext, deliver: boolean): ReduceResult {
  const materialized = materialize(state, nowMonoMs, context);
  if (materialized.status !== 'running') {
    return { state: materialized, cues: [] };
  }

  const boundaryIndex = currentBoundaryIndex(materialized.elapsedMs, context);
  const finished = materialized.elapsedMs >= context.durationMs;
  const crossed = boundaryIndex > materialized.lastCueIndex;

  const next: TimerState = {
    ...materialized,
    stageIndex: stageIndexFor(boundaryIndex, context),
    lastCueIndex: Math.max(materialized.lastCueIndex, boundaryIndex),
    status: finished ? 'finished' : materialized.status,
    startMonoMs: finished ? null : materialized.startMonoMs,
    accumulatedMs: finished ? materialized.elapsedMs : materialized.accumulatedMs,
  };

  if (!deliver || !crossed) return { state: next, cues: [] };
  return {
    state: next,
    cues: [
      {
        kind: boundaryIndex >= context.finishIndex ? 'finish' : 'stage',
        boundaryIndex,
      },
    ],
  };
}

/**
 * Pure timer reducer. Reconciliation always runs before an action is handled;
 * `tick` is the only action that may deliver a cue, and it delivers at most the
 * latest newly crossed boundary.
 */
export function reduceTimer(state: TimerState, action: TimerAction, context: TimerContext): ReduceResult {
  switch (action.type) {
    case 'start': {
      if (state.status !== 'idle') return { state, cues: [] };
      return {
        state: {
          status: 'running',
          sessionId: action.sessionId,
          accumulatedMs: 0,
          startMonoMs: action.nowMonoMs,
          elapsedMs: 0,
          stageIndex: 0,
          lastCueIndex: 0,
        },
        cues: [],
      };
    }
    case 'tick': {
      return advance(state, action.nowMonoMs, context, true);
    }
    case 'pause': {
      const reconciled = advance(state, action.nowMonoMs, context, false).state;
      if (reconciled.status !== 'running') return { state: reconciled, cues: [] };
      return {
        state: {
          ...reconciled,
          status: 'paused',
          accumulatedMs: reconciled.elapsedMs,
          startMonoMs: null,
        },
        cues: [],
      };
    }
    case 'resume': {
      if (state.status !== 'paused') return { state, cues: [] };
      const resumed: TimerState = {
        ...state,
        status: 'running',
        startMonoMs: action.nowMonoMs,
        accumulatedMs: state.elapsedMs,
      };
      return advance(resumed, action.nowMonoMs, context, false);
    }
    case 'finishEarly': {
      const reconciled = advance(state, action.nowMonoMs, context, false).state;
      if (reconciled.status === 'idle') return { state: reconciled, cues: [] };
      return {
        state: {
          ...reconciled,
          status: 'finished',
          startMonoMs: null,
          accumulatedMs: reconciled.elapsedMs,
        },
        cues: [],
      };
    }
    case 'reset': {
      return { state: initialTimerState(), cues: [] };
    }
  }
}

/** Silent reconciliation for visibility changes and background restores. */
export function reconcileTimer(state: TimerState, nowMonoMs: number, context: TimerContext): ReduceResult {
  return advance(state, nowMonoMs, context, false);
}

export interface SessionSnapshot {
  version: 1;
  sessionId: string;
  state: 'running' | 'paused' | 'finished';
  recipe: Recipe;
  doseTenths: number;
  elapsedMsAtSave: number;
  savedWallEpochMs: number;
  runningAnchorMonotonicMs?: number;
  anchorContext?: { platform: 'web'; timeOriginEpochMs: number };
  lastLogicalCueIndex: number;
}

export interface CreateSnapshotInput {
  state: TimerState;
  recipe: Recipe;
  doseTenths: number;
  nowMonoMs: number;
  nowWallEpochMs: number;
  timeOriginEpochMs: number;
}

/** Idle sessions are never persisted. */
export function createSessionSnapshot(input: CreateSnapshotInput): SessionSnapshot | null {
  const { state } = input;
  if (state.status === 'idle' || state.sessionId === null) return null;

  const snapshot: SessionSnapshot = {
    version: 1,
    sessionId: state.sessionId,
    state: state.status,
    recipe: input.recipe,
    doseTenths: input.doseTenths,
    elapsedMsAtSave: state.elapsedMs,
    savedWallEpochMs: input.nowWallEpochMs,
    lastLogicalCueIndex: state.lastCueIndex,
  };

  if (state.status === 'running') {
    // The anchor is the monotonic reading at save time, so recovery adds only
    // the time that passed while the app was closed.
    snapshot.runningAnchorMonotonicMs = input.nowMonoMs;
    snapshot.anchorContext = { platform: 'web', timeOriginEpochMs: input.timeOriginEpochMs };
  }

  return snapshot;
}

export function isSessionSnapshot(value: unknown): value is SessionSnapshot {
  return isSnapshot(value);
}

export type RestoreResult =
  | { ok: true; state: TimerState; cues: CueEvent[] }
  | { ok: false; reason: 'invalid' };

export interface RestoreClock {
  monoMs: number;
  wallEpochMs: number;
  timeOriginEpochMs: number;
}

function isSnapshot(value: unknown): value is SessionSnapshot {  if (typeof value !== 'object' || value === null) return false;
  const candidate = value as Record<string, unknown>;
  if (candidate.version !== 1) return false;
  if (typeof candidate.sessionId !== 'string' || candidate.sessionId.length === 0) return false;
  if (candidate.state !== 'running' && candidate.state !== 'paused' && candidate.state !== 'finished') return false;
  if (typeof candidate.recipe !== 'object' || candidate.recipe === null) return false;
  if (!Number.isInteger(candidate.doseTenths)) return false;
  if (typeof candidate.elapsedMsAtSave !== 'number' || !Number.isFinite(candidate.elapsedMsAtSave)) return false;
  if (candidate.elapsedMsAtSave < 0) return false;
  if (typeof candidate.savedWallEpochMs !== 'number' || !Number.isFinite(candidate.savedWallEpochMs)) return false;
  if (!Number.isInteger(candidate.lastLogicalCueIndex) || (candidate.lastLogicalCueIndex as number) < 0) return false;
  if (
    candidate.runningAnchorMonotonicMs !== undefined &&
    (typeof candidate.runningAnchorMonotonicMs !== 'number' ||
      !Number.isFinite(candidate.runningAnchorMonotonicMs))
  ) {
    return false;
  }
  return true;
}

/**
 * Restores a snapshot. Crossed boundaries are marked handled: recovery never
 * plays catch-up cues.
 */
export function restoreSessionSnapshot(
  snapshot: unknown,
  context: TimerContext,
  clock: RestoreClock,
): RestoreResult {
  if (!isSnapshot(snapshot)) return { ok: false, reason: 'invalid' };

  const anchorTrusted =
    snapshot.state === 'running' &&
    snapshot.runningAnchorMonotonicMs !== undefined &&
    snapshot.anchorContext?.platform === 'web' &&
    snapshot.anchorContext.timeOriginEpochMs === clock.timeOriginEpochMs;

  let elapsedMs = snapshot.elapsedMsAtSave;
  if (snapshot.state === 'running') {
    const delta = anchorTrusted
      ? Math.max(0, clock.monoMs - (snapshot.runningAnchorMonotonicMs ?? 0))
      : Math.max(0, clock.wallEpochMs - snapshot.savedWallEpochMs);
    elapsedMs = snapshot.elapsedMsAtSave + delta;
  }
  elapsedMs = Math.min(context.durationMs, Math.max(0, elapsedMs));

  const boundaryIndex = currentBoundaryIndex(elapsedMs, context);
  const finished = elapsedMs >= context.durationMs || snapshot.state === 'finished';

  const base: TimerState = {
    status: finished ? 'finished' : snapshot.state,
    sessionId: snapshot.sessionId,
    accumulatedMs: elapsedMs,
    startMonoMs: null,
    elapsedMs,
    stageIndex: stageIndexFor(boundaryIndex, context),
    lastCueIndex: Math.max(snapshot.lastLogicalCueIndex, boundaryIndex),
  };

  if (base.status === 'running') {
    return { ok: true, state: { ...base, startMonoMs: clock.monoMs }, cues: [] };
  }
  return { ok: true, state: base, cues: [] };
}
