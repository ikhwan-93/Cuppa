import type { ReactNode } from 'react';
import { Figure } from '@/components/ui/Figure';
import { GRIND_LABEL } from '@/components/labels';
import { formatClock, formatPercent, formatRatio, formatTenths } from '@/core/format';
import type { AnyRecipe } from '@/core/model';
import type { ScaledRecipe } from '@/core/scale';

export interface GlanceRow {
  label: string;
  value: string;
  unit?: string;
  speech?: string;
  note?: string;
}

type Row = GlanceRow;

/**
 * The rows the "At a glance" card shows, as data. Kept pure and exported so
 * the row set can be asserted without a DOM.
 */
export function glanceRows(recipe: AnyRecipe, scaled: ScaledRecipe): Row[] {
  if (recipe.category === 'pour-over') return pourOverRows(recipe, scaled);
  return espressoRows(scaled);
}

function pourOverRows(
  recipe: Extract<AnyRecipe, { category: 'pour-over' }>,
  scaled: ScaledRecipe,
): Row[] {
  const rows: Row[] = [
    {
      label: 'Hot water',
      value: formatTenths(scaled.hotWaterTenths ?? 0),
      unit: 'g',
      note: 'Weigh it; the scale is the target.',
    },
    {
      label: 'Hot water, estimated volume',
      value: `≈ ${formatTenths(scaled.hotWaterTenths ?? 0)}`,
      unit: 'mL',
      note: 'Convention only: 1 g ≈ 1 mL at room temperature.',
    },
  ];

  if (scaled.iceTenths !== undefined) {
    rows.push({
      label: 'Ice',
      value: formatTenths(scaled.iceTenths),
      unit: 'g',
      note: 'Weighed separately; never part of a pour target.',
    });
  }

  rows.push(
    {
      label: 'Total brew water',
      value: formatTenths(scaled.totalWaterTenths ?? 0),
      unit: 'g',
      note: 'Input mass only, not beverage yield.',
    },
    { label: 'Water temperature', value: String(scaled.waterTempCelsius), unit: '°C' },
    { label: 'Grind', value: GRIND_LABEL[recipe.method.grind] },
    { label: 'Brew time', value: formatClock((recipe.method.durationSeconds ?? 0) * 1000) },
    {
      label: 'Coffee : total water',
      value: formatRatio(scaled.ratioTenths),
      speech: `one to ${formatTenths(scaled.ratioTenths)}`,
    },
  );

  if (scaled.secondaryRatioTenths !== undefined) {
    rows.push({
      label: 'Coffee : hot water',
      value: formatRatio(scaled.secondaryRatioTenths),
      speech: `one to ${formatTenths(scaled.secondaryRatioTenths)}`,
    });
  }

  if (scaled.iceSharePercent !== undefined) {
    rows.push({ label: 'Ice share of brew water', value: formatPercent(scaled.iceSharePercent) });
  }

  return rows;
}

function espressoRows(scaled: ScaledRecipe): Row[] {
  const rows: Row[] = [
    {
      label: 'Yield',
      value: formatTenths(scaled.yieldTenths ?? 0),
      unit: 'g',
      note: 'Liquid on the cup scale, not shot volume.',
    },
    { label: 'Shot time', value: formatClock((scaled.shotTargetSeconds ?? 0) * 1000) },
    { label: 'Water temperature', value: String(scaled.waterTempCelsius), unit: '°C' },
    {
      label: 'Coffee : yield',
      value: formatRatio(scaled.ratioTenths),
      speech: `one to ${formatTenths(scaled.ratioTenths)}`,
    },
  ];

  if (scaled.milkMlTenths !== undefined) {
    rows.push({
      label: 'Milk',
      value: formatTenths(scaled.milkMlTenths),
      unit: 'mL',
      note: 'Measured before steaming, not foam volume.',
    });
  }
  if (scaled.milkTempCelsius !== undefined) {
    rows.push({ label: 'Milk temperature', value: String(scaled.milkTempCelsius), unit: '°C' });
  }
  if (scaled.iceTenths !== undefined) {
    rows.push({ label: 'Ice', value: formatTenths(scaled.iceTenths), unit: 'g' });
  }
  if (scaled.condensedMilkTenths !== undefined) {
    rows.push({ label: 'Condensed milk', value: formatTenths(scaled.condensedMilkTenths), unit: 'g' });
  }
  if (scaled.cocoaTenths !== undefined) {
    rows.push({ label: 'Cocoa', value: formatTenths(scaled.cocoaTenths), unit: 'g' });
  }
  if (scaled.sugarTenths !== undefined) {
    rows.push({ label: 'Sugar', value: formatTenths(scaled.sugarTenths), unit: 'g' });
  }
  if (scaled.syrupTenths !== undefined) {
    rows.push({ label: 'Vanilla syrup', value: formatTenths(scaled.syrupTenths), unit: 'mL' });
  }
  if (scaled.caramelTenths !== undefined) {
    rows.push({ label: 'Caramel', value: formatTenths(scaled.caramelTenths), unit: 'mL' });
  }
  if (scaled.tonicMlTenths !== undefined) {
    rows.push({ label: 'Tonic', value: formatTenths(scaled.tonicMlTenths), unit: 'mL' });
  }
  if (scaled.dilutionWaterMlTenths !== undefined) {
    rows.push({
      label: 'Dilution water',
      value: formatTenths(scaled.dilutionWaterMlTenths),
      unit: 'mL',
      note: 'Added after the shot; unrelated to reservoir water.',
    });
  }

  return rows;
}

function RowList({ rows }: { rows: readonly Row[] }): ReactNode {
  return (
    <dl className="divide-y divide-hairline">
      {rows.map((row) => (
        <div key={row.label} className="flex flex-wrap items-baseline justify-between gap-x-6 gap-y-1 py-3">
          {/* dt/dd must be direct children of the dl (or of a div that is a
              direct child). The note lives inside the dt as block-level span
              so the group needs no extra wrapper. */}
          <dt className="text-secondaryInk">
            <span>{row.label}</span>
            {row.note !== undefined ? (
              <span className="type-meta block text-mutedInk">{row.note}</span>
            ) : null}
          </dt>
          <dd className="text-right">
            <Figure value={row.value} unit={row.unit} speech={row.speech} className="type-figure" />
          </dd>
        </div>
      ))}
    </dl>
  );
}

export interface AtAGlanceProps {
  recipe: AnyRecipe;
  scaled: ScaledRecipe;
}

export function AtAGlance({ recipe, scaled }: AtAGlanceProps): ReactNode {
  const rows = glanceRows(recipe, scaled);

  return (
    <section aria-labelledby="glance-heading">
      <h2 id="glance-heading" className="type-section">
        At a glance
      </h2>
      <RowList rows={rows} />
    </section>
  );
}
