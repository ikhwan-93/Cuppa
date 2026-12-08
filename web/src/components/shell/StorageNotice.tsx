'use client';

import { AppLink as Link } from '@/components/ui/AppLink';
import type { ReactNode } from 'react';
import { useLibrary } from '@/components/providers/AppProviders';
import { Icon } from '@/components/ui/Icon';

/**
 * Persistent storage notices. Copy is fixed by doc 03; recovery actions live
 * in Settings so the warning never destroys unreadable bytes on its own.
 */
export function StorageNotice(): ReactNode {
  const { status, blockedReason } = useLibrary();

  if (status === 'corrupt') {
    return (
      <div role="alert" className="glass-card mb-6 flex items-start gap-3 p-4">
        <Icon name="alert" className="mt-1 shrink-0 text-errorInk" />
        <p className="text-secondaryInk">
          Couldn&apos;t load your saved data.{' '}
          <Link href="/settings" className="text-link text-accentInk underline">
            Open Settings
          </Link>{' '}
          to download or reset it.
        </p>
      </div>
    );
  }

  if (status === 'unavailable') {
    return (
      <div role="status" className="glass-card mb-6 flex items-start gap-3 p-4">
        <Icon name="alert" className="mt-1 shrink-0 text-mutedInk" />
        <p className="text-secondaryInk">
          This browser is blocking storage, so nothing can be saved. Seeded recipes are still available, and
          scaling and the timer still work for this visit.
        </p>
      </div>
    );
  }

  if (blockedReason === 'locks_unsupported') {
    return (
      <div role="status" className="glass-card mb-6 flex items-start gap-3 p-4">
        <Icon name="alert" className="mt-1 shrink-0 text-mutedInk" />
        <p className="text-secondaryInk">
          This browser does not support Web Locks, so saving and import are disabled. You can still read, scale
          and export.
        </p>
      </div>
    );
  }

  return null;
}
