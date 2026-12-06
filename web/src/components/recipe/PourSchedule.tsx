import type { ReactNode } from 'react';
import { Figure } from '@/components/ui/Figure';
import { formatClock, formatTenths } from '@/core/format';
import type { ScaledRecipe } from '@/core/scale';

export interface PourScheduleProps {
  scaled: ScaledRecipe;
  activeIndex?: number;
}

/**
 * Cumulative hot water after a fresh tare plus this pour's increment. Action
 * rows carry no numeric target at all.
 */
export function PourSchedule({ scaled, activeIndex }: PourScheduleProps): ReactNode {
  const stages = scaled.stages ?? [];

  return (
    <section aria-labelledby="schedule-heading">
      <h2 id="schedule-heading" className="type-section">
        Pour schedule
      </h2>
      <p className="type-meta mt-2 text-mutedInk">
        Times are when to start the step. Weights are cumulative hot water on a tared scale.
      </p>
      <ol className="mt-4 flex flex-col gap-4">
        {stages.map((stage, index) => {
          const active = activeIndex === index;
          return (
            <li
              key={`${stage.atSeconds}-${stage.label}`}
              className={[
                'rounded-card border p-4',
                active ? 'border-accentInk bg-raised' : 'border-hairline bg-surface',
              ].join(' ')}
            >
              <div className="flex flex-wrap items-baseline justify-between gap-x-6 gap-y-2">
                <div className="flex items-baseline gap-3">
                  <Figure value={formatClock(stage.atSeconds * 1000)} className="type-meta text-mutedInk" />
                  <h3 className="type-card-title">{stage.label}</h3>
                </div>
                {stage.kind === 'pour' ? (
                  <div className="flex items-baseline gap-4">
                    <div className="text-right">
                      <span className="type-meta block text-mutedInk">Scale target</span>
                      <Figure
                        value={formatTenths(stage.cumulativeTenths ?? 0)}
                        unit="g"
                        className="type-figure"
                      />
                    </div>
                    <div className="text-right">
                      <span className="type-meta block text-mutedInk">This pour</span>
                      <Figure value={formatTenths(stage.incrementTenths ?? 0)} unit="g" className="type-figure" />
                    </div>
                  </div>
                ) : (
                  <span className="type-meta text-mutedInk">No water target</span>
                )}
              </div>
              <p className="mt-2 text-secondaryInk">{stage.instruction}</p>
            </li>
          );
        })}
      </ol>
    </section>
  );
}
