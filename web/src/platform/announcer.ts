/**
 * Single polite live region. Stage, pause/resume and completion are announced
 * once; the clock is never announced.
 */

export interface Announcer {
  getMessage(): string;
  subscribe(listener: () => void): () => void;
  say(message: string): void;
  clear(): void;
}

export function createAnnouncer(): Announcer {
  const listeners = new Set<() => void>();
  let message = '';

  const notify = (): void => {
    for (const listener of listeners) listener();
  };

  return {
    getMessage: () => message,

    subscribe(listener: () => void): () => void {
      listeners.add(listener);
      return () => {
        listeners.delete(listener);
      };
    },

    say(next: string): void {
      // Repeating identical text is not re-announced by assistive technology,
      // so alternate with a zero-width space to keep repeated cues audible.
      message = message === next ? `${next}\u200B` : next;
      notify();
    },

    clear(): void {
      if (message === '') return;
      message = '';
      notify();
    },
  };
}

export function announcementText(event: {
  kind: 'stage' | 'paused' | 'resumed' | 'finished';
  label?: string;
}): string {
  switch (event.kind) {
    case 'stage':
      return `Now: ${event.label ?? 'next step'}`;
    case 'paused':
      return 'Paused';
    case 'resumed':
      return 'Resumed';
    case 'finished':
      return 'Finished';
  }
}
