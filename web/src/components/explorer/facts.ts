import { BREWER_LABEL, GRIND_LABEL } from '@/components/labels';
import { formatTenths } from '@/core/format';
import type { AnyRecipe } from '@/core/model';
import { toTenths } from '@/core/tenths';

/**
 * The figures the explorer shows for a recipe, derived from its own data. The
 * same strings feed the featured card and the list cards, so both platforms
 * read one derivation instead of duplicating the arithmetic. Nothing here
 * invents a value: a missing figure stays `undefined` and the caller decides.
 */
export interface RecipeFacts {
  dose: string;
  water?: string;
  ice?: string;
  time: string;
  ratio?: string;
  temperature: string;
  grind?: string;
  /** `V60 · Medium` — the featured card's chip. */
  chip: string;
  /** `1:16.7 ratio · 92°C · Medium` — the featured card's meta line. */
  metaLine: string;
  /** `18g · 36g yield · 1:2 ratio · 65°C` — a list card's figure line. */
  figureLine: string;
}

function grams(value: number): string {
  return `${formatTenths(toTenths(value))}g`;
}

/** `2:45`, the sample's clock form (no leading zero on the minutes). */
function clock(seconds: number): string {
  const whole = Math.max(0, Math.floor(seconds));
  return `${Math.floor(whole / 60)}:${String(whole % 60).padStart(2, '0')}`;
}

function join(parts: readonly (string | undefined)[], separator: string): string {
  return parts.filter((part): part is string => part !== undefined).join(separator);
}

export function recipeFacts(recipe: AnyRecipe): RecipeFacts {
  const dose = grams(recipe.doseGrams);

  let water: string | undefined;
  let ice: string | undefined;
  let shotYield: string | undefined;
  let time: string;
  let temperature: string;
  let grind: string | undefined;
  let brewer: string | undefined;
  let total: number;

  if (recipe.category === 'pour-over') {
    const method = recipe.method;
    water = grams(method.hotWaterGrams);
    total = method.hotWaterGrams;
    time = clock(method.durationSeconds);
    temperature = `${method.waterTempCelsius}°C`;
    grind = GRIND_LABEL[method.grind];
    brewer = BREWER_LABEL[method.brewer];
    ice = method.iceGrams === undefined ? undefined : grams(method.iceGrams);
  } else {
    const method = recipe.method;
    total = method.yieldGrams;
    shotYield = grams(method.yieldGrams);
    time = clock(method.shotTargetSeconds);
    temperature = `${method.waterTempCelsius}°C`;
    // An espresso method has no grind field, so the chip carries no grind.
    grind = undefined;
    brewer = undefined;
    ice = method.iceGrams === undefined ? undefined : grams(method.iceGrams);
  }

  const ratio =
    recipe.doseGrams > 0 && total > 0
      ? `1:${formatTenths(Math.round((total / recipe.doseGrams) * 10))}`
      : undefined;

  const chip = join([brewer, grind], ' · ');

  const metaLine = join(
    [ratio === undefined ? undefined : `${ratio} ratio`, temperature],
    ' · ',
  );

  const figureLine = join(
    [
      dose,
      water,
      ice === undefined ? undefined : `${ice} ice`,
      shotYield === undefined ? undefined : `${shotYield} yield`,
      ratio === undefined ? undefined : `${ratio} ratio`,
      temperature,
    ],
    ' · ',
  );

  return { dose, water, ice, time, ratio, temperature, grind, chip, metaLine, figureLine };
}
