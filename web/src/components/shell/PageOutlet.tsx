import type { ReactNode } from 'react';

export function PageOutlet({ children }: { children: ReactNode }): ReactNode {
  return (
    <main id="main" tabIndex={-1} className="page-frame flex-1 pt-2 pb-6 sm:pt-3 sm:pb-8">
      {children}
    </main>
  );
}
