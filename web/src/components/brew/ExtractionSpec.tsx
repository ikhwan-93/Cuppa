import type { ReactNode } from 'react';
import { Figure } from '@/components/ui/Figure';
import { formatClock, formatTenths } from '@/core/format';
import type { ScaledRecipe } from '@/core/scale';

/** Espresso has one extraction phase; there is no pour schedule. */
export function ExtractionSpec({ scaled }: { scaled: ScaledRecipe }): ReactNode {
  return (
    <section aria-labelledby="extraction-heading">
      <h2 id="extraction-heading" className="type-section">
        Extraction
      </h2>
      <div className="glass-card mt-4 p-4 sm:p-5">
        <dl className="flex flex-wrap items-baseline justify-between gap-x-6 gap-y-4">
          <div>
            <dt className="type-meta text-mutedInk">Target yield</dt>
            <dd>
              <Figure value={formatTenths(scaled.yieldTenths ?? 0)} unit="g" className="type-figure" />
            </dd>
          </div>
          <div className="text-right">
            <dt className="type-meta text-mutedInk">Shot time</dt>
            <dd>
              <Figure value={formatClock((scaled.shotTargetSeconds ?? 0) * 1000)} className="type-figure" />
            </dd>
          </div>
          <div className="text-right">
            <dt className="type-meta text-mutedInk">Water temperature</dt>
            <dd>
              <Figure value={String(scaled.waterTempCelsius)} unit="°C" className="type-figure" />
            </dd>
          </div>
        </dl>
        <p className="mt-4 text-secondaryInk">Stop at target weight. The stopwatch is not yield feedback.</p>
      </div>
    </section>
  );
}
