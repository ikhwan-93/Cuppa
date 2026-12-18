'use client';

import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react';
import { useStores } from '@/components/providers/AppProviders';
import { refusalCopy } from '@/components/library/refusal';
import { Button } from '@/components/ui/Button';
import { TextAreaField, TextField } from '@/components/ui/Field';
import { Segmented } from '@/components/ui/Segmented';
import type { Issue } from '@/core/errors';
import { newCustomId, nextUpdatedAt } from '@/core/library';
import type { AnyRecipe, Category, CustomRecipe, Temperature } from '@/core/model';
import { isCustomRecipe } from '@/core/model';
import { ErrorSummary, fieldId } from './ErrorSummary';
import { MethodFields } from './MethodFields';
import { StepListEditor } from './StepListEditor';
import {
  createDraft,
  defaultRowId,
  draftFromRecipe,
  draftToCandidate,
  fieldErrors,
  isDraftDirty,
  type RecipeDraft,
  type StepListKey,
} from './draft';

export type EditorMode = 'add' | 'edit' | 'duplicate';

export interface EditorFormProps {
  mode: EditorMode;
  /** Source record for edit and duplicate; absent for a blank add. */
  source?: AnyRecipe;
  onSaved: (recipe: CustomRecipe) => void;
  onCancel: () => void;
  onDirtyChange?: (dirty: boolean) => void;
}

const SAVE_LABEL: Record<EditorMode, string> = {
  add: 'Save recipe',
  edit: 'Save changes',
  duplicate: 'Save copy',
};

