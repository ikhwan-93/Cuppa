import type { ReactNode } from 'react';
import { Icon } from './Icon';

export interface SegmentedOption<T extends string> {
  value: T;
  label: string;
}

export interface SegmentedProps<T extends string> {
  name: string;
  legend: string;
  options: readonly SegmentedOption<T>[];
  value: T;
  onChange: (value: T) => void;
  hint?: string;
  error?: string;
  className?: string;
}

/**
 * Segmented radio group. Selection is shown with the `selected` fill, an
 * accent outline and a check icon, never by color alone.
 */
export function Segmented<T extends string>({
  name,
  legend,
  options,
  value,
  onChange,
  hint,
  error,
  className,
}: SegmentedProps<T>): ReactNode {
  const hintId = hint === undefined ? undefined : `${name}-hint`;
  const errorId = error === undefined ? undefined : `${name}-error`;
  const describedBy = [hintId, errorId].filter((id): id is string => id !== undefined).join(' ');

  return (
    <fieldset
      className={className}
      aria-describedby={describedBy === '' ? undefined : describedBy}
      aria-invalid={error === undefined ? undefined : true}
    >
      <legend className="type-control mb-2 text-secondaryInk">{legend}</legend>
      <div className="segmented">
        {options.map((option) => {
          const selected = option.value === value;
          return (
            <label key={option.value} className="segmented-option">
              <input
                type="radio"
                className="segmented-input"
                name={name}
                value={option.value}
                checked={selected}
                onChange={() => onChange(option.value)}
              />
              <span className="segmented-face" data-selected={selected ? 'true' : 'false'}>
                <Icon name="check" className={selected ? 'visible' : 'invisible'} />
                {option.label}
              </span>
            </label>
          );
        })}
      </div>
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
    </fieldset>
  );
}
