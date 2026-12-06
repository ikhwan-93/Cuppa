import Link from 'next/link';
import type { ComponentProps, ReactNode } from 'react';

export type AppLinkProps = ComponentProps<typeof Link>;

/**
 * `next/link` with viewport prefetching switched off.
 *
 * Prefetching issues an RSC request for every visible link. When a visitor
 * leaves the page while those requests are pending, the browser cancels them,
 * and WebKit reports each cancellation as an uncaught "due to access control
 * checks" error. This app is static and local-first — doc 03 requires no
 * runtime network for browsing seed data — so the requests buy nothing that
 * the navigation itself does not already fetch.
 *
 * A caller can still opt back in by passing `prefetch` explicitly.
 */
export function AppLink({ prefetch = false, ...rest }: AppLinkProps): ReactNode {
  return <Link prefetch={prefetch} {...rest} />;
}
