'use client';

import { useState, type ReactNode } from 'react';
import { EditorForm, type EditorMode } from '@/components/editor/EditorForm';
import { Button } from '@/components/ui/Button';
import { Dialog } from '@/components/ui/Dialog';
import type { AnyRecipe, CustomRecipe } from '@/core/model';

export interface RecipeEditorDialogProps {
  open: boolean;
  mode: EditorMode;
  source?: AnyRecipe;
  onClose: () => void;
  onSaved: (recipe: CustomRecipe) => void;
}

const TITLE: Record<EditorMode, string> = {
  add: 'Add recipe',
  edit: 'Edit recipe',
  duplicate: 'Duplicate recipe',
};

/**
 * Modal editor mounted in `/my-recipes` only. Escape, the backdrop path and
 * Cancel all run through the unsaved-draft guard.
 */
export function RecipeEditorDialog({
  open,
  mode,
  source,
  onClose,
  onSaved,
}: RecipeEditorDialogProps): ReactNode {
  const [dirty, setDirty] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);

  const requestClose = (): void => {
    if (dirty) {
      setConfirmOpen(true);
      return;
    }
    onClose();
  };

  return (
    <>
      <Dialog open={open} onClose={requestClose} title={TITLE[mode]} className="max-h-[90dvh] overflow-y-auto">
        <EditorForm
          // The dialog stays mounted, so the draft must be rebuilt whenever the
          // target changes; otherwise an edit would open on a stale blank draft.
          key={`${mode}:${source?.id ?? 'blank'}`}
          mode={mode}
          source={source}
          onCancel={requestClose}
          onDirtyChange={setDirty}
          onSaved={(recipe) => {
            setDirty(false);
            onSaved(recipe);
          }}
        />
      </Dialog>

      <Dialog
        open={confirmOpen}
        onClose={() => setConfirmOpen(false)}
        title="Discard this draft?"
        description="Your unsaved changes will be lost."
      >
        <div className="flex flex-wrap gap-4">
          <Button
            variant="destructive"
            icon="trash"
            onClick={() => {
              setConfirmOpen(false);
              setDirty(false);
              onClose();
            }}
          >
            Discard draft
          </Button>
          <Button variant="neutral" onClick={() => setConfirmOpen(false)}>
            Keep editing
          </Button>
        </div>
      </Dialog>
    </>
  );
}
