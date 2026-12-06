import type { HTMLAttributes, ReactNode } from 'react';

export interface CardProps extends HTMLAttributes<HTMLDivElement> {
  children: ReactNode;
}

/** Paper E1 card: 16 / 20 / 24 padding across compact, medium and expanded. */
export function Card({ className, children, ...rest }: CardProps): ReactNode {
  const classes = ['paper-card', 'p-4', 'sm:p-5', 'lg:p-6', className ?? '']
    .filter((value) => value !== '')
    .join(' ');
  return (
    <div className={classes} {...rest}>
      {children}
    </div>
  );
}

export interface RaisedProps extends HTMLAttributes<HTMLDivElement> {
  children: ReactNode;
}

/** E2 raised face for the single focal area of a screen. */
export function Raised({ className, children, ...rest }: RaisedProps): ReactNode {
  const classes = ['paper-raised', 'p-4', 'sm:p-5', 'lg:p-6', className ?? '']
    .filter((value) => value !== '')
    .join(' ');
  return (
    <div className={classes} {...rest}>
      {children}
    </div>
  );
}
