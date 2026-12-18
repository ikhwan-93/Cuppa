import { describe, expect, test } from 'vitest';
import { fieldId, fieldLabel } from '@/components/editor/ErrorSummary';

describe('fieldLabel', () => {
  test('names a top-level field', () => {
    expect(fieldLabel('/title')).toBe('Title');
    expect(fieldLabel('/doseGrams')).toBe('Coffee dose');
  });

  test('names a method quantity rather than showing the JSON key', () => {
    expect(fieldLabel('/method/cocoaGrams')).toBe('Method › Cocoa');
    expect(fieldLabel('/method/syrupMl')).toBe('Method › Vanilla syrup');
    expect(fieldLabel('/method/caramelMl')).toBe('Method › Caramel');
  });

  test('numbers a nested stage by its position on screen', () => {
    expect(fieldLabel('/method/stages/2/label')).toBe('Method › Pour steps › Name 3');
    expect(fieldLabel('/method/stages/0/cumulativeWaterGrams')).toBe('Method › Pour steps › Scale target 1');
  });

  test('falls back to the raw segment for an unmapped field', () => {
    expect(fieldLabel('/method/somethingNew')).toBe('Method › somethingNew');
  });

  test('handles an empty path', () => {
    expect(fieldLabel('')).toBe('This recipe');
  });

  test('never leaks a raw pointer for any catalog field', () => {
    const paths = [
      '/title',
      '/summary',
      '/doseGrams',
      '/method/hotWaterGrams',
      '/method/iceGrams',
      '/method/waterTempCelsius',
      '/method/brewer',
      '/method/grind',
      '/method/durationSeconds',
      '/method/yieldGrams',
      '/method/shotTargetSeconds',
      '/method/milkMl',
      '/method/milkTempCelsius',
      '/method/condensedMilkGrams',
      '/method/tonicMl',
      '/method/dilutionWaterMl',
      '/method/cocoaGrams',
      '/method/sugarGrams',
      '/method/syrupMl',
      '/method/caramelMl',
      '/preparation/3',
      '/assembly/1',
    ];
    for (const path of paths) {
      const label = fieldLabel(path);
      expect(label).not.toContain('/');
      expect(label.length).toBeGreaterThan(0);
    }
  });
});

describe('fieldId', () => {
  test('is stable and distinct from the label', () => {
    expect(fieldId('/method/cocoaGrams')).toBe('field-method-cocoaGrams');
  });
});
