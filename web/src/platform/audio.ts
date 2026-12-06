/**
 * Cue audio. One `AudioContext` is created and resumed only inside a user
 * gesture (`unlock`); cues are silent when disabled, hidden, suspended or
 * unsupported, and never throw.
 */

export type CueKind = 'stage' | 'finish';

export interface CuePlayerOptions {
  enabled: boolean;
  createContext?: () => AudioContext | null;
}

export interface CuePlayer {
  /** Call from Start, Resume or “Test sound” gestures. */
  unlock(): void;
  cue(kind: CueKind): void;
  cancel(): void;
  setEnabled(enabled: boolean): void;
}

const TONE_SECONDS = 0.09;
const GAP_SECONDS = 0.06;
const ATTACK_SECONDS = 0.005;
const PEAK_GAIN = 0.06;
const SILENCE = 0.0001;

function defaultCreateContext(): AudioContext | null {
  if (typeof window === 'undefined') return null;
  const Ctor = window.AudioContext ?? (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
  if (Ctor === undefined) return null;
  try {
    return new Ctor();
  } catch {
    return null;
  }
}

function scheduleTone(
  context: AudioContext,
  frequency: number,
  startAt: number,
  active: Set<AudioScheduledSourceNode>,
): void {
  const oscillator = context.createOscillator();
  oscillator.type = 'sine';
  oscillator.frequency.value = frequency;

  const gain = context.createGain();
  gain.gain.setValueAtTime(SILENCE, startAt);
  gain.gain.linearRampToValueAtTime(PEAK_GAIN, startAt + ATTACK_SECONDS);
  gain.gain.exponentialRampToValueAtTime(SILENCE, startAt + TONE_SECONDS);

  oscillator.connect(gain);
  gain.connect(context.destination);
  oscillator.start(startAt);
  oscillator.stop(startAt + TONE_SECONDS);

  active.add(oscillator);
  oscillator.onended = () => {
    active.delete(oscillator);
    try {
      oscillator.disconnect();
      gain.disconnect();
    } catch {
      /* already disconnected */
    }
  };
}

export function createCuePlayer(options: CuePlayerOptions): CuePlayer {
  let context: AudioContext | null = null;
  let enabled = options.enabled;
  const active = new Set<AudioScheduledSourceNode>();

  const ensureContext = (): AudioContext | null => {
    if (context !== null) return context;
    try {
      context = (options.createContext ?? defaultCreateContext)();
    } catch {
      context = null;
    }
    return context;
  };

  return {
    unlock(): void {
      const ctx = ensureContext();
      if (ctx === null) return;
      if (ctx.state === 'suspended') {
        try {
          void ctx.resume().catch(() => undefined);
        } catch {
          /* resume rejected synchronously */
        }
      }
    },

    cue(kind: CueKind): void {
      if (!enabled) return;
      if (typeof document !== 'undefined' && document.hidden) return;
      const ctx = context;
      if (ctx === null || ctx.state !== 'running') return;

      try {
        const start = ctx.currentTime;
        if (kind === 'stage') {
          scheduleTone(ctx, 660, start, active);
          return;
        }
        scheduleTone(ctx, 660, start, active);
        scheduleTone(ctx, 880, start + TONE_SECONDS + GAP_SECONDS, active);
      } catch {
        /* audio must never break the timer */
      }
    },

    cancel(): void {
      for (const node of active) {
        try {
          node.disconnect();
        } catch {
          /* already disconnected */
        }
      }
      active.clear();
    },

    setEnabled(next: boolean): void {
      enabled = next;
      if (!next) {
        for (const node of active) {
          try {
            node.disconnect();
          } catch {
            /* already disconnected */
          }
        }
        active.clear();
      }
    },
  };
}
