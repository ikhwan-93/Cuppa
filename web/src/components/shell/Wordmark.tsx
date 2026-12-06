import { AppLink as Link } from '@/components/ui/AppLink';
import type { ReactNode } from 'react';

export function Wordmark(): ReactNode {
  return (
    <Link href="/" className="type-wordmark text-ink">
      Cuppa
    </Link>
  );
}
