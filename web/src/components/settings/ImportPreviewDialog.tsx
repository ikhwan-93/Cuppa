'use client';

import type { ReactNode } from 'react';
import { Button } from '@/components/ui/Button';
import { Dialog } from '@/components/ui/Dialog';
import type { ImportPreview } from '@/core/backup';

export interface ImportPreviewDialogProps {
  open: boolean;
  preview: ImportPreview | null;
  committing: boolean;
  error: string | null;
  onCancel: () => void;
  onConfirm: () => void;
}

/** Counts only; unresolved favorites are reported as a count, never as raw ids. */
export function ImportPreviewDialog({
  open,
  preview,
  committing,
  error,
  onCancel,
  onConfirm,
}: ImportPreviewDialogProps): ReactNode {
  return (
    <Dialog
      open={open}
      onClose={onCancel}
      title="Import this backup?"
      description="Nothing is written until you confirm."
    >
      {preview === null ? null : (
        <dl className="divide-y divide-hairline">
          {[
            ['Recipes added', preview.added.length],
            ['Recipes replaced by a newer version', preview.replaced.length],
            ['Local version kept', preview.kept.length],
            ['Favorites added', preview.favoritesAdded.length],
            ['Favorites skipped (unknown recipe)', preview.favoritesSkipped.length],
          ].map(([label, count]) => (
            <div key={String(label)} className="flex items-baseline justify-between gap-4 py-3">
              <dt className="text-secondaryInk">{label}</dt>
              <dd className="figure">{count}</dd>
            </div>
          ))}
        </dl>
      )}

      {error !== null ? (
        <p role="alert" className="mt-4 text-errorInk">
          {error}
        </p>
      ) : null}

      <div className="mt-6 flex flex-wrap gap-4">
        <Button variant="primary" icon="check" disabled={committing || preview === null} onClick={onConfirm}>
          {committing ? 'Importing…' : 'Import'}
        </Button>
        <Button variant="neutral" onClick={onCancel} disabled={committing}>
          Cancel
        </Button>
      </div>
    </Dialog>
  );
}
