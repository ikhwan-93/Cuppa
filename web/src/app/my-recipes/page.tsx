import type { Metadata } from 'next';
import type { ReactNode } from 'react';
import { MyRecipes } from '@/components/my-recipes/MyRecipes';

export const metadata: Metadata = {
  title: 'My recipes',
  robots: { index: false, follow: false },
};

export default function MyRecipesPage(): ReactNode {
  return <MyRecipes />;
}
