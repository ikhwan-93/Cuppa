import { scaleRecipe, type ScaledRecipe } from '../core/scale';
import {
  createSessionSnapshot,
  initialTimerState,
  reconcileTimer,
  reduceTimer,
  restoreSessionSnapshot,
  timerBoundaries,
  type SessionSnapshot,
  type TimerContext,
  type TimerState,
} from '../core/timer';
import type { Recipe } from '../core/model';
import { BREW_OWNER_LOCK, acquireOwnership, type LockManagerLike, type OwnershipResult } from './locks';
import { clearSession, readSession, writeSession, type KeyValueStore } from './storage';
import type { Clock } from './clock';

export type BrewPhase = 'empty' | 'ready' | 'running' | 'paused' | 'finished';

export type AnnounceEvent =
  | { kind: 'stage'; label: string }
  | { kind: 'paused' }
  | { kind: 'resumed' }
  | { kind: 'finished' };

export interface BrewState {
  phase: BrewPhase;
  ownership: 'none' | 'owner' | 'observer';
  recipe: Recipe | null;
  doseTenths: number | null;
  scaled: ScaledRecipe | null;
  timer: TimerState;
  context: TimerContext | null;
  locksUnsupported: boolean;
  conflict: 'none' | 'active_session' | 'invalid_snapshot';
  restored: boolean;
}

export type PrepareResult =
  | { status: 'ready' }
  | { status: 'too_small' }
  | { status: 'observe' }
  | { status: 'conflict' }
  | { status: 'unavailable' };

export interface BrewStoreDeps {
  store: KeyValueStore | null;
  locks: LockManagerLike | null;
  clock: Clock;
  audio: { cue(kind: 'stage' | 'finish'): void; cancel(): void };
  announce(event: AnnounceEvent): void;
  newSessionId(): string;
}

export interface BrewStore {
  getState(): BrewState;
  subscribe(listener: () => void): () => void;
  prepare(recipe: Recipe, doseTenths: number): Promise<PrepareResult>;
  discardAndPrepare(recipe: Recipe, doseTenths: number): Promise<PrepareResult>;
  start(): Promise<void>;
  pause(): void;
  resume(): void;
  finishEarly(): void;
  reset(): void;
  startOver(): void;
  dismiss(): void;
  tick(nowMonoMs?: number): void;
  saveSnapshot(): void;
  restore(): Promise<void>;
  handleStorageEvent(): void;
  releaseOwnership(): void;
}

interface Internal {
  phase: BrewPhase;
  ownership: 'none' | 'owner' | 'observer';
  recipe: Recipe | null;
  doseTenths: number | null;
  scaled: ScaledRecipe | null;
  context: TimerContext | null;
  locksUnsupported: boolean;
  conflict: 'none' | 'active_session' | 'invalid_snapshot';
  restored: boolean;
}

function emptyInternal(): Internal {
  return {
    phase: 'empty',
    ownership: 'none',
    recipe: null,
    doseTenths: null,
    scaled: null,
    context: null,
    locksUnsupported: false,
    conflict: 'none',
    restored: false,
  };
}

function phaseFor(status: TimerState['status'], hasRecipe: boolean): BrewPhase {
  if (status === 'idle') return hasRecipe ? 'ready' : 'empty';
  return status;
}

function visibleKey(state: BrewState): string {
  const seconds = Math.max(0, Math.floor(state.timer.elapsedMs / 1000));
  return [
    state.phase,
    state.ownership,
    state.conflict,
    state.recipe?.id ?? '',
    state.doseTenths ?? '',
    state.timer.stageIndex,
    seconds,
  ].join('|');
}

