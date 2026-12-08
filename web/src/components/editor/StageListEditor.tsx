'use client';

import type { ReactNode } from 'react';
import { Button } from '@/components/ui/Button';
import { TextAreaField, TextField } from '@/components/ui/Field';
import { Segmented } from '@/components/ui/Segmented';
import { fieldId } from './ErrorSummary';
import type { DraftStage } from './draft';

export const MAX_STAGES = 20;

export interface StageListEditorProps {
  stages: readonly DraftStage[];
  onChange: (stages: DraftStage[]) => void;
  errorFor: (path: string) => string | undefined;
  onBlur: (path: string) => void;
  newRowId: () => string;
}

const KIND_OPTIONS = [
  { value: 'pour', label: 'Pour' },
  { value: 'action', label: 'Action' },
] as const;

/**
 * Pour schedule editor. Row one is constrained to a pour at 00:00; the draft
 * order is the saved order and nothing is silently rewritten.
 */
export function StageListEditor({
  stages,
  onChange,
  errorFor,
  onBlur,
  newRowId,
}: StageListEditorProps): ReactNode {
  const update = (index: number, patch: Partial<DraftStage>): void => {
    const next = [...stages];
    const current = next[index];
    if (current === undefined) return;
    next[index] = { ...current, ...patch };
    onChange(next);
  };

  const move = (index: number, direction: -1 | 1): void => {
    const target = index + direction;
    if (target < 0 || target >= stages.length) return;
    const next = [...stages];
    const [moved] = next.splice(index, 1);
    if (moved === undefined) return;
    next.splice(target, 0, moved);
    onChange(next);
  };

  const add = (kind: DraftStage['kind']): void => {
    onChange([...stages, { rowId: newRowId(), kind, at: '', label: '', instruction: '', cumulative: '' }]);
  };

  return (
    <fieldset className="mt-8">
      <legend className="type-section">Pour schedule</legend>
      <p className="type-meta mt-2 text-mutedInk">
        Times are when the step starts. Pour targets are cumulative hot water on a tared scale; the last pour must
        equal the hot water.
      </p>

      <ol className="mt-4 flex flex-col gap-4">
        {stages.map((stage, index) => {
          const base = `/method/stages/${index}`;
          const first = index === 0;
          return (
            <li key={stage.rowId} className="glass-card p-4">
              <p className="type-card-title">Step {index + 1}</p>

              <div className="mt-3 grid gap-4 sm:grid-cols-2">
                <TextField
                  id={fieldId(`${base}/atSeconds`)}
                  label="Start time (m:ss)"
                  inputMode="numeric"
                  autoComplete="off"
                  numeric
                  value={stage.at}
                  disabled={first}
                  hint={first ? 'The first step always starts at 00:00.' : undefined}
                  error={errorFor(`${base}/atSeconds`)}
                  onChange={(event) => update(index, { at: event.target.value })}
                  onBlur={() => onBlur(`${base}/atSeconds`)}
                />
                {first ? (
                  <p className="type-meta self-end text-mutedInk">
                    The first step is always a pour at 00:00. Remove it only after reconfiguring the next step.
                  </p>
                ) : (
                  <Segmented<DraftStage['kind']>
                    name={`stage-kind-${stage.rowId}`}
                    legend="Step type"
                    value={stage.kind}
                    options={KIND_OPTIONS}
                    onChange={(value) =>
                      update(index, { kind: value, cumulative: value === 'action' ? '' : stage.cumulative })
                    }
                  />
                )}
              </div>

              <div className="mt-4">
                <TextField
                  id={fieldId(`${base}/label`)}
                  label="Label"
                  maxLength={48}
                  value={stage.label}
                  error={errorFor(`${base}/label`)}
                  onChange={(event) => update(index, { label: event.target.value })}
                  onBlur={() => onBlur(`${base}/label`)}
                />
              </div>

              <div className="mt-4">
                <TextAreaField
                  id={fieldId(`${base}/instruction`)}
                  label="Instruction"
                  rows={2}
                  maxLength={280}
                  value={stage.instruction}
                  error={errorFor(`${base}/instruction`)}
                  onChange={(event) => update(index, { instruction: event.target.value })}
                  onBlur={() => onBlur(`${base}/instruction`)}
                />
              </div>

              <div className="mt-4">
                {stage.kind === 'pour' ? (
                  <TextField
                    id={fieldId(`${base}/cumulativeWaterGrams`)}
                    label="Cumulative hot water (g)"
                    inputMode="decimal"
                    autoComplete="off"
                    numeric
                    value={stage.cumulative}
                    error={errorFor(`${base}/cumulativeWaterGrams`)}
                    onChange={(event) => update(index, { cumulative: event.target.value })}
                    onBlur={() => onBlur(`${base}/cumulativeWaterGrams`)}
                  />
                ) : (
                  <p className="type-meta text-mutedInk">Actions have no water target.</p>
                )}
              </div>

              <div className="mt-4 flex flex-wrap gap-2">
                <Button
                  variant="neutral"
                  iconOnly
                  icon="arrow-up"
                  aria-label={`Move step ${index + 1} up`}
                  disabled={index <= 1}
                  onClick={() => move(index, -1)}
                />
                <Button
                  variant="neutral"
                  iconOnly
                  icon="arrow-down"
                  aria-label={`Move step ${index + 1} down`}
                  disabled={index === 0 || index === stages.length - 1}
                  onClick={() => move(index, 1)}
                />
                <Button
                  variant="quiet"
                  icon="trash"
                  aria-label={`Remove step ${index + 1}`}
                  disabled={stages.length <= 1}
                  onClick={() => onChange(stages.filter((candidate) => candidate.rowId !== stage.rowId))}
                >
                  Remove
                </Button>
              </div>
            </li>
          );
        })}
      </ol>

      <div className="mt-4 flex flex-wrap gap-4">
        <Button variant="neutral" icon="plus" disabled={stages.length >= MAX_STAGES} onClick={() => add('pour')}>
          Add pour
        </Button>
        <Button variant="neutral" icon="plus" disabled={stages.length >= MAX_STAGES} onClick={() => add('action')}>
          Add action
        </Button>
      </div>
    </fieldset>
  );
}
