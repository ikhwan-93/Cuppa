'use client';

import { AppLink as Link } from '@/components/ui/AppLink';
import { useEffect, useRef, type MouseEvent, type ReactNode } from 'react';
import type { Issue } from '@/core/errors';
import { issueMessage } from './draft';

export function fieldId(path: string): string {
  return `field-${path.replace(/[^a-zA-Z0-9]+/g, '-').replace(/^-|-$/g, '')}`;
}

const SEGMENT_LABEL: Record<string, string> = {
  method: 'Method',
  stages: 'Pour steps',
  preparation: 'Preparation',
  assembly: 'Assembly',
  title: 'Title',
  summary: 'Summary',
  doseGrams: 'Coffee dose',
  temperature: 'Temperature',
  category: 'Category',
  atSeconds: 'Start time',
  cumulativeWaterGrams: 'Scale target',
  label: 'Name',
  instruction: 'Instruction',
  hotWaterGrams: 'Hot water',
  iceGrams: 'Ice',
  waterTempCelsius: 'Water temperature',
  brewer: 'Brewer',
  grind: 'Grind',
  durationSeconds: 'Brew time',
  yieldGrams: 'Yield',
  shotTargetSeconds: 'Shot time',
  milkMl: 'Milk',
  milkTempCelsius: 'Milk temperature',
  condensedMilkGrams: 'Condensed milk',
  tonicMl: 'Tonic',
  dilutionWaterMl: 'Dilution water',
  cocoaGrams: 'Cocoa',
  sugarGrams: 'Sugar',
  syrupMl: 'Vanilla syrup',
  caramelMl: 'Caramel',
};

/**
 * A JSON Pointer as a phrase a person can act on, e.g.
 * `/method/stages/2/label` → "Method › Pour steps 3 › Name".
 * Falls back to the raw segment for anything unmapped so a new field is never
 * silently blank.
 */
export function fieldLabel(path: string): string {
  const parts = path.split('/').filter((part) => part !== '');
  if (parts.length === 0) return 'This recipe';
  let ordinal = 0;
  return parts
    .map((part) => {
      if (/^\d+$/.test(part)) {
        ordinal = Number(part) + 1;
        return '';
      }
      const name = SEGMENT_LABEL[part] ?? part;
      return ordinal > 0 ? `${name} ${ordinal}` : name;
    })
    .filter((part) => part !== '')
    .join(' › ');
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
    // Always cancel the in-page navigation: when the field is not on screen
    // (an iced-only field after switching to hot, say) the raw `#hash` would
    // otherwise jump the page to a dead anchor.
    event.preventDefault();
    const field = document.getElementById(fieldId(path));
    if (field === null) {
      ref.current?.focus();
      return;
    }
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
            <span className="type-meta ml-2 text-mutedInk">{fieldLabel(issue.path)}</span>
          </li>
        ))}
      </ul>
    </div>
  );
}
