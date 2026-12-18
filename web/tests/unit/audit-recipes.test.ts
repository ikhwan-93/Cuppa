import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { describe, expect, test } from 'vitest';
import { auditCatalog } from '../../scripts/audit-recipes.mjs';

/**
 * The internal-arithmetic layer of the recipe correctness pass: every figure a
 * note claims about its own recipe, checked against the recipe's own data.
 * Source fidelity is a human job and is not checked here.
 */

interface Stage {
  atSeconds: number;
  kind: string;
  cumulativeWaterGrams?: number;
}

function pourStages(count: number, each: number, gapSeconds = 45): Stage[] {
  return Array.from({ length: count }, (_, index) => ({
    atSeconds: index * gapSeconds,
    kind: 'pour',
    cumulativeWaterGrams: each * (index + 1),
  }));
}

/** A 60 g bloom on a 20 g dose, then one 240 g main pour over 40 seconds. */
function bloomThenMain(): Stage[] {
  return [
    { atSeconds: 0, kind: 'pour', cumulativeWaterGrams: 60 },
    { atSeconds: 90, kind: 'pour', cumulativeWaterGrams: 300 },
  ];
}

function pourOver(note: string, method: Record<string, unknown> = {}, doseGrams = 20) {
  return {
    id: 'synthetic-pour-over',
    title: 'Synthetic',
    doseGrams,
    method: {
      brewer: 'v60',
      hotWaterGrams: 300,
      waterTempCelsius: 94,
      durationSeconds: 210,
      stages: pourStages(2, 150),
      ...method,
    },
    provenance: { kind: 'adaptation', note, sources: [] },
  };
}

function espresso(note: string, method: Record<string, unknown> = {}) {
  return {
    id: 'synthetic-espresso',
    title: 'Synthetic',
    doseGrams: 18,
    method: { yieldGrams: 36, waterTempCelsius: 93, shotTargetSeconds: 28, ...method },
    provenance: { kind: 'adaptation', note, sources: [] },
  };
}

function audit(recipe: unknown) {
  return auditCatalog({ schemaVersion: 1, recipes: [recipe] });
}

describe('ratio claims in a note', () => {
  test('accepts a ratio that matches the water and the dose', () => {
    expect(audit(pourOver('Cuppa brews this at 1:15.')).errors).toEqual([]);
  });

  test('reports a ratio the data does not produce', () => {
    const errors = audit(pourOver('Cuppa brews this at 1:16.')).errors;
    expect(errors).toHaveLength(1);
    expect(errors[0]?.check).toBe('ratio');
  });

  test('accepts a ratio range that contains the real ratio', () => {
    expect(audit(pourOver('The source allows 1:14-1:17.')).errors).toEqual([]);
  });

  test('reports a ratio range that excludes the real ratio', () => {
    const errors = audit(pourOver('The source allows 1:16-1:18.')).errors;
    expect(errors).toHaveLength(1);
    expect(errors[0]?.check).toBe('ratio');
  });

  test('counts weighed ice as part of the water', () => {
    const recipe = pourOver('A 1:16 split in half.', { hotWaterGrams: 160, iceGrams: 160 });
    expect(audit(recipe).errors).toEqual([]);
  });

  test('ignores a coffee-to-milk ratio on an espresso recipe', () => {
    expect(audit(espresso('The source keeps a 1:1 coffee-to-milk ratio.')).errors).toEqual([]);
  });

  test('ignores a stage timestamp that is not a ratio claim', () => {
    // A pour at 70 s means `at 1:10` is a time, not the 1:10 ratio the recipe
    // does not brew (150 g + 70 g on 16 g is 1:13.75).
    const recipe = pourOver('Pour 50 g at 1:10.', {
      hotWaterGrams: 150,
      iceGrams: 70,
      durationSeconds: 130,
      stages: [
        { atSeconds: 0, kind: 'pour', cumulativeWaterGrams: 40 },
        { atSeconds: 40, kind: 'pour', cumulativeWaterGrams: 100 },
        { atSeconds: 70, kind: 'pour', cumulativeWaterGrams: 150 },
      ],
    }, 16);
    expect(audit(recipe).errors).toEqual([]);
  });

  test('still checks a ratio claim that happens to equal a stage time', () => {
    // 1:90 is a ratio claim, not a timestamp: the seconds field makes it invalid
    // as a clock, and no time word introduces it.
    const errors = audit(pourOver('The source brews this at 1:90.')).errors;
    expect(errors).toHaveLength(1);
    expect(errors[0]?.check).toBe('ratio');
  });

  test('still checks a ratio claim introduced by a time word', () => {
    // `finishing at 1:16` is a real 1:16 ratio claim because 96 s is not one of
    // this recipe's stage times or its duration.
    const errors = audit(pourOver('The source brews this finishing at 1:16.')).errors;
    expect(errors).toHaveLength(1);
    expect(errors[0]?.check).toBe('ratio');
  });
});

