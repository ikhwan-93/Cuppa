import type { ReactNode } from 'react';

/**
 * Original monochrome brewer profile for the featured plate: a cone dripper
 * over a server, with a paper contour and hand-set scale ticks. Decorative.
 */
export function BrewerIllustration({ className }: { className?: string }): ReactNode {
  return (
    <svg
      viewBox="0 0 300 200"
      role="presentation"
      aria-hidden="true"
      focusable="false"
      className={['text-ink', className ?? ''].filter((value) => value !== '').join(' ')}
    >
      <g fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinejoin="round">
        {/* Paper contour */}
        <path
          className="text-hairline"
          d="M82 34h136l-34 76h-68L82 34Z M104 122h92l10 54H94l10-54Z"
        />
        {/* Cone */}
        <path d="M90 40h120l-33 70h-54L90 40Z" />
        <path d="M108 58h84" />
        {/* Collar */}
        <path d="M124 110h52v10h-52z" />
        {/* Server */}
        <path d="M112 124h76l10 52H102l10-52Z" />
        <path d="M196 134h14a8 8 0 0 1 8 8v10a8 8 0 0 1-8 8h-10" />
      </g>
      {/* Hand-set scale ticks */}
      <g stroke="currentColor" strokeWidth="1.5" strokeLinecap="round">
        <path d="M70 186h160" />
        <path d="M80 181v5M100 181v5M120 181v5M140 181v5M160 181v5M180 181v5M200 181v5M220 181v5" />
        <path d="M90 178v8M130 178v8M170 178v8M210 178v8" />
      </g>
    </svg>
  );
}