export function createBrewStore(deps: BrewStoreDeps): BrewStore {
  const listeners = new Set<() => void>();
  let internal: Internal = emptyInternal();
  let timer: TimerState = initialTimerState();
  let ownership: OwnershipResult | null = null;
  let snapshot: BrewState = toState();

  function toState(): BrewState {
    return {
      phase: internal.phase,
      ownership: internal.ownership,
      recipe: internal.recipe,
      doseTenths: internal.doseTenths,
      scaled: internal.scaled,
      timer,
      context: internal.context,
      locksUnsupported: internal.locksUnsupported,
      conflict: internal.conflict,
      restored: internal.restored,
    };
  }

  function publish(force = false): void {
    const candidate = toState();
    if (!force && visibleKey(candidate) === visibleKey(snapshot)) return;
    snapshot = candidate;
    for (const listener of listeners) listener();
  }

  function persist(): void {
    if (deps.store === null) return;
    if (internal.ownership !== 'owner') return;
    if (internal.recipe === null || internal.doseTenths === null) return;

    const created = createSessionSnapshot({
      state: timer,
      recipe: internal.recipe,
      doseTenths: internal.doseTenths,
      nowMonoMs: deps.clock.monoNow(),
      nowWallEpochMs: deps.clock.wallNow(),
      timeOriginEpochMs: deps.clock.timeOriginEpochMs(),
    });

    if (created === null) {
      clearSession(deps.store);
      return;
    }
    writeSession(deps.store, created);
  }

  function adopt(candidate: SessionSnapshot, ownershipKind: 'owner' | 'observer'): boolean {
    let context: TimerContext;
    let scaled: ScaledRecipe;
    try {
      context = timerBoundaries(candidate.recipe);
      scaled = scaleRecipe(candidate.recipe, candidate.doseTenths);
    } catch {
      clearSession(deps.store);
      internal = { ...emptyInternal(), conflict: 'invalid_snapshot' };
      timer = initialTimerState();
      return false;
    }

    const restored = restoreSessionSnapshot(candidate, context, {
      monoMs: deps.clock.monoNow(),
      wallEpochMs: deps.clock.wallNow(),
      timeOriginEpochMs: deps.clock.timeOriginEpochMs(),
    });

    if (!restored.ok) {
      clearSession(deps.store);
      internal = { ...emptyInternal(), conflict: 'invalid_snapshot' };
      timer = initialTimerState();
      return false;
    }

    timer = restored.state;
    internal = {
      phase: phaseFor(timer.status, true),
      ownership: ownershipKind,
      recipe: candidate.recipe,
      doseTenths: candidate.doseTenths,
      scaled,
      context,
      locksUnsupported: false,
      conflict: 'none',
      restored: true,
    };
    return true;
  }

  function setReady(recipe: Recipe, doseTenths: number, scaled: ScaledRecipe, locksUnsupported: boolean): void {
    timer = initialTimerState();
    internal = {
      phase: 'ready',
      ownership: locksUnsupported ? 'none' : 'owner',
      recipe,
      doseTenths,
      scaled,
      context: timerBoundaries(recipe),
      locksUnsupported,
      conflict: 'none',
      restored: false,
    };
  }

  function release(): void {
    if (ownership !== null) {
      ownership.release();
      ownership = null;
    }
  }

  function announceStage(): void {
    const stage = internal.scaled?.stages?.[timer.stageIndex];
    if (stage !== undefined) deps.announce({ kind: 'stage', label: stage.label });
  }

  function canControl(): boolean {
    return internal.ownership !== 'observer';
  }

  return {
    getState: () => snapshot,

    subscribe(listener: () => void): () => void {
      listeners.add(listener);
      return () => {
        listeners.delete(listener);
      };
    },

    async prepare(recipe: Recipe, doseTenths: number): Promise<PrepareResult> {
      let scaled: ScaledRecipe;
      try {
        scaled = scaleRecipe(recipe, doseTenths);
      } catch {
        return { status: 'unavailable' };
      }
      if (scaled.tooSmall) return { status: 'too_small' };

      if (deps.locks === null) {
        setReady(recipe, doseTenths, scaled, true);
        publish(true);
        return { status: 'ready' };
      }

      const existing = readSession(deps.store);
      const result = await acquireOwnership(BREW_OWNER_LOCK, deps.locks);

      if (!result.owned) {
        if (existing.kind === 'ok' && adopt(existing.value, 'observer')) {
          internal.conflict = 'active_session';
          publish(true);
          return { status: 'observe' };
        }
        internal = { ...emptyInternal(), conflict: 'active_session' };
        timer = initialTimerState();
        publish(true);
        return { status: 'observe' };
      }

      ownership = result;
      if (existing.kind === 'ok') {
        adopt(existing.value, 'owner');
        publish(true);
        return { status: 'conflict' };
      }

      setReady(recipe, doseTenths, scaled, false);
      publish(true);
      return { status: 'ready' };
    },

    async discardAndPrepare(recipe: Recipe, doseTenths: number): Promise<PrepareResult> {
      let scaled: ScaledRecipe;
      try {
        scaled = scaleRecipe(recipe, doseTenths);
      } catch {
        return { status: 'unavailable' };
      }
      if (scaled.tooSmall) return { status: 'too_small' };

      if (deps.locks === null) {
        setReady(recipe, doseTenths, scaled, true);
        publish(true);
        return { status: 'ready' };
      }

      if (ownership === null || !ownership.owned) {
        const result = await acquireOwnership(BREW_OWNER_LOCK, deps.locks);
        if (!result.owned) {
          internal = { ...emptyInternal(), conflict: 'active_session' };
          timer = initialTimerState();
          publish(true);
          return { status: 'observe' };
        }
        ownership = result;
      }

      clearSession(deps.store);
      setReady(recipe, doseTenths, scaled, false);
      publish(true);
      return { status: 'ready' };
    },

    async start(): Promise<void> {
      if (internal.phase !== 'ready' || !canControl() || internal.context === null) return;
      timer = reduceTimer(
        timer,
        { type: 'start', sessionId: deps.newSessionId(), nowMonoMs: deps.clock.monoNow() },
        internal.context,
      ).state;
      internal = { ...internal, phase: 'running' };
      persist();
      announceStage();
      publish(true);
    },

    pause(): void {
      if (!canControl() || internal.context === null) return;
      if (internal.phase !== 'running') return;
      timer = reduceTimer(timer, { type: 'pause', nowMonoMs: deps.clock.monoNow() }, internal.context).state;
      internal = { ...internal, phase: phaseFor(timer.status, internal.recipe !== null) };
      deps.audio.cancel();
      deps.announce({ kind: 'paused' });
      persist();
      publish(true);
    },

    resume(): void {
      if (!canControl() || internal.context === null) return;
      if (internal.phase !== 'paused') return;
      timer = reduceTimer(timer, { type: 'resume', nowMonoMs: deps.clock.monoNow() }, internal.context).state;
      internal = { ...internal, phase: phaseFor(timer.status, internal.recipe !== null) };
      deps.announce({ kind: 'resumed' });
      persist();
      publish(true);
    },

    finishEarly(): void {
      if (!canControl() || internal.context === null) return;
      if (internal.phase !== 'running' && internal.phase !== 'paused') return;
      timer = reduceTimer(timer, { type: 'finishEarly', nowMonoMs: deps.clock.monoNow() }, internal.context).state;
      internal = { ...internal, phase: 'finished' };
      deps.audio.cancel();
      deps.announce({ kind: 'finished' });
      persist();
      release();
      publish(true);
    },

    reset(): void {
      timer = initialTimerState();
      internal = emptyInternal();
      clearSession(deps.store);
      release();
      publish(true);
    },

    startOver(): void {
      if (internal.phase !== 'finished' || internal.recipe === null) return;
      timer = initialTimerState();
      internal = { ...internal, phase: 'ready', restored: false };
      clearSession(deps.store);
      publish(true);
    },

    dismiss(): void {
      timer = initialTimerState();
      internal = emptyInternal();
      clearSession(deps.store);
      release();
      publish(true);
    },

    tick(nowMonoMs?: number): void {
      if (internal.context === null) return;
      if (internal.ownership === 'observer') return;
      if (timer.status !== 'running') return;

      const previousStatus = timer.status;
      const result = reduceTimer(
        timer,
        { type: 'tick', nowMonoMs: nowMonoMs ?? deps.clock.monoNow() },
        internal.context,
      );
      timer = result.state;

      for (const cue of result.cues) {
        deps.audio.cue(cue.kind);
        if (cue.kind === 'finish') {
          deps.announce({ kind: 'finished' });
        } else {
          announceStage();
        }
      }

      if (timer.status !== previousStatus) {
        internal = { ...internal, phase: phaseFor(timer.status, internal.recipe !== null) };
        persist();
        if (timer.status === 'finished') release();
        publish(true);
        return;
      }

      publish();
    },

    saveSnapshot(): void {
      if (internal.context === null) return;
      if (internal.ownership !== 'owner') return;
      if (timer.status === 'running') {
        timer = reconcileTimer(timer, deps.clock.monoNow(), internal.context).state;
      }
      persist();
      publish();
    },

    async restore(): Promise<void> {
      if (internal.phase !== 'empty') return;
      if (deps.store === null) {
        internal = { ...emptyInternal(), locksUnsupported: deps.locks === null };
        publish(true);
        return;
      }

      const existing = readSession(deps.store);
      if (existing.kind === 'empty') {
        publish(true);
        return;
      }
      if (existing.kind === 'corrupt') {
        clearSession(deps.store);
        internal = { ...emptyInternal(), conflict: 'invalid_snapshot' };
        publish(true);
        return;
      }
      if (existing.kind === 'unavailable') {
        internal = { ...emptyInternal(), locksUnsupported: deps.locks === null };
        publish(true);
        return;
      }

      if (deps.locks === null) {
        adopt(existing.value, 'observer');
        publish(true);
        return;
      }

      const result = await acquireOwnership(BREW_OWNER_LOCK, deps.locks);
      if (!result.owned) {
        adopt(existing.value, 'observer');
        publish(true);
        return;
      }

      ownership = result;
      if (!adopt(existing.value, 'owner')) {
        release();
      }
      publish(true);
    },

    handleStorageEvent(): void {
      if (internal.ownership !== 'observer') return;
      const existing = readSession(deps.store);
      if (existing.kind === 'ok') {
        adopt(existing.value, 'observer');
        publish(true);
        return;
      }
      if (existing.kind === 'empty' || existing.kind === 'corrupt') {
        timer = initialTimerState();
        internal = emptyInternal();
        publish(true);
      }
    },

    releaseOwnership(): void {
      release();
    },
  };
}
