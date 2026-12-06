'use client';

import type { ReactNode } from 'react';
import { useAnnouncement } from '@/components/providers/AppProviders';

/** Polite live region: stage, pause/resume and completion only. */
export function LiveAnnouncer(): ReactNode {
  const message = useAnnouncement();
  return (
    <div role="status" aria-live="polite" aria-atomic="true" className="sr-only">
      {message}
    </div>
  );
}
