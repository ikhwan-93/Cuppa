import type { Metadata } from 'next';
import { Suspense, type ReactNode } from 'react';
import { EditRecipeEditor } from '@/components/editor/EditRecipeEditor';
import { LoadingBlock } from '@/components/ui/Skeleton';

export const metadata: Metadata = {
  title: 'Edit recipe',
  robots: { index: false, follow: false },
};

export default function EditRecipePage(): ReactNode {
  return (
    <Suspense fallback={<LoadingBlock label="Loading the recipe editor" />}>
      <EditRecipeEditor />
    </Suspense>
  );
}
