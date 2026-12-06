import { describe, expect, test } from 'vitest';
import { createCuePlayer } from '@/platform/audio';

interface FakeNode {
  kind: 'oscillator' | 'gain';
  frequency?: { value: number };
  gain?: { value: number };
  connected: boolean;
  disconnected: boolean;
  startedAt: number | null;
  stoppedAt: number | null;
  connect(): void;
  disconnect(): void;
  start(when?: number): void;
  stop(when?: number): void;
}

class FakeAudioContext {
  currentTime = 10;
  state: 'suspended' | 'running' = 'running';
  readonly destination = { kind: 'destination' };
  readonly nodes: FakeNode[] = [];
  resumeRejects = false;
  resumeCalls = 0;

  createOscillator(): FakeNode & { type: string; frequency: { value: number } } {
    const node: FakeNode & { type: string; frequency: { value: number } } = {
      kind: 'oscillator',
      type: 'sine',
      frequency: { value: 0 },
      connected: false,
      disconnected: false,
      startedAt: null,
      stoppedAt: null,
      connect() {
        node.connected = true;
      },
      disconnect() {
        node.disconnected = true;
      },
      start(when = 0) {
        node.startedAt = when;
      },
      stop(when = 0) {
        node.stoppedAt = when;
      },
    };
    this.nodes.push(node);
    return node;
  }

  createGain(): FakeNode & { gain: { value: number; setValueAtTime(v: number, t: number): void; exponentialRampToValueAtTime(v: number, t: number): void; linearRampToValueAtTime(v: number, t: number): void } } {
    const gain = {
      value: 1,
      setValueAtTime(value: number) {
        gain.value = value;
      },
      exponentialRampToValueAtTime() {},
      linearRampToValueAtTime(value: number) {
        gain.value = value;
      },
    };
    const node: FakeNode & { gain: typeof gain } = {
      kind: 'gain',
      gain,
      connected: false,
      disconnected: false,
      startedAt: null,
      stoppedAt: null,
      connect() {
        node.connected = true;
      },
      disconnect() {
        node.disconnected = true;
      },
      start() {},
      stop() {},
    };
    this.nodes.push(node);
    return node;
  }

  resume(): Promise<void> {
    this.resumeCalls += 1;
    return this.resumeRejects ? Promise.reject(new Error('blocked')) : Promise.resolve();
  }
}

function player(context: FakeAudioContext | null, enabled = true) {
  const cues = createCuePlayer({
    enabled,
    createContext: () => (context as unknown as AudioContext | null) ?? null,
  });
  cues.unlock();
  return cues;
}

describe('createCuePlayer', () => {
  test('a stage cue plays one 660 Hz tone for 90 ms', () => {
    const context = new FakeAudioContext();
    const cues = player(context);
    cues.cue('stage');
    const oscillators = context.nodes.filter((node) => node.kind === 'oscillator');
    expect(oscillators).toHaveLength(1);
    expect(oscillators[0]?.frequency?.value).toBe(660);
    expect(oscillators[0]?.startedAt).toBe(10);
    expect(oscillators[0]?.stoppedAt).toBeCloseTo(10.09, 5);
  });

  test('a finish cue plays 660 Hz then 880 Hz with a 60 ms gap', () => {
    const context = new FakeAudioContext();
    const cues = player(context);
    cues.cue('finish');
    const oscillators = context.nodes.filter((node) => node.kind === 'oscillator');
    expect(oscillators.map((node) => node.frequency?.value)).toEqual([660, 880]);
    expect(oscillators[0]?.startedAt).toBe(10);
    expect(oscillators[0]?.stoppedAt).toBeCloseTo(10.09, 5);
    expect(oscillators[1]?.startedAt).toBeCloseTo(10.15, 5);
    expect(oscillators[1]?.stoppedAt).toBeCloseTo(10.24, 5);
  });

  test('peak gain is 0.06', () => {
    const context = new FakeAudioContext();
    player(context).cue('stage');
    const gains = context.nodes.filter((node) => node.kind === 'gain');
    expect(gains[0]?.gain?.value).toBe(0.06);
  });

  test('silent when the preference is off', () => {
    const context = new FakeAudioContext();
    player(context, false).cue('stage');
    expect(context.nodes).toHaveLength(0);
  });

  test('silent when the context is suspended', () => {
    const context = new FakeAudioContext();
    context.state = 'suspended';
    player(context).cue('stage');
    expect(context.nodes).toHaveLength(0);
  });

  test('silent when audio is unsupported', () => {
    expect(() => player(null).cue('stage')).not.toThrow();
  });

  test('a rejected resume never throws', async () => {
    const context = new FakeAudioContext();
    context.state = 'suspended';
    context.resumeRejects = true;
    const cues = player(context);
    expect(context.resumeCalls).toBe(1);
    expect(() => cues.cue('stage')).not.toThrow();
    await Promise.resolve();
    expect(context.nodes).toHaveLength(0);
  });

  test('cancel disconnects active sources', () => {
    const context = new FakeAudioContext();
    const cues = player(context);
    cues.cue('finish');
    cues.cancel();
    const oscillators = context.nodes.filter((node) => node.kind === 'oscillator');
    expect(oscillators.every((node) => node.disconnected)).toBe(true);
  });
});
