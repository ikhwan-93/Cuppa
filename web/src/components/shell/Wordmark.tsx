import Link from 'next/link';
import type { ReactNode } from 'react';

export function Wordmark(): ReactNode {
  return (
    <Link href="/" className="type-wordmark text-ink">
      Cuppa
    </Link>
  );
}
