import type { ReactNode } from 'react';
import { CATEGORY_LABEL, TEMPERATURE_LABEL } from '@/components/labels';
import { Figure } from '@/components/ui/Figure';
import { formatTenths } from '@/core/format';
import type { Recipe } from '@/core/model';

export interface SessionHeaderProps {
  recipe: Recipe;
  doseTenths: number;
  children?: ReactNode;
}

export function SessionHeader({ recipe, doseTenths, children }: SessionHeaderProps): ReactNode {
  return (
    <header>
      <h1 className="type-recipe-title">{recipe.title}</h1>
      <p className="type-meta mt-2 flex flex-wrap items-center gap-x-4 gap-y-1 text-mutedInk">
        <span>{CATEGORY_LABEL[recipe.category]}</span>
        <span>{TEMPERATURE_LABEL[recipe.temperature]}</span>
        <span>
          Dose <Figure value={formatTenths(doseTenths)} unit="g" />
        </span>
      </p>
      {children}
    </header>
  );
}
