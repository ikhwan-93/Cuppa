/**
 * Display formatting. V1 uses at most one decimal, strips `.0`, never groups
 * thousands and uses ASCII `:` in ratios. See docs/00-ARCHITECTURE.md.
 */

export function formatTenths(tenths: number): string {
  if (!Number.isInteger(tenths)) {
    throw new RangeError('formatTenths requires integer tenths');
  }
  const sign = tenths < 0 ? '-' : '';
  const absolute = Math.abs(tenths);
  const whole = Math.floor(absolute / 10);
  const fraction = absolute % 10;
  return fraction === 0 ? `${sign}${whole}` : `${sign}${whole}.${fraction}`;
}

export function formatRatio(ratioTenths: number): string {
  return `1:${formatTenths(ratioTenths)}`;
}

export function formatClock(milliseconds: number): string {
  const totalSeconds = Math.max(0, Math.floor(milliseconds / 1000));
  const minutes = Math.floor(totalSeconds / 60);
  const seconds = totalSeconds % 60;
  return `${String(minutes).padStart(2, '0')}:${String(seconds).padStart(2, '0')}`;
}

export function formatPercent(percent: number): string {
  return `${percent}%`;
}
