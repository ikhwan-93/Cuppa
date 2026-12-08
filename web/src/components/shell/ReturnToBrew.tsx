'use client';

import { AppLink as Link } from '@/components/ui/AppLink';
import { usePathname } from 'next/navigation';
import type { ReactNode } from 'react';
import { useBrew } from '@/components/providers/AppProviders';
import { Icon } from '@/components/ui/Icon';

/** Persistent return action, shown only while a session is running or paused. */
export function ReturnToBrew(): ReactNode {
  const pathname = usePathname();
  const brew = useBrew();

  if (brew.phase !== 'running' && brew.phase !== 'paused') return null;
  if (pathname === '/brew') return null;

  return (
    <Link
      href="/brew"
      className="btn btn-neutral ml-auto"
      aria-label={`Return to brew: ${brew.recipe?.title ?? 'active session'}`}
    >
      <Icon name="clock" />
      Return to brew
    </Link>
  );
}
