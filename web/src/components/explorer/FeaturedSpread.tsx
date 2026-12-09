import { AppLink as Link } from '@/components/ui/AppLink';
import type { ReactNode } from 'react';
import { BrewersRule } from '@/components/ui/BrewersRule';
import { recipeHref } from '@/components/labels';
import type { CuratedRecipe } from '@/core/model';
import { BrewerIllustration } from './BrewerIllustration';
import { RecipeMeta } from './RecipeMeta';

export function FeaturedSpread({ recipe }: { recipe: CuratedRecipe }): ReactNode {
  return (
    <section aria-labelledby="featured-heading" className="glass-featured mb-8 p-4 sm:p-6 lg:p-8">
      <div className="relative grid items-start gap-6 lg:grid-cols-12 lg:gap-6">
        <div className="lg:col-span-5">
          <h2 id="featured-heading" className="type-recipe-title">
            <Link href={recipeHref(recipe.id)} className="text-link text-ink hover:text-accentInk">
              {recipe.title}
            </Link>
          </h2>
          <BrewersRule className="mt-4" />
          <p className="mt-4 text-secondaryInk">{recipe.summary}</p>
          <div className="mt-4">
            <RecipeMeta recipe={recipe} />
          </div>
        </div>
        <div className="lg:col-span-7">
          <BrewerIllustration className="aspect-[3/2] w-full" />
        </div>
      </div>
    </section>
  );
}
