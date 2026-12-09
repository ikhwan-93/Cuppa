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
      <header className="glass-bar glass-edge-b sticky top-0 z-30">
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
