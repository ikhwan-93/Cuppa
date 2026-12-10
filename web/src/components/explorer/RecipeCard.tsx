import { AppLink as Link } from '@/components/ui/AppLink';
import type { ReactNode } from 'react';
import { recipeHref } from '@/components/labels';
import type { AnyRecipe } from '@/core/model';
import { FavoriteButton } from './FavoriteButton';
import { recipeFacts } from './facts';

export interface RecipeCardProps {
  recipe: AnyRecipe;
  /** Extra controls rendered under the card copy, never inside the link. */
  actions?: ReactNode;
  headingId?: string;
}

/**
 * A list card under the featured one, as the sample sets it: title, a short
 * subtitle, then one derived figure line.
 *
 * The whole card is the link: an overlay anchor names the recipe and covers
 * the card, while the copy above it is inert so a tap anywhere opens it. The
 * favourite control is a separate hit area above the overlay, so a tap on it
 * never opens the recipe.
 */
export function RecipeCard({ recipe, actions, headingId }: RecipeCardProps): ReactNode {
  const facts = recipeFacts(recipe);

  return (
    <article className="glass-card relative flex h-full flex-col px-4 py-2 sm:px-5 sm:py-4 lg:px-6 lg:py-5">
      <Link
        href={recipeHref(recipe.id)}
        aria-label={`Open ${recipe.title} recipe`}
        className="absolute inset-0 z-0 rounded-[16px] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accentInk"
      />
      <div className="pointer-events-none relative z-10">
        <h3
          id={headingId}
          tabIndex={headingId === undefined ? undefined : -1}
          className="type-card-title pr-12"
        >
          {recipe.title}
        </h3>
        <p className="type-meta text-secondaryInk">{recipe.summary}</p>
        <p className="type-figure-line mt-0.5 text-secondaryInk">{facts.figureLine}</p>
      </div>
      {actions !== undefined ? <div className="relative z-20 mt-2 flex items-start gap-2">{actions}</div> : null}
      <div className="absolute right-1 top-1 z-20">
        <FavoriteButton recipeId={recipe.id} title={recipe.title} plain />
      </div>
    </article>
  );
}
