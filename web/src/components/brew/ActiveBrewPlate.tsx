import type { ReactNode } from 'react';
import { BrewersRule } from '@/components/ui/BrewersRule';
import { Figure } from '@/components/ui/Figure';
import { formatClock, formatTenths } from '@/core/format';
import type { BrewState } from '@/platform/brew-store';
import { spokenClock } from './speech';

const STATUS_COPY: Record<BrewState['phase'], string> = {
  empty: 'No active brew',
  ready: 'Ready',
  running: 'Running',
  paused: 'Paused',
  finished: 'Finished',
};

/**
 * The single focal plate of the brew screen: current target and elapsed time.
 * Idle previews the first stage; the clock never animates digit widths.
 */
export function ActiveBrewPlate({ state }: { state: BrewState }): ReactNode {
  const { recipe, scaled, timer, phase } = state;
  if (recipe === null || scaled === null) return null;

  const stage = scaled.stages?.[timer.stageIndex];
  const isPourOver = recipe.category === 'pour-over';

  return (
    <section aria-labelledby="live-heading" className="glass-raised p-4 sm:p-5 lg:p-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <h2 id="live-heading" className="type-section">
          {isPourOver ? (stage?.label ?? 'Pour') : 'Shot'}
        </h2>
        <p className="type-meta text-mutedInk">{STATUS_COPY[phase]}</p>
      </div>
      <BrewersRule className="mt-3" />

      <div className="mt-6 flex flex-wrap items-end justify-between gap-6">
        <div>
          <span className="type-meta block text-mutedInk">Elapsed</span>
          <Figure
            value={formatClock(timer.elapsedMs)}
            speech={spokenClock(timer.elapsedMs)}
            className="type-live block min-w-[5ch]"
          />
        </div>

        {isPourOver ? (
          stage?.kind === 'pour' ? (
            <div className="flex gap-6">
              <div className="text-right">
                <span className="type-meta block text-mutedInk">Scale target</span>
                <Figure value={formatTenths(stage.cumulativeTenths ?? 0)} unit="g" className="type-figure" />
              </div>
              <div className="text-right">
                <span className="type-meta block text-mutedInk">This pour</span>
                <Figure value={formatTenths(stage.incrementTenths ?? 0)} unit="g" className="type-figure" />
              </div>
            </div>
          ) : (
            <p className="type-meta text-mutedInk">This step has no water target.</p>
          )
        ) : (
          <div className="text-right">
            <span className="type-meta block text-mutedInk">Stop at target weight</span>
            <Figure value={formatTenths(scaled.yieldTenths ?? 0)} unit="g" className="type-figure" />
          </div>
        )}
      </div>

      {stage !== undefined ? <p className="mt-6 text-secondaryInk">{stage.instruction}</p> : null}
      {!isPourOver ? (
        <p className="mt-6 text-secondaryInk">
          The timer cannot sense yield. Weigh the cup and stop at the target weight.
        </p>
      ) : null}
    </section>
  );
}
