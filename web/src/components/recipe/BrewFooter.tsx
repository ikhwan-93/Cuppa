'use client';

import { useRouter } from 'next/navigation';
import { useState, type ReactNode } from 'react';
import { useBrew, useStores } from '@/components/providers/AppProviders';
import { Button } from '@/components/ui/Button';
import { Dialog } from '@/components/ui/Dialog';
import type { AnyRecipe } from '@/core/model';

export interface BrewFooterProps {
  recipe: AnyRecipe;
  doseTenths: number;
  canStart: boolean;
  /** Called when Start is pressed with an invalid or collapsed dose. */
  onBlocked: () => void;
  blockedCopy: string | null;
}

export function BrewFooter({
  recipe,
  doseTenths,
  canStart,
  onBlocked,
  blockedCopy,
}: BrewFooterProps): ReactNode {
  const router = useRouter();
  const { brew } = useStores();
  const state = useBrew();
  const [choiceOpen, setChoiceOpen] = useState(false);
  const [message, setMessage] = useState<string | null>(null);

  const active = state.phase === 'running' || state.phase === 'paused' || state.phase === 'ready';
  const sameSession = state.recipe?.id === recipe.id && state.doseTenths === doseTenths;

  const start = async (): Promise<void> => {
    setMessage(null);
    if (!canStart) {
      onBlocked();
      return;
    }
    if (active) {
      if (sameSession) {
        router.push('/brew');
        return;
      }
      setChoiceOpen(true);
      return;
    }

    const result = await brew.prepare(recipe, doseTenths);
    if (result.status === 'ready') {
      router.push('/brew');
      return;
    }
    if (result.status === 'observe' || result.status === 'conflict') {
      setChoiceOpen(true);
      return;
    }
    setMessage(
      result.status === 'too_small'
        ? 'This dose is too small for this recipe.'
        : 'This dose cannot be scaled for this recipe.',
    );
  };

  const discardAndStart = async (): Promise<void> => {
    const result = await brew.discardAndPrepare(recipe, doseTenths);
    setChoiceOpen(false);
    if (result.status === 'ready') {
      router.push('/brew');
      return;
    }
    setMessage('Another tab still owns the active brew. Open that tab to continue.');
  };

  return (
    <>
      <div className="sticky-brew-bar glass-bar glass-edge-t mt-10 px-4 pt-4">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <p className="type-meta max-w-96 text-mutedInk">
            {blockedCopy ?? 'Starting freezes every scaled figure for the session.'}
          </p>
          <Button variant="primary" icon="play" onClick={() => void start()} disabled={!canStart}>
            Start guided brew
          </Button>
        </div>
        {message !== null ? (
          <p role="alert" className="type-meta mt-2 text-errorInk">
            {message}
          </p>
        ) : null}
      </div>

      <Dialog
        open={choiceOpen}
        onClose={() => setChoiceOpen(false)}
        title="A brew is already in progress"
        description="Another session is active. Return to it, or discard it and start this recipe."
      >
        <div className="flex flex-wrap gap-4">
          <Button
            variant="primary"
            icon="clock"
            onClick={() => {
              setChoiceOpen(false);
              router.push('/brew');
            }}
          >
            Return to brew
          </Button>
          <Button variant="destructive" icon="trash" onClick={() => void discardAndStart()}>
            Discard and start new
          </Button>
          <Button variant="quiet" onClick={() => setChoiceOpen(false)}>
            Cancel
          </Button>
        </div>
      </Dialog>
    </>
  );
}
