import { AppLink as Link } from '@/components/ui/AppLink';
import type { ReactNode } from 'react';

export default function NotFound(): ReactNode {
  return (
    <div className="reading-column">
      <h1 className="type-recipe-title">Page not found</h1>
      <p className="mt-4 text-secondaryInk">
        This address does not match a recipe or a page in Cuppa.
      </p>
      <p className="mt-6">
        <Link href="/" className="btn btn-primary">
          Back to Explore
        </Link>
      </p>
    </div>
  );
}
