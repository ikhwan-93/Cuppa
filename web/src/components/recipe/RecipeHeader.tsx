import { AppLink as Link } from '@/components/ui/AppLink';
import type { ReactNode } from 'react';
import { BrewersRule } from '@/components/ui/BrewersRule';
import { BREWER_LABEL, CATEGORY_LABEL, GRIND_LABEL, TEMPERATURE_LABEL } from '@/components/labels';
import type { AnyRecipe } from '@/core/model';

export interface RecipeHeaderProps {
  recipe: AnyRecipe;
  /** Favorite and duplicate controls, siblings of the title link. */
  actions?: ReactNode;
}

export function RecipeHeader({ recipe, actions }: RecipeHeaderProps): ReactNode {
  const methodLine =
    recipe.category === 'pour-over'
      ? `${CATEGORY_LABEL[recipe.category]} · ${TEMPERATURE_LABEL[recipe.temperature]} · ${BREWER_LABEL[recipe.method.brewer]} · ${GRIND_LABEL[recipe.method.grind]} grind`
      : `${CATEGORY_LABEL[recipe.category]} · ${TEMPERATURE_LABEL[recipe.temperature]}`;

  return (
    <header>
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="reading-column">
          <h1 className="type-recipe-title">{recipe.title}</h1>
          <p className="type-meta mt-2 text-mutedInk">{methodLine}</p>
        </div>
        {actions}
      </div>
      <BrewersRule className="mt-4" />
      <p className="reading-column mt-4 text-secondaryInk">{recipe.summary}</p>
      {recipe.id.startsWith('custom-') ? (
        <p className="type-meta mt-4 text-mutedInk">
          Saved in this browser. <Link href="/my-recipes" className="text-link text-accentInk underline">My recipes</Link>
        </p>
      ) : null}
    </header>
  );
}
