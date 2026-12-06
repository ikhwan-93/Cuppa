import type { Metadata } from 'next';
import { Suspense, type ReactNode } from 'react';
import { NewRecipeEditor } from '@/components/editor/NewRecipeEditor';
import { LoadingBlock } from '@/components/ui/Skeleton';
import { curatedRecipes } from '@/core/catalog';

export const metadata: Metadata = {
  title: 'Add recipe',
  robots: { index: false, follow: false },
};

export default function NewRecipePage(): ReactNode {
  return (
    <Suspense fallback={<LoadingBlock label="Loading the recipe editor" />}>
      <NewRecipeEditor curated={curatedRecipes()} />
    </Suspense>
  );
}
