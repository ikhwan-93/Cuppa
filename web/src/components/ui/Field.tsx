import type { InputHTMLAttributes, ReactNode, Ref, TextareaHTMLAttributes } from 'react';
import { Icon } from './Icon';

interface FieldChromeProps {
  id: string;
  label: string;
  hint?: string;
  error?: string;
  children: ReactNode;
}

function FieldChrome({ id, label, hint, error, children }: FieldChromeProps): ReactNode {
  const hintId = hint === undefined ? undefined : `${id}-hint`;
  const errorId = error === undefined ? undefined : `${id}-error`;
  return (
    <div>
      <label htmlFor={id} className="type-control mb-2 block text-secondaryInk">
        {label}
      </label>
      {children}
      {hint !== undefined ? (
        <p id={hintId} className="type-meta mt-2 text-mutedInk">
          {hint}
        </p>
      ) : null}
      {error !== undefined ? (
        <p id={errorId} className="type-meta mt-2 flex items-start gap-2 text-errorInk">
          <Icon name="alert" className="mt-px shrink-0" />
          <span>{error}</span>
        </p>
      ) : null}
    </div>
  );
}

export interface TextFieldProps extends Omit<InputHTMLAttributes<HTMLInputElement>, 'id'> {
  id: string;
  label: string;
  hint?: string;
  error?: string;
  numeric?: boolean;
  inputRef?: Ref<HTMLInputElement>;
}

export function TextField({
  id,
  label,
  hint,
  error,
  numeric = false,
  inputRef,
  className,
  ...rest
}: TextFieldProps): ReactNode {
  const describedBy = [hint === undefined ? undefined : `${id}-hint`, error === undefined ? undefined : `${id}-error`]
    .filter((value): value is string => value !== undefined)
    .join(' ');

  return (
    <FieldChrome id={id} label={label} hint={hint} error={error}>
      <input
        {...rest}
        ref={inputRef}
        id={id}
        className={['field-input', numeric ? 'figure' : '', className ?? ''].filter((v) => v !== '').join(' ')}
        aria-invalid={error === undefined ? undefined : true}
        aria-describedby={describedBy === '' ? undefined : describedBy}
      />
    </FieldChrome>
  );
}

export interface TextAreaFieldProps extends Omit<TextareaHTMLAttributes<HTMLTextAreaElement>, 'id'> {
  id: string;
  label: string;
  hint?: string;
  error?: string;
}

export function TextAreaField({
  id,
  label,
  hint,
  error,
  className,
  ...rest
}: TextAreaFieldProps): ReactNode {
  const describedBy = [hint === undefined ? undefined : `${id}-hint`, error === undefined ? undefined : `${id}-error`]
    .filter((value): value is string => value !== undefined)
    .join(' ');

  return (
    <FieldChrome id={id} label={label} hint={hint} error={error}>
      <textarea
        {...rest}
        id={id}
        className={['field-input', className ?? ''].filter((v) => v !== '').join(' ')}
        aria-invalid={error === undefined ? undefined : true}
        aria-describedby={describedBy === '' ? undefined : describedBy}
      />
    </FieldChrome>
  );
}
