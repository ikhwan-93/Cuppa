'use client';

import { useState, type ReactNode } from 'react';
import { Button } from '@/components/ui/Button';
import type { BrewState } from '@/platform/brew-store';
import { ConfirmDiscardDialog } from './ConfirmDiscardDialog';

export interface BrewControlsProps {
  state: BrewState;
  onStart: () => void;
  onPause: () => void;
  onResume: () => void;
  onFinish: () => void;
  onReset: () => void;
  onStartOver: () => void;
  onDismiss: () => void;
  onBackToRecipe: () => void;
}

/** Every control is a real button; the observer tab renders none of them. */
export function BrewControls({
  state,
  onStart,
  onPause,
  onResume,
  onFinish,
  onReset,
  onStartOver,
  onDismiss,
  onBackToRecipe,
}: BrewControlsProps): ReactNode {
  const [confirmOpen, setConfirmOpen] = useState(false);
  const isEspresso = state.recipe?.category === 'espresso';
  const finishLabel = isEspresso ? 'Stop shot' : 'Finish brew';

  if (state.phase === 'ready') {
    return (
      <div className="mt-6 flex flex-wrap gap-4">
        <Button variant="primary" icon="play" onClick={onStart}>
          Start
        </Button>
        <Button variant="quiet" icon="x" onClick={onDismiss}>
          Cancel
        </Button>
      </div>
    );
  }

  if (state.phase === 'running' || state.phase === 'paused') {
    return (
      <>
        <div className="mt-6 flex flex-wrap gap-4">
          {state.phase === 'running' ? (
            <Button variant="primary" icon="pause" onClick={onPause}>
              Pause
            </Button>
          ) : (
            <Button variant="primary" icon="play" onClick={onResume}>
              Resume
            </Button>
          )}
          <Button variant="neutral" icon="square" onClick={onFinish}>
            {finishLabel}
          </Button>
          <Button variant="quiet" icon="rotate-ccw" onClick={() => setConfirmOpen(true)}>
            Reset
          </Button>
        </div>
        <ConfirmDiscardDialog
          open={confirmOpen}
          title={state.recipe?.title ?? 'this brew'}
          onCancel={() => setConfirmOpen(false)}
          onConfirm={() => {
            setConfirmOpen(false);
            onReset();
          }}
        />
      </>
    );
  }

  if (state.phase === 'finished') {
    return (
      <div className="mt-6 flex flex-wrap gap-4">
        <Button variant="primary" icon="arrow-left" onClick={onBackToRecipe}>
          Back to recipe
        </Button>
        <Button variant="neutral" icon="rotate-ccw" onClick={onStartOver}>
          Start over
        </Button>
        <Button variant="quiet" icon="x" onClick={onDismiss}>
          Close session
        </Button>
      </div>
    );
  }

  return null;
}
