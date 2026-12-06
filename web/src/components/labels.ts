import type { Brewer, Category, Grind, Provenance, Temperature } from '@/core/model';

export const CATEGORY_LABEL: Record<Category, string> = {
  espresso: 'Espresso & milk',
  'pour-over': 'Pour-over',
};

export const TEMPERATURE_LABEL: Record<Temperature, string> = {
  hot: 'Hot',
  iced: 'Iced',
};

export const BREWER_LABEL: Record<Brewer, string> = {
  v60: 'V60',
  'kalita-wave': 'Kalita Wave',
  chemex: 'Chemex',
  other: 'Other brewer',
};

export const GRIND_LABEL: Record<Grind, string> = {
  fine: 'Fine',
  'medium-fine': 'Medium-fine',
  medium: 'Medium',
  'medium-coarse': 'Medium-coarse',
  coarse: 'Coarse',
};

export const PROVENANCE_LABEL: Record<Provenance['kind'], string> = {
  'published-baseline': 'Published baseline',
  adaptation: 'Adapted by Cuppa',
  house: 'Cuppa recipe',
};

export function recipeHref(id: string): string {
  return id.startsWith('custom-') ? `/my-recipes/view?id=${encodeURIComponent(id)}` : `/recipes/${id}`;
}
