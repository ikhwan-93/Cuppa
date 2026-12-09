'use client';

import { AppLink as Link } from '@/components/ui/AppLink';
import { usePathname } from 'next/navigation';
import type { ReactNode } from 'react';

const LINKS: readonly { href: string; label: string }[] = [
  { href: '/', label: 'Explore' },
  { href: '/my-recipes', label: 'My recipes' },
  { href: '/settings', label: 'Settings' },
];

export function PrimaryNav(): ReactNode {
  const pathname = usePathname();

  return (
    <nav aria-label="Primary" className="glass-pill flex flex-wrap items-center gap-1 rounded-control p-1">
      {LINKS.map((link) => {
        const active =
          link.href === '/' ? pathname === '/' || pathname.startsWith('/recipes/') : pathname.startsWith(link.href);
        return (
          <Link
            key={link.href}
            href={link.href}
            aria-current={active ? 'page' : undefined}
            className={[
              'control-target inline-flex items-center rounded-control px-3 type-control',
              active ? 'bg-selected text-ink' : 'text-secondaryInk hover:bg-recessed',
            ].join(' ')}
          >
            {link.label}
          </Link>
        );
      })}
    </nav>
  );
}
