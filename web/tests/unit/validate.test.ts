import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { describe, expect, test } from 'vitest';
import {
  isCuratedId,
  isCustomId,
  normalizeText,
  parseImportBytes,
  toTenths,
  validateBackup,
  validateCatalog,
  validateCustomRecipe,
} from '@/core/validate';
import type { Issue } from '@/core/errors';

const validationFixture = JSON.parse(
  readFileSync(fileURLToPath(new URL('../../../shared/fixtures/validation.json', import.meta.url)), 'utf8'),
) as {
  expectCatalogEntries: number;
  releaseEntryRange: [number, number];
  invalid: { name: string; input: unknown; code: string; path: string }[];
  custom: { valid: unknown; invalidId: string; invalidTimestamp: string };
};

const seedRaw = JSON.parse(
  readFileSync(fileURLToPath(new URL('../../../shared/recipes.json', import.meta.url)), 'utf8'),
) as unknown;

function codes(issues: Issue[]): string[] {
  return issues.map((i) => i.code);
}

function catalogWith(recipe: Record<string, unknown>): unknown {
  return { schemaVersion: 1, recipes: [recipe] };
}

function seedRecipe(id: string): Record<string, unknown> {
  const found = (seedRaw as { recipes: Record<string, unknown>[] }).recipes.find((r) => r.id === id);
  if (!found) throw new Error(`missing seed recipe ${id}`);
  return structuredClone(found);
}

describe('flavour fields', () => {
  test('espresso accepts cocoa, sugar, syrup and caramel', () => {
    const latte = seedRecipe('latte');
    latte.method = { ...(latte.method as object), cocoaGrams: 5, sugarGrams: 8, syrupMl: 10, caramelMl: 10 };
    expect(validateCatalog(catalogWith(latte)).ok).toBe(true);
  });

  test('flavour fields are rejected on a pour-over', () => {
    const pour = seedRecipe('hoffmann-ultimate-v60');
    pour.method = { ...(pour.method as object), cocoaGrams: 5 };
    const result = validateCatalog(catalogWith(pour));
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues.map((i) => i.path)).toContain('/recipes/0/method/cocoaGrams');
  });

  test('flavour fields are rejected out of range', () => {
    const over = seedRecipe('latte');
    over.method = { ...(over.method as object), cocoaGrams: 201 };
    expect(validateCatalog(catalogWith(over)).ok).toBe(false);
    const under = seedRecipe('latte');
    under.method = { ...(under.method as object), syrupMl: 0 };
    expect(validateCatalog(catalogWith(under)).ok).toBe(false);
    const tooMuchSyrup = seedRecipe('latte');
    tooMuchSyrup.method = { ...(tooMuchSyrup.method as object), syrupMl: 601 };
    expect(validateCatalog(catalogWith(tooMuchSyrup)).ok).toBe(false);
  });

  test('flavour fields are allowed hot and iced, with no temperature coupling', () => {
    const iced = seedRecipe('iced-latte');
    iced.method = { ...(iced.method as object), syrupMl: 10, caramelMl: 10 };
    expect(validateCatalog(catalogWith(iced)).ok).toBe(true);
  });
});

describe('validateCatalog', () => {
  test('the shipped seed catalog validates', () => {
    const result = validateCatalog(seedRaw);
    expect(result.ok).toBe(true);
  });

  test('the seed holds exactly 24 curated entries', () => {
    const result = validateCatalog(seedRaw);
    expect(result.ok).toBe(true);
    if (result.ok) expect(result.value.recipes.length).toBe(validationFixture.expectCatalogEntries);
  });

  test('release mode enforces the 16–24 curated range', () => {
    expect(validateCatalog(seedRaw, { release: true }).ok).toBe(true);
    const one = { schemaVersion: 1, recipes: (seedRaw as { recipes: unknown[] }).recipes.slice(0, 1) };
    const result = validateCatalog(one, { release: true });
    expect(result.ok).toBe(false);
    if (!result.ok) expect(codes(result.issues)).toContain('limit_exceeded');
  });

  test('rejects non-object input', () => {
    const result = validateCatalog([]);
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues[0]?.code).toBe('invalid_field');
  });

  test('missing schemaVersion is required', () => {
    const result = validateCatalog({ recipes: [] });
    expect(result.ok).toBe(false);
    if (!result.ok) {
      expect(result.issues[0]?.code).toBe('required');
      expect(result.issues[0]?.path).toBe('/schemaVersion');
    }
  });

  for (const vector of validationFixture.invalid) {
    test(`rejects: ${vector.name}`, () => {
      const result = validateCatalog(vector.input);
      expect(result.ok).toBe(false);
      if (!result.ok) {
        expect(codes(result.issues)).toContain(vector.code);
        expect(result.issues.map((i) => i.path)).toContain(vector.path);
      }
    });
  }

  test('reports every invalid recipe, not only the first', () => {
    const base = (seedRaw as { recipes: Record<string, unknown>[] }).recipes;
    const broken = [
      { ...base[0], id: 'ok-one', doseGrams: 400 },
      { ...base[1], id: 'ok-two', doseGrams: 400 },
    ];
    const result = validateCatalog({ schemaVersion: 1, recipes: broken });
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues.length).toBeGreaterThanOrEqual(2);
  });
});

