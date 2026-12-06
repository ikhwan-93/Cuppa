import { describe, expect, test } from 'vitest';
import { DOSE_BOUNDS_TENTHS, parseQuantity } from '@/core/scale';
import {
  doseBounds,
  formatDose,
  parseDoseDraft,
  stepDose,
} from '@/components/recipe/dose';

describe('parseDoseDraft', () => {
  test('accepts whole grams, one decimal and a comma separator', () => {
    expect(parseDoseDraft('20', 'pour-over')).toEqual({ ok: true, tenths: 200 });
    expect(parseDoseDraft('21.7', 'pour-over')).toEqual({ ok: true, tenths: 217 });
    expect(parseDoseDraft('21,7', 'pour-over')).toEqual({ ok: true, tenths: 217 });
    expect(parseDoseDraft(' 18 ', 'espresso')).toEqual({ ok: true, tenths: 180 });
  });

  test('rejects partial drafts without applying invalid state', () => {
    expect(parseDoseDraft('', 'pour-over').ok).toBe(false);
    expect(parseDoseDraft('2.', 'pour-over').ok).toBe(false);
    expect(parseDoseDraft('.5', 'pour-over').ok).toBe(false);
    expect(parseDoseDraft('2.55', 'pour-over').ok).toBe(false);
    expect(parseDoseDraft('1e1', 'pour-over').ok).toBe(false);
    expect(parseDoseDraft('1 000', 'pour-over').ok).toBe(false);
    expect(parseDoseDraft('twenty', 'pour-over').ok).toBe(false);
  });

  test('enforces the category input bounds', () => {
    expect(parseDoseDraft('4.9', 'espresso').ok).toBe(false);
    expect(parseDoseDraft('5', 'espresso')).toEqual({ ok: true, tenths: 50 });
    expect(parseDoseDraft('30', 'espresso')).toEqual({ ok: true, tenths: 300 });
    expect(parseDoseDraft('30.1', 'espresso').ok).toBe(false);
    expect(parseDoseDraft('100', 'pour-over')).toEqual({ ok: true, tenths: 1000 });
    expect(parseDoseDraft('100.1', 'pour-over').ok).toBe(false);
  });

  test('reports why a draft is refused', () => {
    expect(parseDoseDraft('abc', 'pour-over')).toEqual({ ok: false, reason: 'format' });
    expect(parseDoseDraft('500', 'pour-over')).toEqual({ ok: false, reason: 'range' });
  });

  test('bounds match the scaling contract', () => {
    expect(doseBounds('espresso')).toEqual(DOSE_BOUNDS_TENTHS.espresso);
    expect(doseBounds('pour-over')).toEqual(DOSE_BOUNDS_TENTHS['pour-over']);
  });
});

describe('stepDose', () => {
  test('moves by half a gram and clamps at both bounds', () => {
    expect(stepDose(200, 1, 'pour-over')).toBe(205);
    expect(stepDose(200, -1, 'pour-over')).toBe(195);
    expect(stepDose(50, -1, 'espresso')).toBe(50);
    expect(stepDose(300, 1, 'espresso')).toBe(300);
    expect(stepDose(1000, 1, 'pour-over')).toBe(1000);
  });
});

describe('formatDose', () => {
  test('writes at most one decimal and strips .0', () => {
    expect(formatDose(200)).toBe('20');
    expect(formatDose(217)).toBe('21.7');
    expect(formatDose(50)).toBe('5');
  });
});

describe('parseQuantity', () => {
  test('is the shared tenths parser', () => {
    expect(parseQuantity('21.7')).toBe(217);
    expect(parseQuantity('21.75')).toBeNull();
  });
});
