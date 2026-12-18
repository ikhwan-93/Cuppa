/**
 * Canonical discriminated DTOs. Wire keys are case-sensitive; optional fields
 * are omitted, never `null`. See docs/02-DATA-SCHEMA.md.
 */

export type Category = 'espresso' | 'pour-over';
export type Temperature = 'hot' | 'iced';
export type Brewer = 'v60' | 'kalita-wave' | 'chemex' | 'other';
export type Grind = 'fine' | 'medium-fine' | 'medium' | 'medium-coarse' | 'coarse';

export interface Source {
  title: string;
  publisher: string;
  url: string;
}

export interface Provenance {
  kind: 'published-baseline' | 'adaptation' | 'house';
  note: string;
  sources: Source[];
}

export interface StageFields {
  atSeconds: number;
  label: string;
  instruction: string;
}

export interface PourStage extends StageFields {
  kind: 'pour';
  cumulativeWaterGrams: number;
}

export interface ActionStage extends StageFields {
  kind: 'action';
  cumulativeWaterGrams?: never;
}

export type Stage = PourStage | ActionStage;

export interface PourOverMethod {
  brewer: Brewer;
  hotWaterGrams: number;
  iceGrams?: number;
  waterTempCelsius: number;
  grind: Grind;
  durationSeconds: number;
  stages: Stage[];
}

export interface EspressoMethod {
  yieldGrams: number;
  waterTempCelsius: number;
  shotTargetSeconds: number;
  milkMl?: number;
  milkTempCelsius?: number;
  iceGrams?: number;
  condensedMilkGrams?: number;
  tonicMl?: number;
  dilutionWaterMl?: number;
  /** Optional flavourings; espresso only, allowed hot or iced, scaled with the dose. */
  cocoaGrams?: number;
  sugarGrams?: number;
  syrupMl?: number;
  caramelMl?: number;
}

export interface RecipeBase {
  id: string;
  title: string;
  summary: string;
  temperature: Temperature;
  doseGrams: number;
  preparation: string[];
  assembly: string[];
}

export interface PourOverRecipe extends RecipeBase {
  category: 'pour-over';
  method: PourOverMethod;
}

export interface EspressoRecipe extends RecipeBase {
  category: 'espresso';
  method: EspressoMethod;
}

export type Recipe = PourOverRecipe | EspressoRecipe;

export type CuratedRecipe = Recipe & {
  provenance: Provenance;
  createdAt?: never;
  updatedAt?: never;
};

export type CustomRecipe = Recipe & {
  createdAt: string;
  updatedAt: string;
  provenance?: never;
};

export interface RecipeCatalog {
  schemaVersion: 1;
  recipes: CuratedRecipe[];
}

export interface Backup {
  format: 'cuppa-backup';
  schemaVersion: 1;
  exportedAt: string;
  recipes: CustomRecipe[];
  favoriteIds: string[];
}

/** A recipe that may come from either namespace, used by merged views. */
export type AnyRecipe = CuratedRecipe | CustomRecipe;

export function isPourOver(recipe: Recipe): recipe is PourOverRecipe {
  return recipe.category === 'pour-over';
}

export function isEspresso(recipe: Recipe): recipe is EspressoRecipe {
  return recipe.category === 'espresso';
}

export function isCustomRecipe(recipe: AnyRecipe): recipe is CustomRecipe {
  return typeof (recipe as CustomRecipe).createdAt === 'string';
}
