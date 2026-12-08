'use client';

import { useRef, useState, type ChangeEvent, type ReactNode } from 'react';
import { useLibrary, useStores } from '@/components/providers/AppProviders';
import { refusalCopy } from '@/components/library/refusal';
import { Button } from '@/components/ui/Button';
import { Dialog } from '@/components/ui/Dialog';
import { Icon } from '@/components/ui/Icon';
import { MAX_BACKUP_BYTES, exportBackup, prepareImport, type ImportPreview } from '@/core/backup';
import type { Issue } from '@/core/errors';
import { parseImportBytes } from '@/core/validate';
import { ImportPreviewDialog } from './ImportPreviewDialog';

function importErrorCopy(issues: readonly Issue[]): string {
  const code = issues[0]?.code;
  switch (code) {
    case 'invalid_json':
      return 'That file is not valid JSON, so nothing was imported.';
    case 'too_large':
      return 'That file is larger than 2 MiB, so nothing was imported.';
    case 'unsupported_version':
      return 'That backup uses a version this app does not support.';
    default:
      return 'That file is not a Cuppa backup, so nothing was imported.';
  }
}

function download(fileName: string, contents: string, type: string): void {
  const blob = new Blob([contents], { type });
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = fileName;
  document.body.append(anchor);
  anchor.click();
  anchor.remove();
  // Revoke on the next task so the download has started.
  setTimeout(() => URL.revokeObjectURL(url), 0);
}

export function BackupSection(): ReactNode {
  const { library, curatedIds } = useStores();
  const state = useLibrary();
  const inputRef = useRef<HTMLInputElement>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [pending, setPending] = useState<{ preview: ImportPreview; revision: number } | null>(null);
  const [committing, setCommitting] = useState(false);
  const [dialogError, setDialogError] = useState<string | null>(null);
  const [resetOpen, setResetOpen] = useState(false);

  const exportNow = (): void => {
    const result = exportBackup(state.library, curatedIds, new Date().toISOString());
    if (!result.ok) {
      setMessage('Export failed: the backup would be larger than 2 MiB. Delete a recipe and try again.');
      return;
    }
    download(result.value.fileName, result.value.json, 'application/json');
    setMessage(`Saved ${result.value.fileName}.`);
  };

  const onFile = async (event: ChangeEvent<HTMLInputElement>): Promise<void> => {
    const file = event.target.files?.[0];
    // Clear the input so the same file can be selected again.
    event.target.value = '';
    if (file === undefined) return;
    setMessage(null);

    if (file.size > MAX_BACKUP_BYTES) {
      setMessage('That file is larger than 2 MiB, so nothing was imported.');
      return;
    }

    const bytes = new Uint8Array(await file.arrayBuffer());
    if (bytes.byteLength > MAX_BACKUP_BYTES) {
      setMessage('That file is larger than 2 MiB, so nothing was imported.');
      return;
    }

    const parsed = parseImportBytes(bytes);
    if (!parsed.ok) {
      setMessage(importErrorCopy(parsed.issues));
      return;
    }

    const prepared = prepareImport(state.library, parsed.value, curatedIds);
    if (!prepared.ok) {
      setMessage('Import refused: the merged library would exceed the supported limits.');
      return;
    }

    setDialogError(null);
    setPending({ preview: prepared.value, revision: state.library.revision });
  };

  const commit = async (): Promise<void> => {
    if (pending === null || committing) return;
    setCommitting(true);
    setDialogError(null);
    try {
      const result = await library.commitImport(pending.preview, pending.revision);
      if (!result.ok) {
        setDialogError(
          result.reason === 'conflict'
            ? 'Your library changed in another tab. Cancel and import again to preview the new state.'
            : refusalCopy(result.reason),
        );
        return;
      }
      setPending(null);
      setMessage('Import complete.');
    } finally {
      setCommitting(false);
    }
  };

  const resetLocalData = async (): Promise<void> => {
    const result = await library.resetLocalData();
    setResetOpen(false);
    setMessage(result.ok ? 'Local data was reset.' : refusalCopy(result.reason));
  };

  return (
    <section aria-labelledby="backup-heading" className="glass-card p-4 sm:p-5 lg:p-6">
      <h2 id="backup-heading" className="type-section">
        Backup
      </h2>
      <p className="mt-2 text-secondaryInk">
        A backup contains your custom recipes and favorites as JSON. Nothing is uploaded.
      </p>

      <div className="mt-4 flex flex-wrap gap-4">
        <Button variant="neutral" icon="download" onClick={exportNow}>
          Export backup
        </Button>
        <Button
          variant="neutral"
          icon="upload"
          disabled={!state.canWrite}
          onClick={() => inputRef.current?.click()}
        >
          Import backup
        </Button>
        <input
          ref={inputRef}
          type="file"
          accept=".json,application/json"
          className="sr-only"
          aria-label="Choose a backup file"
          onChange={(event) => void onFile(event)}
        />
      </div>

      {!state.canWrite && state.status === 'ready' ? (
        <p className="type-meta mt-3 flex items-start gap-2 text-mutedInk">
          <Icon name="alert" className="mt-px shrink-0" />
          <span>Import is disabled because this browser cannot lock storage. Export still works.</span>
        </p>
      ) : null}

      {message !== null ? (
        <p role="status" className="mt-4 text-secondaryInk">
          {message}
        </p>
      ) : null}

      {state.status === 'corrupt' ? (
        <div className="mt-6 rounded-control border border-errorInk bg-canvas p-4 sm:p-5">
          <h3 className="type-card-title">Unreadable saved data</h3>
          <p className="mt-2 text-secondaryInk">
            Your saved data could not be read. It is still in this browser, untouched.
          </p>
          <div className="mt-4 flex flex-wrap gap-4">
            <Button
              variant="neutral"
              icon="download"
              onClick={() =>
                download('cuppa-unreadable-data.txt', state.corruptRaw ?? '', 'text/plain;charset=utf-8')
              }
            >
              Download unreadable data
            </Button>
            <Button variant="destructive" icon="trash" onClick={() => setResetOpen(true)}>
              Reset local data
            </Button>
          </div>
        </div>
      ) : null}

      <ImportPreviewDialog
        open={pending !== null}
        preview={pending?.preview ?? null}
        committing={committing}
        error={dialogError}
        onCancel={() => setPending(null)}
        onConfirm={() => void commit()}
      />

      <Dialog
        open={resetOpen}
        onClose={() => setResetOpen(false)}
        title="Reset local data?"
        description="This deletes every custom recipe and favorite stored in this browser. Seeded recipes are unaffected."
      >
        <div className="flex flex-wrap gap-4">
          <Button variant="destructive" icon="trash" onClick={() => void resetLocalData()}>
            Reset local data
          </Button>
          <Button variant="neutral" onClick={() => setResetOpen(false)}>
            Keep my data
          </Button>
        </div>
      </Dialog>
    </section>
  );
}
