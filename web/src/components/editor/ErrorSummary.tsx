'use client';

import { AppLink as Link } from '@/components/ui/AppLink';
import { useEffect, useRef, type MouseEvent, type ReactNode } from 'react';
import type { Issue } from '@/core/errors';
import { issueMessage } from './draft';

export function fieldId(path: string): string {
  return `field-${path.replace(/[^a-zA-Z0-9]+/g, '-').replace(/^-|-$/g, '')}`;
}

export interface ErrorSummaryProps {
  issues: readonly Issue[];
  heading?: string;
}

/**
 * Form-level summary. It takes focus once, when a failed submit mounts it, so
 * the problem list is announced; revalidation while typing never moves focus.
 * Each entry moves focus to the field it describes.
 */
export function ErrorSummary({ issues, heading = 'There is a problem' }: ErrorSummaryProps): ReactNode {
  const ref = useRef<HTMLDivElement>(null);
  const focused = useRef(false);

  useEffect(() => {
    if (focused.current) return;
    focused.current = true;
    ref.current?.focus();
  }, []);

  if (issues.length === 0) return null;

  const focusField = (event: MouseEvent<HTMLAnchorElement>, path: string): void => {
    const field = document.getElementById(fieldId(path));
    if (field === null) return;
    event.preventDefault();
    field.focus();
    field.scrollIntoView({ block: 'nearest' });
  };

  return (
    <div
      ref={ref}
      role="alert"
      tabIndex={-1}
      className="glass-card mb-6 border-errorInk p-4 sm:p-5"
      aria-labelledby="error-summary-heading"
    >
      <h2 id="error-summary-heading" className="type-card-title text-errorInk">
        {heading}
      </h2>
      <ul className="mt-3 flex flex-col gap-2">
        {issues.map((issue) => (
          <li key={`${issue.path}-${issue.code}`}>
            <Link
              href={`#${fieldId(issue.path)}`}
              className="text-link text-accentInk underline"
              onClick={(event) => focusField(event, issue.path)}
            >
              {issueMessage(issue)}
            </Link>
            <span className="type-meta ml-2 text-mutedInk">{issue.path}</span>
          </li>
        ))}
      </ul>
    </div>
  );
}
