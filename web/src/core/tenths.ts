const QUANTUM_TOLERANCE = 1e-7;

/**
 * Converts a validated decimal quantity to integer tenths. Quantities carry at
 * most one decimal digit, so the scaled value must sit within `1e-7` of an
 * integer. See docs/00-ARCHITECTURE.md.
 */
export function toTenths(value: number): number {
  if (typeof value !== 'number' || !Number.isFinite(value)) {
    throw new RangeError('toTenths requires a finite number');
  }
  const scaled = value * 10;
  const rounded = Math.round(scaled);
  if (Math.abs(scaled - rounded) > QUANTUM_TOLERANCE) {
    throw new RangeError('quantity has more than one decimal digit');
  }
  return rounded;
}

/** True when `value` can be represented in tenths without loss. */
export function hasTenthsQuantum(value: number): boolean {
  if (typeof value !== 'number' || !Number.isFinite(value)) return false;
  const scaled = value * 10;
  return Math.abs(scaled - Math.round(scaled)) <= QUANTUM_TOLERANCE;
}
