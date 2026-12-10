'use client';

import { AppLink as Link } from '@/components/ui/AppLink';
import { Icon } from '@/components/ui/Icon';
import { usePathname } from 'next/navigation';
import type { ReactNode } from 'react';

const LINKS: readonly { href: string; label: string; icon: 'compass' | 'book-open' | 'sliders' }[] = [
  { href: '/', label: 'Explore', icon: 'compass' },
  { href: '/my-recipes', label: 'My recipes', icon: 'book-open' },
  { href: '/settings', label: 'Settings', icon: 'sliders' },
];

/**
 * The primary navigation: a floating pill pinned to the bottom of the viewport
 * by `Shell`, about 76% of the screen wide as in the sample, with the icon
 * above its label.
 *
 * Selection is never colour alone (doc 01 §Color, Controls): the current item
 * takes the sample's glass oval and its icon sits in an accent disc, and that
 * disc (`.nav-check`) is the non-colour signal the audit pins. It is rendered
 * on every item and only toggled with `visibility`, so choosing a destination
 * can never change an item's width or reflow the bar.
 */
export function PrimaryNav(): ReactNode {
  const pathname = usePathname();

  return (
    <nav aria-label="Primary" className="glass-pill flex items-center justify-center gap-1 p-1">
      {LINKS.map((link) => {
        const active =
          link.href === '/' ? pathname === '/' || pathname.startsWith('/recipes/') : pathname.startsWith(link.href);
        return (
          <Link
            key={link.href}
            href={link.href}
            aria-current={active ? 'page' : undefined}
            className="nav-item rounded-chip"
          >
            <Icon name={link.icon} size={18} className={active ? 'text-ink' : 'text-mutedInk'} />
            <span>{link.label}</span>
          </Link>
        );
      })}
    </nav>
  );
}
