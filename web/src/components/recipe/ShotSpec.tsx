import type { ReactNode } from 'react';
import { Figure } from '@/components/ui/Figure';
import { formatClock, formatTenths } from '@/core/format';
import type { ScaledRecipe } from '@/core/scale';

export interface ShotSpecProps {
  scaled: ScaledRecipe;
}

/** One extraction phase with the yield target; the timer cannot sense yield. */
export function ShotSpec({ scaled }: ShotSpecProps): ReactNode {
  return (
    <section aria-labelledby="shot-heading">
      <h2 id="shot-heading" className="type-section">
        Shot
      </h2>
      <div className="paper-card mt-4 p-4 sm:p-5 lg:p-6">
        <div className="flex flex-wrap items-baseline justify-between gap-x-6 gap-y-4">
          <div>
            <span className="type-meta block text-mutedInk">Stop at target weight</span>
            <Figure value={formatTenths(scaled.yieldTenths ?? 0)} unit="g" className="type-figure" />
          </div>
          <div className="text-right">
            <span className="type-meta block text-mutedInk">Shot time</span>
            <Figure value={formatClock((scaled.shotTargetSeconds ?? 0) * 1000)} className="type-figure" />
          </div>
        </div>
        <p className="mt-4 text-secondaryInk">
          The timer cannot sense yield. Weigh the cup and stop at the target weight.
        </p>
      </div>
    </section>
  );
}
