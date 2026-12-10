import type { ReactNode } from 'react';
import type { AnyRecipe } from '@/core/model';
import { RecipeCard } from './RecipeCard';

export function RecipeGrid({ recipes }: { recipes: readonly AnyRecipe[] }): ReactNode {
  return (
    <ul className="grid gap-3 sm:grid-cols-2 sm:gap-4 lg:grid-cols-3 lg:gap-6">
      {recipes.map((recipe) => (
        <li key={recipe.id}>
          <RecipeCard recipe={recipe} />
        </li>
      ))}
    </ul>
  );
}
