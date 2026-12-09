import type { Metadata, Viewport } from 'next';
import localFont from 'next/font/local';
import type { ReactNode } from 'react';
import { AppProviders } from '@/components/providers/AppProviders';
import { Shell } from '@/components/shell/Shell';
import { curatedIds } from '@/core/catalog';
import { siteMetadata } from './site-metadata';
import './globals.css';

const manrope = localFont({
  src: '../assets/fonts/manrope-latin.woff2',
  variable: '--font-manrope',
  display: 'swap',
  weight: '400 600',
  fallback: ['system-ui'],
});

/* Display family. The reference sets its wordmark, page title, recipe title,
   section heading and card title in a high-contrast serif; body, labels,
   figures and nav stay sans. Measured from the reference, not assumed. */
const playfair = localFont({
  src: '../assets/fonts/playfair-display-latin.woff2',
  variable: '--font-playfair',
  display: 'swap',
  weight: '400 600',
  fallback: ['Georgia', 'serif'],
});

export const metadata: Metadata = siteMetadata;

/**
 * `viewport-fit=cover` is what makes `env(safe-area-inset-*)` non-zero on a
 * notched phone; without it the sticky brew bar's bottom padding is dead code.
 * Zoom stays fully available: no `maximumScale`, no `userScalable`.
 */
export const viewport: Viewport = {
  width: 'device-width',
  initialScale: 1,
  viewportFit: 'cover',
};

export default function RootLayout({ children }: { children: ReactNode }): ReactNode {
  return (
    <html
      lang="en"
      suppressHydrationWarning
      className={`${manrope.variable} ${playfair.variable}`}
    >
      <body>
        <AppProviders curatedIds={curatedIds()}>
          <Shell>{children}</Shell>
        </AppProviders>
        <noscript>
          <p className="page-frame py-4 text-secondaryInk">
            Guided brewing, saving recipes and settings need JavaScript. The recipe pages still open without it.
          </p>
        </noscript>
      </body>
    </html>
  );
}
