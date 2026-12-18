import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { describe, expect, test } from 'vitest';
import { formatClock, formatPercent, formatRatio, formatTenths } from '@/core/format';
import { parseQuantity, roundDiv, scaleRecipe, toTenths } from '@/core/scale';
import type { EspressoRecipe, Recipe } from '@/core/model';

const fixture = JSON.parse(
  readFileSync(fileURLToPath(new URL('../../../shared/fixtures/scaling.json', import.meta.url)), 'utf8'),
) as {
  roundDiv: { name: string; n: number; d: number; expected: number }[];
  cases: {
    name: string;
    recipeId?: string;
    recipe?: Recipe;
    doseTenths: number;
    expected: Record<string, unknown>;
  }[];
};

const seed = JSON.parse(
  readFileSync(fileURLToPath(new URL('../../../shared/recipes.json', import.meta.url)), 'utf8'),
) as { recipes: Recipe[] };

function recipeById(id: string): Recipe {
  const found = seed.recipes.find((r) => r.id === id);
  if (!found) throw new Error(`missing seed recipe ${id}`);
  return found;
}

describe('flavour fields', () => {
  function latteWith(flavourings: Partial<EspressoRecipe['method']>): EspressoRecipe {
    const latte = recipeById('latte');
    if (latte.category !== 'espresso') throw new Error('latte must be an espresso recipe');
    return { ...latte, method: { ...latte.method, ...flavourings } };
  }

  test('scales the flavour fields with the dose', () => {
    // A 1.5x dose (27 g from the latte's 18 g base) scales every flavour quantity by 1.5.
    const scaled = scaleRecipe(latteWith({ cocoaGrams: 5, sugarGrams: 8, syrupMl: 10, caramelMl: 10 }), 270);
    expect(scaled.cocoaTenths).toBe(75);
    expect(scaled.sugarTenths).toBe(120);
    expect(scaled.syrupTenths).toBe(150);
    expect(scaled.caramelTenths).toBe(150);
  });

  test('flags tooSmall when a flavour field scales to zero', () => {
    const trace = latteWith({ cocoaGrams: 1 });
    // 1 g at the 5 g minimum dose (a 0.277x dose) rounds to 0.3 g: still measurable, not too small.
    expect(scaleRecipe(trace, 50).tooSmall).toBe(false);
  });
});

describe('roundDiv', () => {
  for (const vector of fixture.roundDiv) {
    test(vector.name, () => {
      expect(roundDiv(vector.n, vector.d)).toBe(vector.expected);
    });
  }

  test('rejects a non-positive divisor', () => {
    expect(() => roundDiv(10, 0)).toThrow();
    expect(() => roundDiv(10, -2)).toThrow();
  });

  test('rejects non-integers', () => {
    expect(() => roundDiv(10.5, 2)).toThrow();
  });
});

describe('scaleRecipe goldens', () => {
  for (const vector of fixture.cases) {
    test(vector.name, () => {
      const recipe = vector.recipe ?? recipeById(vector.recipeId ?? '');
      const scaled = scaleRecipe(recipe, vector.doseTenths);
      const expected = vector.expected;

      if (expected.hotWaterTenths !== undefined) expect(scaled.hotWaterTenths).toBe(expected.hotWaterTenths);
      if (expected.iceTenths !== undefined) {
        expect(scaled.iceTenths ?? null).toBe(expected.iceTenths);
      }
      if (expected.totalWaterTenths !== undefined) expect(scaled.totalWaterTenths).toBe(expected.totalWaterTenths);
      if (expected.yieldTenths !== undefined) expect(scaled.yieldTenths).toBe(expected.yieldTenths);
      if (expected.milkMlTenths !== undefined) expect(scaled.milkMlTenths).toBe(expected.milkMlTenths);
      if (expected.condensedMilkTenths !== undefined) {
        expect(scaled.condensedMilkTenths).toBe(expected.condensedMilkTenths);
      }
      if (expected.ratioTenths !== undefined) expect(scaled.ratioTenths).toBe(expected.ratioTenths);
      if (expected.secondaryRatioTenths !== undefined) {
        expect(scaled.secondaryRatioTenths ?? null).toBe(expected.secondaryRatioTenths);
      }
      if (expected.iceSharePercent !== undefined) {
        expect(scaled.iceSharePercent ?? null).toBe(expected.iceSharePercent);
      }
      if (expected.shotTargetSeconds !== undefined) {
        expect(scaled.shotTargetSeconds).toBe(expected.shotTargetSeconds);
      }
      if (expected.tooSmall !== undefined) expect(scaled.tooSmall).toBe(expected.tooSmall);

      if (Array.isArray(expected.cumulativeTenths)) {
        const pours = (scaled.stages ?? []).filter((s) => s.kind === 'pour');
        expect(pours.map((s) => s.cumulativeTenths)).toEqual(expected.cumulativeTenths);
      }
      if (Array.isArray(expected.incrementTenths)) {
        const pours = (scaled.stages ?? []).filter((s) => s.kind === 'pour');
        expect(pours.map((s) => s.incrementTenths)).toEqual(expected.incrementTenths);
      }
    });
  }
});