describe('validateCustomRecipe', () => {
  test('accepts a valid custom record', () => {
    const result = validateCustomRecipe(validationFixture.custom.valid);
    expect(result.ok).toBe(true);
    if (result.ok) {
      expect(result.value.id).toBe('custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192');
      expect(result.value.createdAt).toBe('2026-01-02T03:04:05.006Z');
    }
  });

  test('rejects a non-UUID custom id', () => {
    const result = validateCustomRecipe({ ...(validationFixture.custom.valid as object), id: validationFixture.custom.invalidId });
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues[0]?.code).toBe('invalid_field');
  });

  test('rejects provenance on a custom record', () => {
    const result = validateCustomRecipe({
      ...(validationFixture.custom.valid as object),
      provenance: { kind: 'house', note: 'n', sources: [] },
    });
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues.map((i) => i.path)).toContain('/provenance');
  });

  test('rejects an impossible timestamp', () => {
    const result = validateCustomRecipe({
      ...(validationFixture.custom.valid as object),
      createdAt: validationFixture.custom.invalidTimestamp,
    });
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues[0]?.code).toBe('invalid_field');
  });

  test('rejects updatedAt before createdAt', () => {
    const result = validateCustomRecipe({
      ...(validationFixture.custom.valid as object),
      createdAt: '2026-01-02T03:04:05.006Z',
      updatedAt: '2026-01-02T03:04:05.005Z',
    });
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues.map((i) => i.path)).toContain('/updatedAt');
  });

  test('rejects a leap second', () => {
    const result = validateCustomRecipe({
      ...(validationFixture.custom.valid as object),
      createdAt: '2026-06-30T23:59:60.000Z',
      updatedAt: '2026-06-30T23:59:60.000Z',
    });
    expect(result.ok).toBe(false);
  });

  test('rejects a non-canonical timestamp offset', () => {
    const result = validateCustomRecipe({
      ...(validationFixture.custom.valid as object),
      createdAt: '2026-01-02T03:04:05.006+01:00',
      updatedAt: '2026-01-02T03:04:05.006+01:00',
    });
    expect(result.ok).toBe(false);
  });

  test('rejects control characters and embedded newlines in text', () => {
    const result = validateCustomRecipe({
      ...(validationFixture.custom.valid as object),
      title: 'Bench\ntest',
    });
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues.map((i) => i.path)).toContain('/title');
  });

  test('trims surrounding whitespace and counts scalars after trim', () => {
    const result = validateCustomRecipe({
      ...(validationFixture.custom.valid as object),
      title: '  Bench test  ',
    });
    expect(result.ok).toBe(true);
    if (result.ok) expect(result.value.title).toBe('Bench test');
  });

  test('rejects a title longer than 80 scalars', () => {
    const result = validateCustomRecipe({
      ...(validationFixture.custom.valid as object),
      title: 'a'.repeat(81),
    });
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues[0]?.code).toBe('out_of_range');
  });

  test('counts astral scalars, not UTF-16 units', () => {
    const result = validateCustomRecipe({
      ...(validationFixture.custom.valid as object),
      title: '\u{1F600}'.repeat(80),
    });
    expect(result.ok).toBe(true);
  });
});

