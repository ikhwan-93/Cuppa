import { AppLink as Link } from '@/components/ui/AppLink';
import type { ReactNode } from 'react';

export function Wordmark(): ReactNode {
  return (
    <Link href="/" className="type-wordmark text-link text-ink">
      Cuppa
    </Link>
  );
}