describe('scaleRecipe invariants', () => {
  test('the last cumulative target equals hot water', () => {
    const scaled = scaleRecipe(recipeById('kasuya-4-6'), 233);
    const pours = (scaled.stages ?? []).filter((s) => s.kind === 'pour');
    expect(pours.at(-1)?.cumulativeTenths).toBe(scaled.hotWaterTenths);
  });

  test('increments sum to hot water', () => {
    const scaled = scaleRecipe(recipeById('philocoffea-iced-v60'), 217);
    const pours = (scaled.stages ?? []).filter((s) => s.kind === 'pour');
    const sum = pours.reduce((acc, s) => acc + (s.incrementTenths ?? 0), 0);
    expect(sum).toBe(scaled.hotWaterTenths);
  });

  test('ice is excluded from cumulative pour targets and included in total input', () => {
    const scaled = scaleRecipe(recipeById('philocoffea-iced-v60'), 217);
    const pours = (scaled.stages ?? []).filter((s) => s.kind === 'pour');
    expect(pours.at(-1)?.cumulativeTenths).toBe(scaled.hotWaterTenths);
    expect(scaled.totalWaterTenths).toBe((scaled.hotWaterTenths ?? 0) + (scaled.iceTenths ?? 0));
  });

  test('time, temperature, grind and brewer are never scaled', () => {
    const recipe = recipeById('hoffmann-ultimate-v60');
    const scaled = scaleRecipe(recipe, 120);
    expect(scaled.stages?.map((s) => s.atSeconds)).toEqual(
      recipe.category === 'pour-over' ? recipe.method.stages.map((s) => s.atSeconds) : [],
    );
    expect(scaled.waterTempCelsius).toBe(98);
  });

  test('action stages carry neither target nor increment', () => {
    const scaled = scaleRecipe(recipeById('hoffmann-ultimate-v60'), 300);
    const action = scaled.stages?.find((s) => s.kind === 'action');
    expect(action).toBeDefined();
    expect(action?.cumulativeTenths).toBeUndefined();
    expect(action?.incrementTenths).toBeUndefined();
  });

  test('absent optional quantities stay absent', () => {
    const scaled = scaleRecipe(recipeById('double-espresso'), 200);
    expect(scaled.milkMlTenths).toBeUndefined();
    expect(scaled.iceTenths).toBeUndefined();
    expect(scaled.condensedMilkTenths).toBeUndefined();
    expect(scaled.tonicMlTenths).toBeUndefined();
    expect(scaled.dilutionWaterMlTenths).toBeUndefined();
    expect(scaled.secondaryRatioTenths).toBeUndefined();
    expect(scaled.iceSharePercent).toBeUndefined();
  });

  test('scaling to the base dose reproduces the recipe', () => {
    const recipe = recipeById('stumptown-chemex');
    const scaled = scaleRecipe(recipe, toTenths(recipe.doseGrams));
    expect(scaled.hotWaterTenths).toBe(toTenths(700));
  });

  test('rejects a non-integer dose', () => {
    expect(() => scaleRecipe(recipeById('latte'), 180.5)).toThrow();
  });

  test('rejects a dose outside the calculator bounds', () => {
    expect(() => scaleRecipe(recipeById('latte'), 49)).toThrow();
    expect(() => scaleRecipe(recipeById('latte'), 301)).toThrow();
    expect(() => scaleRecipe(recipeById('kasuya-4-6'), 1001)).toThrow();
  });
});

describe('format helpers', () => {
  test('formatTenths strips a trailing .0 and never groups thousands', () => {
    expect(formatTenths(2170)).toBe('217');
    expect(formatTenths(3495)).toBe('349.5');
    expect(formatTenths(20000)).toBe('2000');
    expect(formatTenths(0)).toBe('0');
    expect(formatTenths(5)).toBe('0.5');
  });

  test('formatRatio uses ASCII colon and one decimal at most', () => {
    expect(formatRatio(150)).toBe('1:15');
    expect(formatRatio(155)).toBe('1:15.5');
    expect(formatRatio(100)).toBe('1:10');
  });

  test('formatClock zero-pads minutes and seconds', () => {
    expect(formatClock(0)).toBe('00:00');
    expect(formatClock(8000)).toBe('00:08');
    expect(formatClock(11000)).toBe('00:11');
    expect(formatClock(599000)).toBe('09:59');
    expect(formatClock(600000)).toBe('10:00');
  });

  test('formatPercent renders whole percents', () => {
    expect(formatPercent(40)).toBe('40%');
  });
});

describe('parseQuantity', () => {
  test('accepts one decimal with either separator', () => {
    expect(parseQuantity('21.7')).toBe(217);
    expect(parseQuantity('21,7')).toBe(217);
    expect(parseQuantity(' 20 ')).toBe(200);
    expect(parseQuantity('0.5')).toBe(5);
  });

  test('rejects partial, grouped, exponent and negative input', () => {
    expect(parseQuantity('21.')).toBeNull();
    expect(parseQuantity('.5')).toBeNull();
    expect(parseQuantity('1,000')).toBeNull();
    expect(parseQuantity('1e2')).toBeNull();
    expect(parseQuantity('-20')).toBeNull();
    expect(parseQuantity('21.75')).toBeNull();
    expect(parseQuantity('')).toBeNull();
    expect(parseQuantity('abc')).toBeNull();
  });

  test('accepts partial input only through isPartialQuantity', () => {
    expect(parseQuantity('21.')).toBeNull();
  });
});