describe('validateBackup', () => {
  const backup = {
    format: 'cuppa-backup',
    schemaVersion: 1,
    exportedAt: '2026-03-04T05:06:07.008Z',
    recipes: [validationFixture.custom.valid],
    favoriteIds: ['hoffmann-ultimate-v60'],
  };

  test('accepts a valid backup', () => {
    expect(validateBackup(backup).ok).toBe(true);
  });

  test('accepts empty recipes and favorites', () => {
    expect(validateBackup({ ...backup, recipes: [], favoriteIds: [] }).ok).toBe(true);
  });

  test('rejects a wrong format marker', () => {
    const result = validateBackup({ ...backup, format: 'cuppa' });
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues.map((i) => i.path)).toContain('/format');
  });

  test('rejects an unsupported version', () => {
    const result = validateBackup({ ...backup, schemaVersion: 2 });
    expect(result.ok).toBe(false);
    if (!result.ok) expect(codes(result.issues)).toContain('unsupported_version');
  });

  test('rejects curated recipes inside a backup', () => {
    const curated = (seedRaw as { recipes: Record<string, unknown>[] }).recipes[0];
    const result = validateBackup({ ...backup, recipes: [curated] });
    expect(result.ok).toBe(false);
  });

  test('rejects malformed favorite ids', () => {
    const result = validateBackup({ ...backup, favoriteIds: ['Not A Slug'] });
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues.map((i) => i.path)).toContain('/favoriteIds/0');
  });

  test('rejects duplicate favorite ids', () => {
    const result = validateBackup({ ...backup, favoriteIds: ['latte', 'latte'] });
    expect(result.ok).toBe(false);
  });

  test('rejects more than 1500 favorites', () => {
    const ids = Array.from({ length: 1501 }, (_, i) => `fav-${i}`);
    const result = validateBackup({ ...backup, favoriteIds: ids });
    expect(result.ok).toBe(false);
    if (!result.ok) expect(codes(result.issues)).toContain('limit_exceeded');
  });

  test('rejects more than 500 custom records', () => {
    const recipes = Array.from({ length: 501 }, (_, i) => ({
      ...(validationFixture.custom.valid as object),
      id: `custom-3f1c8a52-6b1e-4c3d-9a8b-${String(i).padStart(12, '0')}`,
    }));
    const result = validateBackup({ ...backup, recipes });
    expect(result.ok).toBe(false);
    if (!result.ok) expect(codes(result.issues)).toContain('limit_exceeded');
  });
});

describe('parseImportBytes', () => {
  test('parses a framed backup', () => {
    const text = JSON.stringify({
      format: 'cuppa-backup',
      schemaVersion: 1,
      exportedAt: '2026-03-04T05:06:07.008Z',
      recipes: [],
      favoriteIds: [],
    });
    const result = parseImportBytes(new TextEncoder().encode(text));
    expect(result.ok).toBe(true);
  });

  test('rejects an oversized payload before parsing', () => {
    const result = parseImportBytes(new Uint8Array(2 * 1024 * 1024 + 1));
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues[0]?.code).toBe('too_large');
  });

  test('rejects duplicate keys in an import', () => {
    const text = '{"format":"cuppa-backup","format":"cuppa-backup"}';
    const result = parseImportBytes(new TextEncoder().encode(text));
    expect(result.ok).toBe(false);
    if (!result.ok) expect(result.issues[0]?.code).toBe('invalid_json');
  });
});

describe('id and text helpers', () => {
  test('curated ids', () => {
    expect(isCuratedId('hoffmann-ultimate-v60')).toBe(true);
    expect(isCuratedId('ab')).toBe(false);
    expect(isCuratedId('Hoffmann')).toBe(false);
    expect(isCuratedId('custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192')).toBe(false);
    expect(isCuratedId('a--b')).toBe(false);
  });

  test('custom ids', () => {
    expect(isCustomId('custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192')).toBe(true);
    expect(isCustomId('custom-3f1c8a52-6b1e-1c3d-9a8b-2d4e6f708192')).toBe(false);
    expect(isCustomId('custom-3f1c8a52-6b1e-4c3d-ca8b-2d4e6f708192')).toBe(false);
    expect(isCustomId('latte')).toBe(false);
  });

  test('normalizeText applies NFC and trims Unicode whitespace', () => {
    expect(normalizeText('  Cafe\u0301 \u00A0')).toBe('Café');
  });

  test('toTenths accepts one decimal and rejects finer quantum', () => {
    expect(toTenths(21.7)).toBe(217);
    expect(toTenths(20)).toBe(200);
    expect(() => toTenths(21.75)).toThrow();
  });
});
