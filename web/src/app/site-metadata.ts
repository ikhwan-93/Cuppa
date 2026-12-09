import type { Metadata } from 'next';

export const SITE_TITLE = 'Cuppa';
export const SITE_DESCRIPTION =
  'A recipe book and bench-side guide for home brewers who weigh what they pour.';

/**
 * Shared metadata, kept out of `layout.tsx` so it can be asserted without
 * loading fonts or React. `metadataBase` makes the file-convention
 * `opengraph-image.png` resolve to an absolute URL for link previews.
 */
export const siteMetadata: Metadata = {
  metadataBase: new URL('https://cuppa-nine.vercel.app'),
  title: {
    default: SITE_TITLE,
    template: `%s · ${SITE_TITLE}`,
  },
  description: SITE_DESCRIPTION,
  openGraph: {
    type: 'website',
    siteName: SITE_TITLE,
    title: SITE_TITLE,
    description: SITE_DESCRIPTION,
    url: '/',
    locale: 'en_US',
  },
  twitter: {
    card: 'summary_large_image',
    title: SITE_TITLE,
    description: SITE_DESCRIPTION,
  },
};
