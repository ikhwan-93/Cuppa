import { AppLink as Link } from '@/components/ui/AppLink';
import type { ReactNode } from 'react';
import { recipeHref } from '@/components/labels';
import type { AnyRecipe } from '@/core/model';
import { FavoriteButton } from './FavoriteButton';
import { RecipeMeta } from './RecipeMeta';

export interface RecipeCardProps {
  recipe: AnyRecipe;
  /** Extra controls rendered beside the favorite button, never inside the link. */
  actions?: ReactNode;
  headingId?: string;
}

export function RecipeCard({ recipe, actions, headingId }: RecipeCardProps): ReactNode {
  return (
    <article className="glass-card flex h-full flex-col gap-3 p-4 sm:p-5 lg:p-6">
      <div className="flex items-start justify-between gap-4">
        <h3 id={headingId} tabIndex={headingId === undefined ? undefined : -1} className="type-card-title">
          <Link href={recipeHref(recipe.id)} className="text-link text-ink hover:text-accentInk">
            {recipe.title}
          </Link>
        </h3>
        <div className="flex items-start gap-2">
          <FavoriteButton recipeId={recipe.id} title={recipe.title} />
          {actions}
        </div>
      </div>
      <p className="text-secondaryInk">{recipe.summary}</p>
      <div className="mt-auto pt-2">
        <RecipeMeta recipe={recipe} />
      </div>
    </article>
  );
}
