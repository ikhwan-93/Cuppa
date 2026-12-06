import type { Metadata } from 'next';
import type { ReactNode } from 'react';
import { BrewScreen } from '@/components/brew/BrewScreen';

export const metadata: Metadata = {
  title: 'Brew',
  robots: { index: false, follow: false },
};

export default function BrewPage(): ReactNode {
  return <BrewScreen />;
}
