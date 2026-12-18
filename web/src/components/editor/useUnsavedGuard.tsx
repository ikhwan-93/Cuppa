'use client';

import { useRouter } from 'next/navigation';
import { useEffect, useState } from 'react';
import { Dialog } from '@/components/ui/Dialog';
import { Button } from '@/components/ui/Button';

export interface UnsavedGuard {
  pendingHref: string | null;
  confirm: () => void;
  cancel: () => void;
  /** Routes a programmatic navigation through the same confirmation as a link. */
  request: (href: string) => void;
}

/**
 * Guards in-app link navigation while a draft is dirty. Document unload is
 * covered by `beforeunload`; no popstate trap is installed.
 */
export function useUnsavedGuard(dirty: boolean): UnsavedGuard {
  const router = useRouter();
  const [pendingHref, setPendingHref] = useState<string | null>(null);

  useEffect(() => {
    if (!dirty) return;

    const onClick = (event: MouseEvent): void => {
      if (event.defaultPrevented || event.button !== 0) return;
      if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
      const target = event.target;
      if (!(target instanceof Element)) return;
      const anchor = target.closest('a[href]');
      if (!(anchor instanceof HTMLAnchorElement)) return;
      if (anchor.target !== '' && anchor.target !== '_self') return;
      if (anchor.hasAttribute('download')) return;

      const url = new URL(anchor.href, window.location.href);
      if (url.origin !== window.location.origin) return;
      if (url.pathname === window.location.pathname && url.search === window.location.search) return;

      event.preventDefault();
      setPendingHref(`${url.pathname}${url.search}${url.hash}`);
    };

    document.addEventListener('click', onClick, true);
    return () => document.removeEventListener('click', onClick, true);
  }, [dirty]);

  return {
    pendingHref,
    confirm: () => {
      const href = pendingHref;
      setPendingHref(null);
      if (href !== null) router.push(href);
    },
    cancel: () => setPendingHref(null),
    // A button-driven route change never fires the anchor listener above, so a
    // dirty draft would be discarded with no prompt. Callers that navigate in
    // code route through here instead of calling `router.push` directly.
    request: (href: string) => {
      if (!dirty) {
        router.push(href);
        return;
      }
      setPendingHref(href);
    },
  };
}

export function UnsavedGuardDialog({ guard }: { guard: UnsavedGuard }): React.ReactNode {
  return (
    <Dialog
      open={guard.pendingHref !== null}
      onClose={guard.cancel}
      title="Leave without saving?"
      description="Your unsaved changes will be lost."
    >
      <div className="flex flex-wrap gap-4">
        <Button variant="destructive" icon="arrow-left" onClick={guard.confirm}>
          Leave page
        </Button>
        <Button variant="neutral" onClick={guard.cancel}>
          Keep editing
        </Button>
      </div>
    </Dialog>
  );
}
