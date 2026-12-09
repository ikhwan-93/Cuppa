'use client';

import { AppLink as Link } from '@/components/ui/AppLink';
import { Icon } from '@/components/ui/Icon';
import { usePathname } from 'next/navigation';
import type { ReactNode } from 'react';

const LINKS: readonly { href: string; label: string }[] = [
  { href: '/', label: 'Explore' },
  { href: '/my-recipes', label: 'My recipes' },
  { href: '/settings', label: 'Settings' },
];

/**
 * The primary navigation: a floating pill bar pinned to the bottom of the
 * viewport by `Shell`. Doc 01 §spacing makes the nav bar a pill (`navBar`
 * 999) and this component makes each item a pill inside it (`chip` 999).
 *
 * Selection is never colour alone (doc 01 §Color, Controls): the current item
 * takes the `selected` fill plus an `accentInk` inset ring drawn INSIDE the
 * glass rim, and shows the `check` glyph. The check's 18x18 box is rendered
 * on EVERY item and only toggled with `visibility`, so choosing a destination
 * can never change an item's width or reflow the bar.
 */
export function PrimaryNav(): ReactNode {
  const pathname = usePathname();

  return (
    <nav aria-label="Primary" className="glass-pill flex flex-wrap items-center justify-center gap-1 p-1">
      {LINKS.map((link) => {
        const active =
          link.href === '/' ? pathname === '/' || pathname.startsWith('/recipes/') : pathname.startsWith(link.href);
        return (
          <Link
            key={link.href}
            href={link.href}
            aria-current={active ? 'page' : undefined}
            className="nav-item control-target inline-flex items-center gap-2 rounded-chip px-2 type-control sm:px-3"
          >
            {link.label}
            <Icon name="check" className={`text-accentInk ${active ? '' : 'invisible'}`} />
          </Link>
        );
      })}
    </nav>
  );
}
