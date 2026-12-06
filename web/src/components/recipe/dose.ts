import { DOSE_BOUNDS_TENTHS, parseQuantity } from '@/core/scale';
import { formatTenths } from '@/core/format';
import type { Category } from '@/core/model';

export type DoseDraftResult =
  | { ok: true; tenths: number }
  | { ok: false; reason: 'format' | 'range' };

export function doseBounds(category: Category): { min: number; max: number } {
  return DOSE_BOUNDS_TENTHS[category];
}

/**
 * Parses a draft dose field. Partial input is accepted by the field itself and
 * refused here, so an invalid draft never becomes applied state.
 */
export function parseDoseDraft(text: string, category: Category): DoseDraftResult {
  const tenths = parseQuantity(text);
  if (tenths === null) return { ok: false, reason: 'format' };
  const bounds = doseBounds(category);
  if (tenths < bounds.min || tenths > bounds.max) return { ok: false, reason: 'range' };
  return { ok: true, tenths };
}

/** Half-gram stepper, clamped to the calculator bounds. */
export function stepDose(appliedTenths: number, direction: 1 | -1, category: Category): number {
  const bounds = doseBounds(category);
  const next = appliedTenths + direction * 5;
  return Math.min(bounds.max, Math.max(bounds.min, next));
}

export function formatDose(tenths: number): string {
  return formatTenths(tenths);
}

export function doseRangeCopy(category: Category): string {
  const bounds = doseBounds(category);
  return `${formatTenths(bounds.min)}–${formatTenths(bounds.max)} g`;
}
