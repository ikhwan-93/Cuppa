import { AppLink as Link } from '@/components/ui/AppLink';
import { Icon } from '@/components/ui/Icon';
import type { ReactNode } from 'react';
import { recipeHref } from '@/components/labels';
import type { CuratedRecipe } from '@/core/model';
import { BrewerIllustration } from './BrewerIllustration';
import { recipeFacts } from './facts';

export interface FeaturedSpreadProps {
  recipe: CuratedRecipe;
  /** Start a brew at the recipe's own dose, as the sample's `Start Brew` does. */
  onStart?: () => void;
}

/**
 * The sample's featured card: title and chip at the top left, the brewer art
 * floating right, four figures divided by hairlines, then the ratio line and
 * the start action.
 *
 * The whole card is the link, like the list cards: the overlay anchor names
 * the recipe so the title needs no 48-unit inline link box of its own, which
 * is what keeps the card at the sample's height. The start control sits above
 * the overlay.
 */
export function FeaturedSpread({ recipe, onStart }: FeaturedSpreadProps): ReactNode {
  const facts = recipeFacts(recipe);
  const figures = [
    { value: facts.dose, label: 'Coffee' },
    { value: facts.water ?? '—', label: 'Water' },
    { value: facts.ice ?? '—', label: 'Ice' },
    { value: facts.time, label: 'Time' },
  ];

  return (
    <section aria-labelledby="featured-heading" className="glass-featured relative p-4 sm:p-5 lg:p-6">
      <Link
        href={recipeHref(recipe.id)}
        aria-label={`Open ${recipe.title} recipe`}
        className="absolute inset-0 z-0 rounded-[24px] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accentInk"
      />
      <div className="pointer-events-none relative z-10 flex items-start gap-3 sm:gap-4">
        <div className="min-w-0 flex-1">
          <h2 id="featured-heading" className="type-recipe-title">
            {recipe.title}
          </h2>

          <p className="mt-2 inline-flex max-w-full items-center rounded-chip border border-controlLine px-3 py-0.5 type-meta text-secondaryInk">
            {facts.chip}
          </p>

          <ul className="mt-3 flex items-start gap-2 sm:gap-3">
            {figures.map((figure, index) => (
              <li
                key={figure.label}
                className={index === 0 ? 'min-w-0 flex-1' : 'min-w-0 flex-1 border-l border-hairline pl-2 sm:pl-3'}
              >
                <p className="type-figure-sm whitespace-nowrap text-ink">{figure.value}</p>
                <p className="type-label mt-0.5 text-mutedInk">{figure.label}</p>
              </li>
            ))}
          </ul>
        </div>

        <BrewerIllustration className="w-[24%] max-w-[120px] shrink-0 self-start" />
      </div>

      <div className="relative z-10 mt-2 flex items-center justify-between gap-2">
        <p className="min-w-0 type-meta text-secondaryInk">{facts.metaLine}</p>
        {onStart === undefined ? null : (
          <button type="button" className="btn-featured shrink-0" onClick={onStart}>
            <Icon name="clock" size={18} />
            Start brew
          </button>
        )}
      </div>
    </section>
  );
}
