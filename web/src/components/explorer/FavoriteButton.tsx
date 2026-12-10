'use client';

import { useState, type ReactNode } from 'react';
import { useLibrary, useStores } from '@/components/providers/AppProviders';
import { Icon } from '@/components/ui/Icon';

const REFUSAL_COPY: Record<string, string> = {
  unavailable: 'Saving is unavailable in this browser session.',
  locks_unsupported: 'Saving is disabled because this browser has no Web Locks.',
  corrupt: 'Could not save: your saved data could not be read.',
  conflict: 'This recipe changed in another tab. Reload before saving.',
  quota_exceeded: 'This browser ran out of storage space. Nothing was changed.',
  storage_failed: 'Could not save. Nothing was changed.',
  limit_exceeded: 'The library is full. Delete a recipe before adding another.',
};

export interface FavoriteButtonProps {
  recipeId: string;
  title: string;
  /** A bare icon with its 48-unit hit area, for use over a card's corner. */
  plain?: boolean;
}

/** Separate hit area from the card link; state is announced through the label. */
export function FavoriteButton({ recipeId, title, plain = false }: FavoriteButtonProps): ReactNode {
  const { library } = useStores();
  const state = useLibrary();
  const [message, setMessage] = useState<string | null>(null);

  const favorite = state.library.favoriteIds.includes(recipeId);

  return (
    <div className="flex flex-col items-end">
      <button
        type="button"
        className={plain ? 'btn-plain' : 'btn btn-neutral btn-icon'}
        aria-pressed={favorite}
        aria-label={favorite ? `Remove ${title} from favorites` : `Add ${title} to favorites`}
        disabled={!state.canWrite}
        onClick={() => {
          void library.toggleFavorite(recipeId).then((result) => {
            setMessage(result.ok ? null : (REFUSAL_COPY[result.reason] ?? 'Could not save.'));
          });
        }}
      >
        <Icon name="heart" filled={favorite} className={favorite ? 'text-accentInk' : undefined} />
      </button>
      {message !== null ? (
        <p role="alert" className="type-meta mt-2 max-w-48 text-right text-errorInk">
          {message}
        </p>
      ) : null}
    </div>
  );
}
