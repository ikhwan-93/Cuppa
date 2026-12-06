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
  onFavorites: (value: boolean) => void;
  onClear: () => void;
}

export function ExplorerFilters({
  category,
  temperature,
  favoritesOnly,
  onCategory,
  onTemperature,
  onFavorites,
  onClear,
}: ExplorerFiltersProps): ReactNode {
  const filtered = category !== 'all' || temperature !== 'all' || favoritesOnly;

  return (
    <div className="flex flex-col gap-4">
      <div className="grid gap-4 lg:grid-cols-2">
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
        <Segmented<TemperatureFilter>
          name="temperature"
          legend="Serving"
          value={temperature}
          onChange={onTemperature}
          options={[
            { value: 'all', label: 'All' },
            { value: 'hot', label: 'Hot' },
            { value: 'iced', label: 'Iced' },
          ]}
        />
      </div>
      <div className="flex flex-wrap items-center gap-4">
        <Button variant="neutral" aria-pressed={favoritesOnly} icon="heart" onClick={() => onFavorites(!favoritesOnly)}>
          Favorites only
        </Button>
        {filtered ? (
          <Button variant="quiet" icon="x" onClick={onClear}>
            Clear filters
          </Button>
        ) : null}
      </div>
    </div>
  );
}