export function EditorForm({
  mode,
  source,
  onSaved,
  onCancel,
  onDirtyChange,
}: EditorFormProps): ReactNode {
  const { library } = useStores();
  const [draft, setDraft] = useState<RecipeDraft>(() =>
    source === undefined ? createDraft() : draftFromRecipe(source),
  );
  const [initial] = useState<RecipeDraft>(draft);
  const [newId] = useState(() => newCustomId());
  const [issues, setIssues] = useState<Issue[]>([]);
  const [touched, setTouched] = useState<ReadonlySet<string>>(() => new Set());
  const [submitAttempted, setSubmitAttempted] = useState(false);
  const [failedSubmits, setFailedSubmits] = useState(0);
  const [submitting, setSubmitting] = useState(false);
  const [saveError, setSaveError] = useState<string | null>(null);

  // Stringifies the whole draft, so it is memoised: recomputing on every
  // keystroke walks every step and stage of a large recipe for nothing.
  const dirty = useMemo(() => isDraftDirty(initial, draft), [initial, draft]);

  useEffect(() => {
    onDirtyChange?.(dirty);
  }, [dirty, onDirtyChange]);

  useEffect(() => {
    if (!dirty) return;
    const handler = (event: BeforeUnloadEvent): void => {
      event.preventDefault();
      event.returnValue = '';
    };
    window.addEventListener('beforeunload', handler);
    return () => window.removeEventListener('beforeunload', handler);
  }, [dirty]);

  const identity = useCallback(() => {
    const nowIso = new Date().toISOString();
    if (mode === 'edit' && source !== undefined && isCustomRecipe(source)) {
      return { id: source.id, createdAt: source.createdAt, updatedAt: nowIso };
    }
    return { id: newId, createdAt: nowIso, updatedAt: nowIso };
  }, [mode, newId, source]);

  const validate = useCallback(
    (candidate: RecipeDraft): Issue[] => {
      const result = draftToCandidate(candidate, identity());
      return result.ok ? [] : result.issues;
    },
    [identity],
  );

  const errors = useMemo(() => fieldErrors(issues), [issues]);

  const errorFor = useCallback(
    (path: string): string | undefined =>
      submitAttempted || touched.has(path) ? errors[path] : undefined,
    [errors, submitAttempted, touched],
  );

  const onBlur = useCallback(
    (path: string): void => {
      setTouched((previous) => {
        if (previous.has(path)) return previous;
        const next = new Set(previous);
        next.add(path);
        return next;
      });
      setIssues(validate(draft));
    },
    [draft, validate],
  );

  const update = useCallback(
    (next: RecipeDraft): void => {
      setDraft(next);
      setSaveError(null);
      if (issues.length > 0) setIssues(validate(next));
    },
    [issues.length, validate],
  );

  const save = async (): Promise<void> => {
    if (submitting) return;
    setSubmitAttempted(true);
    setSaveError(null);

    const result = draftToCandidate(draft, identity());
    if (!result.ok) {
      setIssues(result.issues);
      // Remounting the summary on each failed submit is what moves focus to it.
      setFailedSubmits((count) => count + 1);
      return;
    }

    setIssues([]);
    setSubmitting(true);
    try {
      let candidate = result.value;
      const editing = mode === 'edit' && source !== undefined && isCustomRecipe(source) ? source : null;
      if (editing !== null) {
        const bumped = nextUpdatedAt(editing, new Date().toISOString());
        if (!bumped.ok) {
          setSaveError('This recipe can no longer be updated because its timestamp is out of range.');
          return;
        }
        candidate = { ...candidate, updatedAt: bumped.value };
      }

      const written = await library.saveCustom(candidate, {
        baseUpdatedAt: editing === null ? null : editing.updatedAt,
      });
      if (!written.ok) {
        setSaveError(refusalCopy(written.reason));
        return;
      }
      onSaved(candidate);
    } finally {
      setSubmitting(false);
    }
  };

  const setList = (list: StepListKey, steps: RecipeDraft[StepListKey]): void => update({ ...draft, [list]: steps });

  return (
    <form
      noValidate
      onSubmit={(event) => {
        event.preventDefault();
        void save();
      }}
    >
      {submitAttempted ? <ErrorSummary key={failedSubmits} issues={issues} /> : null}

      <div className="grid gap-4 sm:grid-cols-2">
        <Segmented<Category>
          name="category"
          legend="Method"
          value={draft.category}
          options={[
            { value: 'pour-over', label: 'Pour-Over' },
            { value: 'espresso', label: 'Espresso & Milk' },
          ]}
          onChange={(value) => update({ ...draft, category: value })}
        />
        <Segmented<Temperature>
          name="temperature"
          legend="Serving"
          value={draft.temperature}
          options={[
            { value: 'hot', label: 'Hot' },
            { value: 'iced', label: 'Iced' },
          ]}
          onChange={(value) => update({ ...draft, temperature: value })}
        />
      </div>

      <div className="mt-6 grid gap-4">
        <TextField
          id={fieldId('/title')}
          label="Title"
          maxLength={80}
          value={draft.title}
          error={errorFor('/title')}
          onChange={(event) => update({ ...draft, title: event.target.value })}
          onBlur={() => onBlur('/title')}
        />
        <TextAreaField
          id={fieldId('/summary')}
          label="Summary"
          rows={3}
          maxLength={180}
          value={draft.summary}
          error={errorFor('/summary')}
          onChange={(event) => update({ ...draft, summary: event.target.value })}
          onBlur={() => onBlur('/summary')}
        />
        <TextField
          id={fieldId('/doseGrams')}
          label="Coffee dose (g)"
          inputMode="decimal"
          autoComplete="off"
          numeric
          value={draft.dose}
          error={errorFor('/doseGrams')}
          onChange={(event) => update({ ...draft, dose: event.target.value })}
          onBlur={() => onBlur('/doseGrams')}
        />
      </div>

      <MethodFields draft={draft} onChange={update} errorFor={errorFor} onBlur={onBlur} newRowId={defaultRowId} />

      <StepListEditor
        listKey="preparation"
        legend="Preparation"
        steps={draft.preparation}
        onChange={(steps) => setList('preparation', steps)}
        errorFor={errorFor}
        onBlur={onBlur}
        newRowId={defaultRowId}
      />

      <StepListEditor
        listKey="assembly"
        legend="Assembly"
        steps={draft.assembly}
        onChange={(steps) => setList('assembly', steps)}
        errorFor={errorFor}
        onBlur={onBlur}
        newRowId={defaultRowId}
      />

      {saveError !== null ? (
        <p role="alert" className="mt-6 text-errorInk">
          {saveError}
        </p>
      ) : null}

      <div className="mt-8 flex flex-wrap gap-4">
        <Button type="submit" variant="primary" icon="check" disabled={submitting}>
          <span aria-live="polite">{submitting ? 'Saving…' : SAVE_LABEL[mode]}</span>
        </Button>
        <Button variant="neutral" onClick={onCancel} disabled={submitting}>
          Cancel
        </Button>
      </div>
    </form>
  );
}
