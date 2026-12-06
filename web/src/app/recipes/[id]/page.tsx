import type { Metadata } from 'next';
import { notFound } from 'next/navigation';
import type { ReactNode } from 'react';
import { RecipeDetail } from '@/components/recipe/RecipeDetail';
import { curatedRecipes, findCurated } from '@/core/catalog';

/** Only immutable seed slugs exist; anything else is a 404. */
export const dynamicParams = false;

export function generateStaticParams(): { id: string }[] {
  return curatedRecipes().map((recipe) => ({ id: recipe.id }));
}

export async function generateMetadata({
  params,
}: {
  params: Promise<{ id: string }>;
}): Promise<Metadata> {
  const { id } = await params;
  const recipe = findCurated(id);
  if (recipe === undefined) return { title: 'Recipe not found' };
  return { title: recipe.title, description: recipe.summary };
}

export default async function RecipePage({ params }: { params: Promise<{ id: string }> }): Promise<ReactNode> {
  const { id } = await params;
  const recipe = findCurated(id);
  if (recipe === undefined) notFound();
  return <RecipeDetail key={recipe.id} recipe={recipe} />;
}
