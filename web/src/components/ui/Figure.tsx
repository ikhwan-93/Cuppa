import type { ReactNode } from 'react';

export interface FigureProps {
  value: string;
  unit?: string;
  className?: string;
  /** Spoken form for punctuation that reads poorly, e.g. ratios and clocks. */
  speech?: string;
}

/**
 * A measured value in Plex Mono with tabular lining figures. The unit uses a
 * nonbreaking separator so a number never wraps away from its unit.
 */
export function Figure({ value, unit, className, speech }: FigureProps): ReactNode {
  const classes = ['figure', className ?? ''].filter((value_) => value_ !== '').join(' ');

  if (speech !== undefined) {
    return (
      <span className={classes}>
        <span aria-hidden="true">
          {value}
          {unit !== undefined ? (
            <span className="font-sans font-medium text-secondaryInk">{`\u00A0${unit}`}</span>
          ) : null}
        </span>
        <span className="sr-only">{speech}</span>
      </span>
    );
  }

  return (
    <span className={classes}>
      {value}
      {unit !== undefined ? (
        <span className="font-sans font-medium text-secondaryInk">{`\u00A0${unit}`}</span>
      ) : null}
    </span>
  );
}
