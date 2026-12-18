import { toTenths } from './tenths';
import type { Category, Recipe, Stage, Temperature } from './model';

export { toTenths } from './tenths';

/** Nearest integer division, ties up. `n >= 0`, `d > 0`. */
export function roundDiv(n: number, d: number): number {
  if (!Number.isInteger(n) || !Number.isInteger(d) || d <= 0) {
    throw new RangeError('roundDiv requires an integer numerator and a positive integer divisor');
  }
  return Math.floor((2 * n + d) / (2 * d));
}

/** Calculator input bounds, in tenths of a gram. Mirrors doc 02 ranges. */
export const DOSE_BOUNDS_TENTHS: Record<Category, { min: number; max: number }> = {
  espresso: { min: 50, max: 300 },
  'pour-over': { min: 50, max: 1000 },
};

/** Parses a UI quantity field to tenths. Accepts `.` or `,` as decimal separator. */
export function parseQuantity(text: string): number | null {
  const match = /^([0-9]+)(?:[.,]([0-9]))?$/.exec(text.trim());
  if (match === null) return null;
  const whole = match[1];
  if (whole === undefined) return null;
  const fraction = match[2] === undefined ? 0 : Number(match[2]);
  const tenths = Number(whole) * 10 + fraction;
  if (!Number.isSafeInteger(tenths)) return null;
  return tenths;
}

export interface ScaledStage {
  atSeconds: number;
  kind: 'pour' | 'action';
  label: string;
  instruction: string;
  /** Cumulative hot water after a fresh tare, pour stages only. */
  cumulativeTenths?: number;
  /** This pour's incremental dose, pour stages only. */
  incrementTenths?: number;
}

export interface ScaledRecipe {
  recipeId: string;
  category: Category;
  temperature: Temperature;
  doseTenths: number;
  baseDoseTenths: number;
  waterTempCelsius: number;
  hotWaterTenths?: number;
  iceTenths?: number;
  totalWaterTenths?: number;
  yieldTenths?: number;
  shotTargetSeconds?: number;
  milkMlTenths?: number;
  milkTempCelsius?: number;
  condensedMilkTenths?: number;
  tonicMlTenths?: number;
  dilutionWaterMlTenths?: number;
  /** Flavourings, in tenths of a gram or millilitre. */
  cocoaTenths?: number;
  sugarTenths?: number;
  syrupTenths?: number;
  caramelTenths?: number;
  stages?: ScaledStage[];
  /** `1:<value>` numerator in tenths, from unrounded base quantities. */
  ratioTenths: number;
  /** Iced pour-over only: coffee : hot water. */
  secondaryRatioTenths?: number;
  /** Iced pour-over only: whole percent of total brew water that is ice. */
  iceSharePercent?: number;
  /** Scaling collapsed a target or rounded an ingredient to zero. */
  tooSmall: boolean;
}

function scaleTenths(baseTenths: number, doseTenths: number, baseDoseTenths: number): number {
  return roundDiv(baseTenths * doseTenths, baseDoseTenths);
}

function scaleStage(stage: Stage, doseTenths: number, baseDoseTenths: number, previousTenths: number): {
  scaled: ScaledStage;
  cumulativeTenths: number | null;
} {
  if (stage.kind === 'action') {
    return {
      scaled: {
        atSeconds: stage.atSeconds,
        kind: 'action',
        label: stage.label,
        instruction: stage.instruction,
      },
      cumulativeTenths: null,
    };
  }
  const cumulativeTenths = scaleTenths(toTenths(stage.cumulativeWaterGrams), doseTenths, baseDoseTenths);
  return {
    scaled: {
      atSeconds: stage.atSeconds,
      kind: 'pour',
      label: stage.label,
      instruction: stage.instruction,
      cumulativeTenths,
      incrementTenths: cumulativeTenths - previousTenths,
    },
    cumulativeTenths,
  };
}

/**
 * Scales a recipe to a requested dose. All arithmetic is integer tenths; the
 * scale factor is never rounded and displayed values are never fed back.
 */
