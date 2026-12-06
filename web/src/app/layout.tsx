import type { Metadata, Viewport } from 'next';
import localFont from 'next/font/local';
import Script from 'next/script';
import type { ReactNode } from 'react';
import { AppProviders } from '@/components/providers/AppProviders';
import { Shell } from '@/components/shell/Shell';
import { curatedIds } from '@/core/catalog';
import './globals.css';

const playfair = localFont({
  src: '../assets/fonts/playfair-display-latin.woff2',
  variable: '--font-playfair',
  display: 'swap',
  weight: '500 600',
  fallback: ['Georgia'],
});

const manrope = localFont({
  src: '../assets/fonts/manrope-latin.woff2',
  variable: '--font-manrope',
  display: 'swap',
  weight: '400 600',
  fallback: ['system-ui'],
});

const plexMono = localFont({
  src: '../assets/fonts/ibm-plex-mono-500-latin.woff2',
  variable: '--font-plex-mono',
  display: 'swap',
  weight: '500',
  fallback: ['ui-monospace'],
});

export const metadata: Metadata = {
  title: {
    default: 'Cuppa',
    template: '%s · Cuppa',
  },
  description: 'A recipe book and bench-side guide for home brewers who weigh what they pour.',
};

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

/**
 * Reads only the known theme enum before first paint. Never throws, never
 * writes storage, and falls back to the system preference on any failure.
 */
const themeBootstrap = `(function(){var t='system';try{var r=window.localStorage.getItem('cuppa.settings.v1');if(r){var p=JSON.parse(r);if(p&&(p.theme==='light'||p.theme==='dark'||p.theme==='system')){t=p.theme;}}}catch(e){}
var d=t==='dark'||(t==='system'&&typeof window.matchMedia==='function'&&window.matchMedia('(prefers-color-scheme: dark)').matches);
var root=document.documentElement;root.setAttribute('data-theme',d?'dark':'light');root.style.colorScheme=d?'dark':'light';})();`;

export default function RootLayout({ children }: { children: ReactNode }): ReactNode {
  return (
    <html
      lang="en"
      suppressHydrationWarning
      className={`${playfair.variable} ${manrope.variable} ${plexMono.variable}`}
    >
      <body>
        <Script id="cuppa-theme-bootstrap" strategy="beforeInteractive">
          {themeBootstrap}
        </Script>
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
