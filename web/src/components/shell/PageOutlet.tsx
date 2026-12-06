import type { ReactNode } from 'react';

export function PageOutlet({ children }: { children: ReactNode }): ReactNode {
  return (
    <main id="main" tabIndex={-1} className="page-frame flex-1 py-6 sm:py-8">
      {children}
    </main>
  );
}
