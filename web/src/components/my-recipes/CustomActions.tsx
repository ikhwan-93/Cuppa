'use client';

import { useState, type ReactNode } from 'react';
import { useStores } from '@/components/providers/AppProviders';
import { isModifiedClick } from '@/components/library/clicks';
import { refusalCopy } from '@/components/library/refusal';
import { Button, ButtonLink } from '@/components/ui/Button';
import { Dialog } from '@/components/ui/Dialog';
import type { CustomRecipe } from '@/core/model';

export interface CustomActionsProps {
  recipe: CustomRecipe;
  /** Opens the modal editor; the link itself still works without JS. */
  onEdit: (recipe: CustomRecipe) => void;
  onDeleted: (id: string) => void;
}

export function CustomActions({ recipe, onEdit, onDeleted }: CustomActionsProps): ReactNode {
  const { library } = useStores();
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const [deleting, setDeleting] = useState(false);

  const remove = async (): Promise<void> => {
    if (deleting) return;
    setDeleting(true);
    setMessage(null);
    try {
      const result = await library.deleteCustom(recipe.id);
      if (!result.ok) {
        setMessage(refusalCopy(result.reason));
        return;
      }
      setConfirmOpen(false);
      onDeleted(recipe.id);
    } finally {
      setDeleting(false);
    }
  };

  return (
    <div className="flex flex-col items-end">
      <div className="flex items-start gap-2">
        <ButtonLink
          href={`/my-recipes/edit?id=${encodeURIComponent(recipe.id)}`}
          variant="neutral"
          iconOnly
          icon="pencil"
          aria-label={`Edit ${recipe.title}`}
          onClick={(event) => {
            if (isModifiedClick(event)) return;
            event.preventDefault();
            onEdit(recipe);
          }}
        />
        <Button
          variant="neutral"
          iconOnly
          icon="trash"
          aria-label={`Delete ${recipe.title}`}
          onClick={() => setConfirmOpen(true)}
        />
      </div>

      {message !== null ? (
        <p role="alert" className="type-meta mt-2 max-w-48 text-right text-errorInk">
          {message}
        </p>
      ) : null}

      <Dialog
        open={confirmOpen}
        onClose={() => setConfirmOpen(false)}
        title={`Delete “${recipe.title}”?`}
        description="This removes the recipe and its favorite mark from this browser. Export a backup first if you want to keep it."
      >
        <div className="flex flex-wrap gap-4">
          <Button variant="destructive" icon="trash" disabled={deleting} onClick={() => void remove()}>
            {deleting ? 'Deleting…' : 'Delete recipe'}
          </Button>
          <Button variant="neutral" onClick={() => setConfirmOpen(false)}>
            Keep recipe
          </Button>
        </div>
      </Dialog>
    </div>
  );
}
