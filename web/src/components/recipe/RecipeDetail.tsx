'use client';

import { AppLink as Link } from '@/components/ui/AppLink';
import { useEffect, useRef, useState, type ReactNode } from 'react';
import { FavoriteButton } from '@/components/explorer/FavoriteButton';
import { ButtonLink } from '@/components/ui/Button';
import { toTenths } from '@/core/tenths';
import { scaleRecipe } from '@/core/scale';
import { isCustomRecipe, type AnyRecipe } from '@/core/model';
import { AssemblyList } from './AssemblyList';
import { AtAGlance } from './AtAGlance';
import { BrewFooter } from './BrewFooter';
import { PreparationList } from './PreparationList';
import { PourSchedule } from './PourSchedule';
import { ProvenanceDisclosure } from './ProvenanceDisclosure';
import { RecipeHeader } from './RecipeHeader';
import { ScaleCalculator } from './ScaleCalculator';
import { ShotSpec } from './ShotSpec';
import { doseRangeCopy, formatDose, parseDoseDraft, stepDose } from './dose';

export interface RecipeDetailProps {
  recipe: AnyRecipe;
  /** Duplicate is offered for curated recipes only. */
  allowDuplicate?: boolean;
}

export function RecipeDetail({ recipe, allowDuplicate = true }: RecipeDetailProps): ReactNode {
  const baseTenths = toTenths(recipe.doseGrams);
  const [draft, setDraft] = useState(() => formatDose(baseTenths));
  const [applied, setApplied] = useState(baseTenths);
  const [showError, setShowError] = useState(false);
  const inputRef = useRef<HTMLInputElement>(null);
  const adopted = useRef(false);

  const parsed = parseDoseDraft(draft, recipe.category);
  const valid = parsed.ok;
  const scaled = scaleRecipe(recipe, applied);
  const stale = !valid;

  const onDraft = (value: string): void => {
    setDraft(value);
    const next = parseDoseDraft(value, recipe.category);
    if (next.ok) {
      setApplied(next.tenths);
      setShowError(false);
    }
  };

  /**
   * A dose typed before this component hydrates stays in the field but never
   * reaches state, so the figures below would describe the base dose while the
   * field shows another number. Adopt whatever the field already holds, once.
   */
  useEffect(() => {
    if (adopted.current) return;
    adopted.current = true;
    const node = inputRef.current;
    if (node === null) return;
    const typed = node.value;
    if (typed === formatDose(baseTenths)) return;
    setDraft(typed);
    const next = parseDoseDraft(typed, recipe.category);
    if (next.ok) setApplied(next.tenths);
  }, [baseTenths, recipe.category]);

  const onStep = (direction: 1 | -1): void => {
    const next = stepDose(applied, direction, recipe.category);
    setApplied(next);
    setDraft(formatDose(next));
    setShowError(false);
  };

  const onReset = (): void => {
    setApplied(baseTenths);
    setDraft(formatDose(baseTenths));
    setShowError(false);
  };

  const error =
    !valid && showError
      ? parsed.reason === 'range'
        ? `Enter a dose between ${doseRangeCopy(recipe.category)}.`
        : `Enter a dose with at most one decimal, between ${doseRangeCopy(recipe.category)}.`
      : undefined;

  const blockedCopy = !valid
    ? 'Enter a valid dose to start.'
    : scaled.tooSmall
      ? 'This dose is too small for this recipe.'
      : null;

  const canStart = valid && !scaled.tooSmall;

  return (
    <article>
      <RecipeHeader
        recipe={recipe}
        actions={
          <div className="flex items-center gap-2">
            <FavoriteButton recipeId={recipe.id} title={recipe.title} />
            {allowDuplicate && !isCustomRecipe(recipe) ? (
              <ButtonLink
                href={`/my-recipes/new?from=${encodeURIComponent(recipe.id)}`}
                variant="neutral"
                icon="copy"
              >
                Duplicate
              </ButtonLink>
            ) : null}
          </div>
        }
      />

      <div className="mt-8 grid gap-10 lg:grid-cols-12">
        <div className="lg:col-span-7">
          <AtAGlance recipe={recipe} scaled={scaled} />
          {scaled.tooSmall ? (
            <p role="alert" className="mt-4 text-errorInk">
              This dose is too small for this recipe.
            </p>
          ) : null}
          <ScaleCalculator
            category={recipe.category}
            draft={draft}
            onDraft={onDraft}
            onStep={onStep}
            onReset={onReset}
            onBlur={() => setShowError(true)}
            error={error}
            stale={stale}
            canReset={applied !== baseTenths || draft !== formatDose(baseTenths)}
            inputRef={inputRef}
          />
        </div>

        <div className="flex flex-col gap-10 lg:col-span-5">
          <PreparationList items={recipe.preparation} />
          {recipe.category === 'pour-over' ? <PourSchedule scaled={scaled} /> : <ShotSpec scaled={scaled} />}
          <AssemblyList items={recipe.assembly} />
          {isCustomRecipe(recipe) ? null : <ProvenanceDisclosure provenance={recipe.provenance} />}
        </div>
      </div>

      <BrewFooter
        recipe={recipe}
        doseTenths={applied}
        canStart={canStart}
        blockedCopy={blockedCopy}
        onBlocked={() => {
          setShowError(true);
          inputRef.current?.focus();
        }}
      />

      <p className="mt-6">
        <Link href="/" className="text-link text-accentInk underline">
          Back to Explore
        </Link>
      </p>
    </article>
  );
}
