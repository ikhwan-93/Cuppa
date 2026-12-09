import type { ReactNode } from 'react';
import { LiveAnnouncer } from './LiveAnnouncer';
import { PageOutlet } from './PageOutlet';
import { PrimaryNav } from './PrimaryNav';
import { ReturnToBrew } from './ReturnToBrew';
import { SkipLink } from './SkipLink';
import { Wordmark } from './Wordmark';

export function Shell({ children }: { children: ReactNode }): ReactNode {
  return (
    <div className="app-shell">
      <SkipLink />
      {/* The reference's top band is bare canvas: no glass slab, no rim, no
          shadow — the wordmark sits directly on the gradient. So this header is
          in the page flow, not sticky. Persistent navigation is the floating
          pill, which is the one piece of chrome the reference keeps on top. */}
      <header>
        <div className="page-frame flex min-h-16 flex-wrap items-center gap-x-8 gap-y-2 py-2">
          <Wordmark />
          <ReturnToBrew />
        </div>
      </header>
      <div className="nav-frame">
        <PageOutlet>{children}</PageOutlet>
      </div>
      <LiveAnnouncer />
      {/* The primary nav floats over the viewport bottom; `.nav-frame` reserves
          `--nav-bar-reserve` so nothing rests underneath it. */}
      <div className="nav-bar-anchor">
        <PrimaryNav />
      </div>
    </div>
  );
}
