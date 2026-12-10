'use client';

import type { ReactNode } from 'react';
import { Button } from '@/components/ui/Button';
import { Segmented } from '@/components/ui/Segmented';

export type CategoryFilter = 'all' | 'espresso' | 'pour-over';
export type TemperatureFilter = 'all' | 'hot' | 'iced';

export interface ExplorerFiltersProps {
  category: CategoryFilter;
  temperature: TemperatureFilter;
  favoritesOnly: boolean;
  onCategory: (value: CategoryFilter) => void;
  onTemperature: (value: TemperatureFilter) => void;
  onClear: () => void;
}

/**
 * The sample's two controls: a full-width category segmented control, then a
 * compact, centred serving control. The favourites switch lives in the header,
 * beside the add action, as the sample's two circular controls do.
 */
export function ExplorerFilters({
  category,
  temperature,
  favoritesOnly,
  onCategory,
  onTemperature,
  onClear,
}: ExplorerFiltersProps): ReactNode {
  const filtered = category !== 'all' || temperature !== 'all' || favoritesOnly;

  return (
    <div className="flex flex-col gap-3">
      <Segmented<CategoryFilter>
        name="category"
        legend="Method"
        value={category}
        onChange={onCategory}
        options={[
          { value: 'all', label: 'All' },
          { value: 'espresso', label: 'Espresso & Milk' },
          { value: 'pour-over', label: 'Pour-Over' },
        ]}
      />
      <div className="flex justify-center">
        <Segmented<TemperatureFilter>
          name="temperature"
          legend="Serving"
          value={temperature}
          onChange={onTemperature}
          className="w-[62%] max-w-[240px]"
          options={[
            { value: 'all', label: 'All' },
            { value: 'hot', label: 'Hot' },
            { value: 'iced', label: 'Iced' },
          ]}
        />
      </div>
      {filtered ? (
        <div className="flex justify-end">
          <Button variant="quiet" icon="x" onClick={onClear}>
            Clear filters
          </Button>
        </div>
      ) : null}
    </div>
  );
}
