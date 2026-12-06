import type { ReactNode } from 'react';

/**
 * The brewer's rule: a 1-unit brass rule with three engraved ticks (4/6/4,
 * 4 apart) at its right end. Decorative, hidden from assistive technology and
 * never used as a progress indicator.
 */
export function BrewersRule({ className }: { className?: string }): ReactNode {
  return (
    <span aria-hidden="true" className={['relative block h-3 w-full', className ?? ''].join(' ')}>
      <span className="absolute top-1/2 right-0 left-0 h-px -translate-y-1/2 bg-accentInk" />
      <span className="absolute top-1/2 right-0 h-1 w-px -translate-y-1/2 bg-accentInk" />
      <span className="absolute top-1/2 right-[5px] h-1.5 w-px -translate-y-1/2 bg-accentInk" />
      <span className="absolute top-1/2 right-[10px] h-1 w-px -translate-y-1/2 bg-accentInk" />
    </span>
  );
}
