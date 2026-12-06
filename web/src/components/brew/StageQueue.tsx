import type { ReactNode } from 'react';
import { Figure } from '@/components/ui/Figure';
import { formatClock, formatTenths } from '@/core/format';
import type { ScaledRecipe } from '@/core/scale';

export interface StageQueueProps {
  scaled: ScaledRecipe;
  activeIndex: number;
}

/** Scrollable schedule; the active row is marked with text, not hue alone. */
export function StageQueue({ scaled, activeIndex }: StageQueueProps): ReactNode {
  const stages = scaled.stages ?? [];

  return (
    <section aria-labelledby="queue-heading">
      <h2 id="queue-heading" className="type-section">
        Schedule
      </h2>
      <ol className="mt-4 flex max-h-96 flex-col gap-3 overflow-y-auto pr-1">
        {stages.map((stage, index) => {
          const active = index === activeIndex;
          return (
            <li
              key={`${stage.atSeconds}-${stage.label}`}
              aria-current={active ? 'step' : undefined}
              className={[
                'rounded-card border p-3',
                active ? 'border-accentInk bg-raised' : 'border-hairline bg-surface',
              ].join(' ')}
            >
              <div className="flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1">
                <div className="flex items-baseline gap-3">
                  <Figure value={formatClock(stage.atSeconds * 1000)} className="type-meta text-mutedInk" />
                  <h3 className="type-card-title">{stage.label}</h3>
                </div>
                {stage.kind === 'pour' ? (
                  <div className="flex items-baseline gap-4">
                    <Figure value={formatTenths(stage.cumulativeTenths ?? 0)} unit="g" className="type-figure" />
                    <span className="type-meta text-mutedInk">
                      this pour <Figure value={formatTenths(stage.incrementTenths ?? 0)} unit="g" />
                    </span>
                  </div>
                ) : (
                  <span className="type-meta text-mutedInk">No water target</span>
                )}
              </div>
              <p className="mt-2 text-secondaryInk">{stage.instruction}</p>
              {active ? <p className="type-meta mt-2 text-accentInk">Current step</p> : null}
            </li>
          );
        })}
      </ol>
    </section>
  );
}
