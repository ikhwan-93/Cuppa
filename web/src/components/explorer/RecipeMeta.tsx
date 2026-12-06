import type { ReactNode } from 'react';
import { Figure } from '@/components/ui/Figure';
import { formatClock, formatTenths } from '@/core/format';
import { toTenths } from '@/core/tenths';
import type { AnyRecipe } from '@/core/model';
import { CATEGORY_LABEL, TEMPERATURE_LABEL } from '@/components/labels';

export function RecipeMeta({ recipe }: { recipe: AnyRecipe }): ReactNode {
  const seconds =
    recipe.category === 'pour-over' ? recipe.method.durationSeconds : recipe.method.shotTargetSeconds;

  return (
    <dl className="type-meta flex flex-wrap items-center gap-x-4 gap-y-1 text-mutedInk">
      <div className="flex gap-1">
        <dt className="sr-only">Method</dt>
        <dd>{CATEGORY_LABEL[recipe.category]}</dd>
      </div>
      <div className="flex gap-1">
        <dt className="sr-only">Serving</dt>
        <dd>{TEMPERATURE_LABEL[recipe.temperature]}</dd>
      </div>
      <div className="flex gap-1">
        <dt className="sr-only">Dose</dt>
        <dd>
          <Figure value={formatTenths(toTenths(recipe.doseGrams))} unit="g" />
        </dd>
      </div>
      <div className="flex gap-1">
        <dt className="sr-only">Time</dt>
        <dd>
          <Figure value={formatClock(seconds * 1000)} />
        </dd>
      </div>
    </dl>
  );
}
