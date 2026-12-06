'use client';

import type { ReactNode } from 'react';
import { Button } from '@/components/ui/Button';
import { Dialog } from '@/components/ui/Dialog';

export interface ConfirmDiscardDialogProps {
  open: boolean;
  onCancel: () => void;
  onConfirm: () => void;
  title: string;
}

export function ConfirmDiscardDialog({
  open,
  onCancel,
  onConfirm,
  title,
}: ConfirmDiscardDialogProps): ReactNode {
  return (
    <Dialog
      open={open}
      onClose={onCancel}
      title="Reset this brew?"
      description={`Resetting discards the timer for “${title}”. The recipe and dose stay available.`}
    >
      <div className="flex flex-wrap gap-4">
        <Button variant="destructive" icon="rotate-ccw" onClick={onConfirm}>
          Reset brew
        </Button>
        <Button variant="neutral" onClick={onCancel}>
          Keep brewing
        </Button>
      </div>
    </Dialog>
  );
}
