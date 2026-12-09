'use client';

import { AppLink as Link } from '@/components/ui/AppLink';
import { useRouter } from 'next/navigation';
import type { ReactNode } from 'react';
import { useBrew, useHydrated, useStores } from '@/components/providers/AppProviders';
import { recipeHref } from '@/components/labels';
import { ButtonLink } from '@/components/ui/Button';
import { Icon } from '@/components/ui/Icon';
import { LoadingBlock } from '@/components/ui/Skeleton';
import { ActiveBrewPlate } from './ActiveBrewPlate';
import { AssemblyPanel } from './AssemblyPanel';
import { BrewControls } from './BrewControls';
import { ExtractionSpec } from './ExtractionSpec';
import { SessionHeader } from './SessionHeader';
import { StageQueue } from './StageQueue';

function EmptyBrew(): ReactNode {
  return (
    <div className="reading-column">
      <div className="glass-card p-4 sm:p-5 lg:p-6">
        <h1 className="type-recipe-title">No active brew</h1>
        <p className="mt-4 text-secondaryInk">
          Guided brews start from a recipe page. Open a recipe, check the dose, then choose “Start guided brew”.
        </p>
        <p className="mt-6">
          <ButtonLink href="/" variant="primary" icon="arrow-left">
            Explore recipes
          </ButtonLink>
        </p>
      </div>
    </div>
  );
}

function Notice({ tone, children }: { tone: 'muted' | 'error'; children: ReactNode }): ReactNode {
  return (
    <div role="status" className="glass-card mt-6 flex items-start gap-3 p-4">
      <Icon name="alert" className={`mt-1 shrink-0 ${tone === 'error' ? 'text-errorInk' : 'text-mutedInk'}`} />
      <div className="text-secondaryInk">{children}</div>
    </div>
  );
}

/** Client screen: reads the session from the store; the URL carries no recipe. */
export function BrewScreen(): ReactNode {
  const router = useRouter();
  const hydrated = useHydrated();
  const state = useBrew();
  const { brew, audio } = useStores();

  if (!hydrated) return <LoadingBlock label="Loading your brew session" />;

  if (state.phase === 'empty' || state.recipe === null || state.scaled === null) {
    return (
      <>
        {state.conflict === 'invalid_snapshot' ? (
          <Notice tone="error">
            The saved brew session could not be read and was discarded. Nothing else was changed.
          </Notice>
        ) : null}
        <EmptyBrew />
      </>
    );
  }

  const { recipe, scaled, timer } = state;
  const isPourOver = recipe.category === 'pour-over';
  const observer = state.ownership === 'observer';

  const finishCopy = isPourOver
    ? 'Check drawdown.'
    : 'Time check — stop at target weight. The timer cannot sense yield.';

  return (
    <article>
      <SessionHeader recipe={recipe} doseTenths={state.doseTenths ?? 0}>
        {state.restored ? (
          <p className="type-meta mt-2 text-mutedInk">Session restored from this browser.</p>
        ) : null}
      </SessionHeader>

      {observer ? (
        <Notice tone="muted">
          <p>
            This brew is owned by another tab. You can watch it here, but cues and controls are disabled in this
            tab.
          </p>
          <p className="mt-2">
            <button
              type="button"
              className="text-link text-accentInk underline"
              onClick={() => window.location.reload()}
            >
              Reload
            </button>
          </p>
        </Notice>
      ) : null}

      {state.locksUnsupported ? (
        <Notice tone="muted">
          This browser does not support Web Locks, so this session is not shared and is not saved if you close the
          tab.
        </Notice>
      ) : null}

      <div className="mt-8 grid gap-10 lg:grid-cols-12">
        <div className="lg:col-span-7">
          <ActiveBrewPlate state={state} />

          {state.phase === 'finished' ? (
            <p role="status" className="mt-6 text-secondaryInk">
              {finishCopy}
            </p>
          ) : null}

          {observer ? null : (
            <BrewControls
              state={state}
              onStart={() => {
                // The only place an AudioContext is created or resumed: a user gesture.
                audio.unlock();
                void brew.start();
              }}
              onPause={() => brew.pause()}
              onResume={() => {
                audio.unlock();
                brew.resume();
              }}
              onFinish={() => brew.finishEarly()}
              onReset={() => brew.reset()}
              onStartOver={() => brew.startOver()}
              onDismiss={() => brew.dismiss()}
              onBackToRecipe={() => router.push(recipeHref(recipe.id))}
            />
          )}

          <p className="type-meta mt-6 text-mutedInk">
            Cues are best-effort. A hidden, throttled or locked tab may not play them; the clock stays correct.
          </p>
        </div>

        <div className="flex flex-col gap-10 lg:col-span-5">
          {isPourOver ? (
            <StageQueue scaled={scaled} activeIndex={timer.stageIndex} />
          ) : (
            <ExtractionSpec scaled={scaled} />
          )}
          <AssemblyPanel items={recipe.assembly} />
          <p>
            <Link href={recipeHref(recipe.id)} className="text-link text-accentInk underline">
              Open the recipe page
            </Link>
          </p>
        </div>
      </div>
    </article>
  );
}