describe('temperature claims in a note', () => {
  test('accepts a Celsius figure the recipe actually uses', () => {
    expect(audit(pourOver('Cuppa selects 94 °C as a starting temperature.')).errors).toEqual([]);
  });

  test('reports a Celsius figure the recipe does not use', () => {
    const errors = audit(pourOver('Cuppa selects 97 °C as a starting temperature.')).errors;
    expect(errors).toHaveLength(1);
    expect(errors[0]?.check).toBe('celsius');
  });

  test('accepts a Celsius range that contains the recipe temperature', () => {
    expect(audit(pourOver('The source allows 85-100 °C.')).errors).toEqual([]);
  });

  test('reports a Celsius range that excludes the recipe temperature', () => {
    const errors = audit(pourOver('The source allows 60-70 °C.')).errors;
    expect(errors).toHaveLength(1);
    expect(errors[0]?.check).toBe('celsius');
  });

  test('accepts a milk temperature claim', () => {
    const recipe = espresso('Cuppa records 66 °C for the milk.', { milkMl: 120, milkTempCelsius: 66 });
    expect(audit(recipe).errors).toEqual([]);
  });

  test('accepts a Fahrenheit conversion that is arithmetically right', () => {
    const recipe = pourOver('205 °F rounds to 96 °C.', { waterTempCelsius: 96 });
    expect(audit(recipe).errors).toEqual([]);
  });

  test('reports a Fahrenheit conversion that is arithmetically wrong', () => {
    const errors = audit(pourOver('205 °F rounds to 99 °C.', { waterTempCelsius: 99 })).errors;
    expect(errors).toHaveLength(1);
    expect(errors[0]?.check).toBe('fahrenheit');
  });
});

describe('volume claims in a note', () => {
  test('accepts a US fluid ounce claim that rounds to the stated millilitres', () => {
    const note = 'The reference uses four US fl oz of steamed milk. Cuppa rounds to a 120 mL input measure.';
    expect(audit(espresso(note)).errors).toEqual([]);
  });

  test('reports a US fluid ounce claim that is far from the stated millilitres', () => {
    const note = 'The reference uses four US fl oz of steamed milk. Cuppa rounds to a 200 mL input measure.';
    const errors = audit(espresso(note)).errors;
    expect(errors).toHaveLength(1);
    expect(errors[0]?.check).toBe('fluid-ounces');
  });
});

