'use client';

import type { Ref, ReactNode } from 'react';
import { Button } from '@/components/ui/Button';
import { Icon } from '@/components/ui/Icon';
import { TextField } from '@/components/ui/Field';
import type { Category } from '@/core/model';
import { doseRangeCopy } from './dose';

export interface ScaleCalculatorProps {
  category: Category;
  draft: string;
  onDraft: (value: string) => void;
  onStep: (direction: 1 | -1) => void;
  onReset: () => void;
  onBlur: () => void;
  error: string | undefined;
  stale: boolean;
  canReset: boolean;
  inputRef: Ref<HTMLInputElement>;
}

export function ScaleCalculator({
  category,
  draft,
  onDraft,
  onStep,
  onReset,
  onBlur,
  error,
  stale,
  canReset,
  inputRef,
}: ScaleCalculatorProps): ReactNode {
  return (
    <section aria-labelledby="calculator-heading" className="glass-card mt-6 p-4 sm:p-5 lg:p-6">
      <h2 id="calculator-heading" className="type-section">
        Scale
      </h2>
      <p className="type-meta mt-2 text-mutedInk">
        Calculator range {doseRangeCopy(category)}. Times, temperatures and grind do not change.
      </p>

      <div className="mt-4 flex flex-wrap items-end gap-4">
        <div className="min-w-40 flex-1">
          <TextField
            id="dose"
            label="Coffee dose (g)"
            inputRef={inputRef}
            type="text"
            inputMode="decimal"
            autoComplete="off"
            numeric
            value={draft}
            onChange={(event) => onDraft(event.target.value)}
            onBlur={onBlur}
            error={error}
            hint={stale ? 'Preview shows the last valid dose.' : undefined}
          />
        </div>
        <div className="flex items-center gap-2">
          <Button
            variant="neutral"
            iconOnly
            icon="minus"
            aria-label="Decrease dose by 0.5 g"
            onClick={() => onStep(-1)}
          />
          <Button
            variant="neutral"
            iconOnly
            icon="plus"
            aria-label="Increase dose by 0.5 g"
            onClick={() => onStep(1)}
          />
        </div>
        <Button variant="quiet" icon="rotate-ccw" onClick={onReset} disabled={!canReset}>
          Reset dose
        </Button>
      </div>

      <p className="mt-4 flex items-start gap-2 text-secondaryInk">
        <Icon name="alert" className="mt-1 shrink-0 text-mutedInk" />
        <span>Check brewer, cup and basket capacity before scaling.</span>
      </p>
      {stale ? (
        <p role="status" className="type-meta mt-2 text-mutedInk">
          The figures below are stale until the dose is valid.
        </p>
      ) : null}
    </section>
  );
}
