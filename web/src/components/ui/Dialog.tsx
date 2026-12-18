'use client';

import { useEffect, useId, useRef, type ReactNode, type RefObject } from 'react';

export interface DialogProps {
  open: boolean;
  /** Called for Escape, the backdrop close path and explicit Cancel. */
  onClose: () => void;
  title: string;
  description?: string;
  children: ReactNode;
  /** Explicit trigger to restore focus to; defaults to the previous focus. */
  returnFocusRef?: RefObject<HTMLElement | null>;
  className?: string;
}

/**
 * Native `<dialog>` modal: real focus trap, Escape handling and focus restore.
 * Escape is routed through `onClose` so a parent can guard unsaved drafts.
 */
export function Dialog({
  open,
  onClose,
  title,
  description,
  children,
  returnFocusRef,
  className,
}: DialogProps): ReactNode {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const previousFocus = useRef<HTMLElement | null>(null);
  const titleId = useId();
  const descriptionId = `${titleId}-description`;

  useEffect(() => {
    const dialog = dialogRef.current;
    if (dialog === null) return;
    if (open && !dialog.open) {
      previousFocus.current = document.activeElement instanceof HTMLElement ? document.activeElement : null;
      dialog.showModal();
      dialog.querySelector<HTMLElement>('[data-dialog-heading]')?.focus();
      return;
    }
    if (!open && dialog.open) dialog.close();
  }, [open]);

  useEffect(() => {
    if (open) return;
    const target = returnFocusRef?.current ?? previousFocus.current;
    if (target === null || target === undefined) return;
    target.focus();
  }, [open, returnFocusRef]);

  return (
    <dialog
      ref={dialogRef}
      className={[
        'glass-overlay dialog-wash dialog-enter m-auto w-[min(560px,calc(100vw-32px))] p-6 text-ink',
        className ?? '',
      ]
        .filter((value) => value !== '')
        .join(' ')}
      aria-labelledby={titleId}
      aria-describedby={description === undefined ? undefined : descriptionId}
      onCancel={(event) => {
        event.preventDefault();
        onClose();
      }}
      onClose={() => {
        if (open) onClose();
      }}
      // The documented contract promises Escape, the backdrop and Cancel all
      // reach `onClose`; `showModal()` alone does not make the backdrop
      // dismissible, so a tap on the wash is routed here. Clicks inside the
      // dialog bubble from children, so only a direct hit on the dialog element
      // counts as the backdrop.
      onClick={(event) => {
        if (event.target === dialogRef.current) onClose();
      }}
    >
      <h2 id={titleId} data-dialog-heading tabIndex={-1} className="type-section">
        {title}
      </h2>
      {description !== undefined ? (
        <p id={descriptionId} className="mt-2 text-secondaryInk">
          {description}
        </p>
      ) : null}
      <div className="mt-6">{children}</div>
    </dialog>
  );
}