export function scaleRecipe(recipe: Recipe, doseTenths: number): ScaledRecipe {
  if (!Number.isInteger(doseTenths)) {
    throw new RangeError('doseTenths must be an integer number of tenths');
  }
  const bounds = DOSE_BOUNDS_TENTHS[recipe.category];
  if (doseTenths < bounds.min || doseTenths > bounds.max) {
    throw new RangeError('dose is outside the calculator bounds');
  }

  const baseDoseTenths = toTenths(recipe.doseGrams);
  const scaled: ScaledRecipe = {
    recipeId: recipe.id,
    category: recipe.category,
    temperature: recipe.temperature,
    doseTenths,
    baseDoseTenths,
    waterTempCelsius: recipe.method.waterTempCelsius,
    ratioTenths: 0,
    tooSmall: false,
  };

  if (recipe.category === 'pour-over') {
    const method = recipe.method;
    const baseHotTenths = toTenths(method.hotWaterGrams);
    const hotWaterTenths = scaleTenths(baseHotTenths, doseTenths, baseDoseTenths);
    scaled.hotWaterTenths = hotWaterTenths;
    if (hotWaterTenths <= 0) scaled.tooSmall = true;

    let baseIceTenths = 0;
    if (method.iceGrams !== undefined) {
      baseIceTenths = toTenths(method.iceGrams);
      const iceTenths = scaleTenths(baseIceTenths, doseTenths, baseDoseTenths);
      scaled.iceTenths = iceTenths;
      if (iceTenths <= 0) scaled.tooSmall = true;
    }
    scaled.totalWaterTenths = hotWaterTenths + (scaled.iceTenths ?? 0);

    let previousTenths = 0;
    const stages: ScaledStage[] = [];
    for (const stage of method.stages) {
      const { scaled: scaledStage, cumulativeTenths } = scaleStage(stage, doseTenths, baseDoseTenths, previousTenths);
      if (cumulativeTenths !== null) {
        if (cumulativeTenths <= previousTenths) scaled.tooSmall = true;
        previousTenths = cumulativeTenths;
      }
      stages.push(scaledStage);
    }
    scaled.stages = stages;

    scaled.ratioTenths = roundDiv(10 * (baseHotTenths + baseIceTenths), baseDoseTenths);
    if (baseIceTenths > 0) {
      scaled.secondaryRatioTenths = roundDiv(10 * baseHotTenths, baseDoseTenths);
      scaled.iceSharePercent = roundDiv(100 * baseIceTenths, baseHotTenths + baseIceTenths);
    }
    return scaled;
  }

  const method = recipe.method;
  const baseYieldTenths = toTenths(method.yieldGrams);
  const yieldTenths = scaleTenths(baseYieldTenths, doseTenths, baseDoseTenths);
  scaled.yieldTenths = yieldTenths;
  scaled.shotTargetSeconds = method.shotTargetSeconds;
  if (yieldTenths <= 0) scaled.tooSmall = true;

  const optionalQuantities: [keyof typeof method, number | undefined][] = [
    ['milkMl', method.milkMl],
    ['iceGrams', method.iceGrams],
    ['condensedMilkGrams', method.condensedMilkGrams],
    ['tonicMl', method.tonicMl],
    ['dilutionWaterMl', method.dilutionWaterMl],
    ['cocoaGrams', method.cocoaGrams],
    ['sugarGrams', method.sugarGrams],
    ['syrupMl', method.syrupMl],
    ['caramelMl', method.caramelMl],
  ];

  for (const [key, value] of optionalQuantities) {
    if (value === undefined) continue;
    const scaledTenths = scaleTenths(toTenths(value), doseTenths, baseDoseTenths);
    if (scaledTenths <= 0) scaled.tooSmall = true;
    if (key === 'milkMl') scaled.milkMlTenths = scaledTenths;
    if (key === 'iceGrams') scaled.iceTenths = scaledTenths;
    if (key === 'condensedMilkGrams') scaled.condensedMilkTenths = scaledTenths;
    if (key === 'tonicMl') scaled.tonicMlTenths = scaledTenths;
    if (key === 'dilutionWaterMl') scaled.dilutionWaterMlTenths = scaledTenths;
    if (key === 'cocoaGrams') scaled.cocoaTenths = scaledTenths;
    if (key === 'sugarGrams') scaled.sugarTenths = scaledTenths;
    if (key === 'syrupMl') scaled.syrupTenths = scaledTenths;
    if (key === 'caramelMl') scaled.caramelTenths = scaledTenths;
  }

  if (method.milkTempCelsius !== undefined) {
    scaled.milkTempCelsius = method.milkTempCelsius;
  }

  scaled.ratioTenths = roundDiv(10 * baseYieldTenths, baseDoseTenths);
  return scaled;
}
