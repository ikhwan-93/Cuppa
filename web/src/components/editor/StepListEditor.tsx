'use client';

import type { ReactNode } from 'react';
import { Button } from '@/components/ui/Button';
import { TextAreaField } from '@/components/ui/Field';
import { fieldId } from './ErrorSummary';
import type { DraftStep, StepListKey } from './draft';

export const MAX_STEPS = 12;

export interface StepListEditorProps {
  listKey: StepListKey;
  legend: string;
  steps: readonly DraftStep[];
  onChange: (steps: DraftStep[]) => void;
  errorFor: (path: string) => string | undefined;
  onBlur: (path: string) => void;
  newRowId: () => string;
}

/** Ordered list editor for preparation and assembly, bounded to 1–12 items. */
export function StepListEditor({
  listKey,
  legend,
  steps,
  onChange,
  errorFor,
  onBlur,
  newRowId,
}: StepListEditorProps): ReactNode {
  const move = (index: number, direction: -1 | 1): void => {
    const target = index + direction;
    if (target < 0 || target >= steps.length) return;
    const next = [...steps];
    const [moved] = next.splice(index, 1);
    if (moved === undefined) return;
    next.splice(target, 0, moved);
    onChange(next);
  };

  return (
    <fieldset className="mt-8">
      <legend className="type-section">{legend}</legend>
      <ol className="mt-4 flex flex-col gap-4">
        {steps.map((step, index) => {
          const path = `/${listKey}/${index}`;
          return (
            <li key={step.rowId} className="paper-card p-4">
              <TextAreaField
                id={fieldId(path)}
                label={`${legend} step ${index + 1}`}
                rows={2}
                maxLength={280}
                value={step.text}
                error={errorFor(path)}
                onChange={(event) => {
                  const next = [...steps];
                  next[index] = { ...step, text: event.target.value };
                  onChange(next);
                }}
                onBlur={() => onBlur(path)}
              />
              <div className="mt-3 flex flex-wrap gap-2">
                <Button
                  variant="neutral"
                  iconOnly
                  icon="arrow-up"
                  aria-label={`Move ${legend} step ${index + 1} up`}
                  disabled={index === 0}
                  onClick={() => move(index, -1)}
                />
                <Button
                  variant="neutral"
                  iconOnly
                  icon="arrow-down"
                  aria-label={`Move ${legend} step ${index + 1} down`}
                  disabled={index === steps.length - 1}
                  onClick={() => move(index, 1)}
                />
                <Button
                  variant="quiet"
                  icon="trash"
                  aria-label={`Remove ${legend} step ${index + 1}`}
                  disabled={steps.length <= 1}
                  onClick={() => onChange(steps.filter((candidate) => candidate.rowId !== step.rowId))}
                >
                  Remove
                </Button>
              </div>
            </li>
          );
        })}
      </ol>
      <div className="mt-4">
        <Button
          variant="neutral"
          icon="plus"
          disabled={steps.length >= MAX_STEPS}
          onClick={() => onChange([...steps, { rowId: newRowId(), text: '' }])}
        >
          Add {legend.toLowerCase()} step
        </Button>
      </div>
    </fieldset>
  );
}
