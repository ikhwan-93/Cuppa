import type { Metadata } from 'next';
import { Suspense, type ReactNode } from 'react';
import { CustomRecipeView } from '@/components/my-recipes/CustomRecipeView';
import { LoadingBlock } from '@/components/ui/Skeleton';

export const metadata: Metadata = {
  title: 'Recipe',
  robots: { index: false, follow: false },
};

export default function CustomRecipeViewPage(): ReactNode {
  return (
    <Suspense fallback={<LoadingBlock label="Loading your recipe" />}>
      <CustomRecipeView />
    </Suspense>
  );
}