describe('pour claims in a note', () => {
  test('accepts a pour count that matches the stages', () => {
    const recipe = pourOver('The source publishes five equal pours.', { stages: pourStages(5, 60) });
    expect(audit(recipe).errors).toEqual([]);
  });

  test('reports a pour count that does not match the stages', () => {
    const recipe = pourOver('The source publishes five equal pours.', { stages: pourStages(4, 75) });
    const errors = audit(recipe).errors;
    expect(errors).toHaveLength(1);
    expect(errors[0]?.check).toBe('pour-count');
  });

  test('reports unequal pours when the note claims equal ones', () => {
    const stages = [...pourStages(4, 60), { atSeconds: 180, kind: 'pour', cumulativeWaterGrams: 360 }];
    const recipe = pourOver('The source publishes five equal pours.', { stages, durationSeconds: 225 });
    const errors = audit(recipe).errors;
    expect(errors.map((entry) => entry.check)).toContain('equal-pours');
  });

  test('accepts a bloom multiple that matches the first pour', () => {
    const recipe = pourOver('The source uses a 3× bloom.', { stages: bloomThenMain() });
    expect(audit(recipe).errors).toEqual([]);
  });

  test('reports a bloom multiple that does not match the first pour', () => {
    const recipe = pourOver('The source uses a 4× bloom.', { stages: bloomThenMain() });
    const errors = audit(recipe).errors;
    expect(errors).toHaveLength(1);
    expect(errors[0]?.check).toBe('bloom-multiple');
  });

  test('accepts a flow claim that contains the fastest pour', () => {
    const stages = [
      { atSeconds: 0, kind: 'pour', cumulativeWaterGrams: 60 },
      { atSeconds: 90, kind: 'pour', cumulativeWaterGrams: 300 },
    ];
    const recipe = pourOver('The source pours at roughly 6-8 g/s.', { stages, durationSeconds: 130 });
    expect(audit(recipe).errors).toEqual([]);
  });

  test('reports a flow claim that excludes the fastest pour', () => {
    const stages = [
      { atSeconds: 0, kind: 'pour', cumulativeWaterGrams: 60 },
      { atSeconds: 90, kind: 'pour', cumulativeWaterGrams: 300 },
    ];
    const recipe = pourOver('The source pours at roughly 2-4 g/s.', { stages, durationSeconds: 130 });
    const errors = audit(recipe).errors;
    expect(errors).toHaveLength(1);
    expect(errors[0]?.check).toBe('flow-claim');
  });
});

describe('flow rate warnings', () => {
  test('warns about a pour that needs more than 8 g per second without failing', () => {
    const stages = [
      { atSeconds: 0, kind: 'pour', cumulativeWaterGrams: 60 },
      { atSeconds: 45, kind: 'pour', cumulativeWaterGrams: 200 },
      { atSeconds: 60, kind: 'pour', cumulativeWaterGrams: 345 },
    ];
    const result = audit(pourOver('Stumptown prescribes this pace.', { stages, hotWaterGrams: 345 }));
    expect(result.errors).toEqual([]);
    expect(result.warnings).toHaveLength(1);
    expect(result.warnings[0]?.check).toBe('flow-rate');
  });

  test('does not warn at exactly 8 g per second', () => {
    const stages = [
      { atSeconds: 0, kind: 'pour', cumulativeWaterGrams: 60 },
      { atSeconds: 45, kind: 'pour', cumulativeWaterGrams: 300 },
      { atSeconds: 75, kind: 'pour', cumulativeWaterGrams: 500 },
    ];
    const recipe = pourOver('A steady main pour.', { stages, hotWaterGrams: 500, durationSeconds: 210 });
    expect(audit(recipe).warnings).toEqual([]);
  });
});

describe('the shipped catalog', () => {
  const seed = JSON.parse(
    readFileSync(fileURLToPath(new URL('../../../shared/recipes.json', import.meta.url)), 'utf8'),
  ) as unknown;
  const result = auditCatalog(seed);

  test('carries no internal-arithmetic error', () => {
    expect(result.errors).toEqual([]);
  });

  test('warns only about the Stumptown Kalita second pour, which its source prescribes', () => {
    expect(result.warnings.map((entry) => `${entry.id}:${entry.check}`)).toEqual([
      'stumptown-kalita:flow-rate',
    ]);
  });
});
