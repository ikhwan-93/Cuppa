import { fail, ok, type Issue, type IssueCode, type Result } from './errors';
import { parseStrictJson } from './strict-json';
import { hasTenthsQuantum, toTenths } from './tenths';
import type {
  ActionStage,
  Backup,
  Brewer,
  Category,
  CuratedRecipe,
  CustomRecipe,
  EspressoMethod,
  Grind,
  PourOverMethod,
  PourStage,
  Provenance,
  Recipe,
  RecipeCatalog,
  Source,
  Stage,
  Temperature,
} from './model';

export { toTenths } from './tenths';

const CURATED_ID_PATTERN = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;
const CUSTOM_ID_PATTERN =
  /^custom-[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;
const TIMESTAMP_PATTERN = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{3}Z$/;
const CONTROL_PATTERN = /[\u0000-\u001F\u007F-\u009F]/u;

const CATEGORIES: readonly Category[] = ['espresso', 'pour-over'];
const TEMPERATURES: readonly Temperature[] = ['hot', 'iced'];
const BREWERS: readonly Brewer[] = ['v60', 'kalita-wave', 'chemex', 'other'];
const GRINDS: readonly Grind[] = ['fine', 'medium-fine', 'medium', 'medium-coarse', 'coarse'];
const PROVENANCE_KINDS: readonly Provenance['kind'][] = ['published-baseline', 'adaptation', 'house'];

const MAX_CATALOG_ENTRIES = 1000;
const MAX_CUSTOM_RECIPES = 500;
const MAX_FAVORITE_IDS = 1500;
const RELEASE_MIN_ENTRIES = 16;
const RELEASE_MAX_ENTRIES = 24;

export interface CatalogOptions {
  /** Release builds additionally assert 16–24 curated entries. */
  release?: boolean;
}

export function isCuratedId(id: string): boolean {
  return id.length >= 3 && id.length <= 64 && CURATED_ID_PATTERN.test(id) && !id.startsWith('custom-');
}

export function isCustomId(id: string): boolean {
  return CUSTOM_ID_PATTERN.test(id);
}

/** NFC-normalizes and trims Unicode White_Space at both ends. */
export function normalizeText(value: string): string {
  return value.normalize('NFC').replace(/^\s+/u, '').replace(/\s+$/u, '');
}

function scalarLength(value: string): number {
  return [...value].length;
}

function isPlainObject(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function join(base: string, segment: string | number): string {
  return `${base}/${segment}`;
}

class Collector {
  readonly issues: Issue[] = [];

  add(path: string, code: IssueCode): void {
    this.issues.push({ path, code });
  }

  get ok(): boolean {
    return this.issues.length === 0;
  }
}

function checkKeys(
  value: Record<string, unknown>,
  base: string,
  required: readonly string[],
  optional: readonly string[],
  collector: Collector,
): void {
  for (const key of Object.keys(value)) {
    if (!required.includes(key) && !optional.includes(key)) {
      collector.add(join(base, key), 'invalid_field');
    }
  }
  for (const key of required) {
    if (!Object.prototype.hasOwnProperty.call(value, key)) {
      collector.add(join(base, key), 'required');
    }
  }
}

function checkText(
  value: unknown,
  path: string,
  min: number,
  max: number,
  collector: Collector,
): string | null {
  if (typeof value !== 'string') {
    collector.add(path, 'invalid_field');
    return null;
  }
  const normalized = normalizeText(value);
  if (CONTROL_PATTERN.test(normalized)) {
    collector.add(path, 'invalid_field');
    return null;
  }
  const length = scalarLength(normalized);
  if (length < min) {
    collector.add(path, min <= 1 ? 'required' : 'out_of_range');
    return null;
  }
  if (length > max) {
    collector.add(path, 'out_of_range');
    return null;
  }
  return normalized;
}

function checkTextList(
  value: unknown,
  path: string,
  minItems: number,
  maxItems: number,
  itemMin: number,
  itemMax: number,
  collector: Collector,
): string[] | null {
  if (!Array.isArray(value)) {
    collector.add(path, 'invalid_field');
    return null;
  }
  if (value.length < minItems || value.length > maxItems) {
    collector.add(path, 'out_of_range');
    return null;
  }
  const items: string[] = [];
  let valid = true;
  value.forEach((item, index) => {
    const text = checkText(item, join(path, index), itemMin, itemMax, collector);
    if (text === null) {
      valid = false;
      return;
    }
    items.push(text);
  });
  return valid ? items : null;
}

function checkQuantity(
  value: unknown,
  path: string,
  min: number,
  max: number,
  collector: Collector,
): number | null {
  if (typeof value !== 'number' || !Number.isFinite(value)) {
    collector.add(path, 'invalid_field');
    return null;
  }
  if (!hasTenthsQuantum(value)) {
    collector.add(path, 'invalid_field');
    return null;
  }
  if (value < min || value > max) {
    collector.add(path, 'out_of_range');
    return null;
  }
  return value;
}

function checkInteger(
  value: unknown,
  path: string,
  min: number,
  max: number,
  collector: Collector,
): number | null {
  if (typeof value !== 'number' || !Number.isFinite(value) || !Number.isInteger(value)) {
    collector.add(path, 'invalid_field');
    return null;
  }
  if (value < min || value > max) {
    collector.add(path, 'out_of_range');
    return null;
  }
  return value;
}

function checkEnum<T extends string>(
  value: unknown,
  path: string,
  allowed: readonly T[],
  collector: Collector,
): T | null {
  if (typeof value !== 'string' || !allowed.includes(value as T)) {
    collector.add(path, 'invalid_field');
    return null;
  }
  return value as T;
}

function isCanonicalTimestamp(value: unknown): value is string {
  if (typeof value !== 'string' || !TIMESTAMP_PATTERN.test(value)) return false;
  const year = Number(value.slice(0, 4));
  const month = Number(value.slice(5, 7));
  const day = Number(value.slice(8, 10));
  const hour = Number(value.slice(11, 13));
  const minute = Number(value.slice(14, 16));
  const second = Number(value.slice(17, 19));
  if (year < 1 || year > 9999) return false;
  if (month < 1 || month > 12) return false;
  if (day < 1 || day > daysInMonth(year, month)) return false;
  if (hour > 23 || minute > 59 || second > 59) return false;
  return true;
}

function daysInMonth(year: number, month: number): number {
  const lengths = [31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31];
  if (month === 2 && isLeapYear(year)) return 29;
  return lengths[month - 1] ?? 0;
}

function isLeapYear(year: number): boolean {
  return (year % 4 === 0 && year % 100 !== 0) || year % 400 === 0;
}

function isValidSourceUrl(value: string): boolean {
  if (value.length < 1 || scalarLength(value) > 2048) return false;
  let url: URL;
  try {
    url = new URL(value);
  } catch {
    return false;
  }
  if (url.protocol !== 'https:') return false;
  if (url.hostname.length === 0) return false;
  if (url.username.length > 0 || url.password.length > 0) return false;
  return true;
}

function validateProvenance(value: unknown, path: string, collector: Collector): Provenance | null {
  if (!isPlainObject(value)) {
    collector.add(path, 'invalid_field');
    return null;
  }
  checkKeys(value, path, ['kind', 'note', 'sources'], [], collector);

  const kind = checkEnum(value.kind, join(path, 'kind'), PROVENANCE_KINDS, collector);
  const note = checkText(value.note, join(path, 'note'), 1, 600, collector);

  let sources: Source[] | null = null;
  const rawSources = value.sources;
  const sourcesPath = join(path, 'sources');
  if (!Array.isArray(rawSources)) {
    collector.add(sourcesPath, 'invalid_field');
  } else if (rawSources.length < 1 || rawSources.length > 6) {
    collector.add(sourcesPath, 'out_of_range');
  } else {
    const collected: Source[] = [];
    let valid = true;
    rawSources.forEach((raw, index) => {
      const sourcePath = join(sourcesPath, index);
      if (!isPlainObject(raw)) {
        collector.add(sourcePath, 'invalid_field');
        valid = false;
        return;
      }
      checkKeys(raw, sourcePath, ['title', 'publisher', 'url'], [], collector);
      const title = checkText(raw.title, join(sourcePath, 'title'), 1, 130, collector);
      const publisher = checkText(raw.publisher, join(sourcePath, 'publisher'), 1, 100, collector);
      const url = checkText(raw.url, join(sourcePath, 'url'), 1, 2048, collector);
      if (url !== null && !isValidSourceUrl(url)) {
        collector.add(join(sourcePath, 'url'), 'invalid_field');
        valid = false;
        return;
      }
      if (title === null || publisher === null || url === null) {
        valid = false;
        return;
      }
      collected.push({ title, publisher, url });
    });
    sources = valid ? collected : null;
  }

  if (kind === null || note === null || sources === null) return null;
  return { kind, note, sources };
}

function validateStages(
  value: unknown,
  path: string,
  durationSeconds: number,
  hotWaterGrams: number,
  collector: Collector,
): Stage[] | null {
  if (!Array.isArray(value)) {
    collector.add(path, 'invalid_field');
    return null;
  }
  if (value.length < 1 || value.length > 20) {
    collector.add(path, 'out_of_range');
    return null;
  }

  const hotWaterTenths = toTenths(hotWaterGrams);
  const stages: Stage[] = [];
  let previousSeconds = -1;
  let previousPourTenths = 0;
  let lastPourIndex = -1;
  let lastPourTenths = -1;
  let valid = true;

  value.forEach((raw, index) => {
    const stagePath = join(path, index);
    if (!isPlainObject(raw)) {
      collector.add(stagePath, 'invalid_field');
      valid = false;
      return;
    }

    const kind = checkEnum(raw.kind, join(stagePath, 'kind'), ['pour', 'action'] as const, collector);
    checkKeys(
      raw,
      stagePath,
      kind === 'action'
        ? ['atSeconds', 'kind', 'label', 'instruction']
        : ['atSeconds', 'kind', 'label', 'instruction', 'cumulativeWaterGrams'],
      [],
      collector,
    );

    const atSeconds = checkInteger(raw.atSeconds, join(stagePath, 'atSeconds'), 0, 1_800, collector);
    const label = checkText(raw.label, join(stagePath, 'label'), 1, 48, collector);
    const instruction = checkText(raw.instruction, join(stagePath, 'instruction'), 1, 280, collector);

    if (atSeconds !== null) {
      if (atSeconds >= durationSeconds) {
        collector.add(join(stagePath, 'atSeconds'), 'schedule_invalid');
        valid = false;
      } else if (atSeconds <= previousSeconds) {
        collector.add(join(stagePath, 'atSeconds'), 'schedule_invalid');
        valid = false;
      } else {
        previousSeconds = atSeconds;
      }
    }

    if (kind === 'action') {
      if (Object.prototype.hasOwnProperty.call(raw, 'cumulativeWaterGrams')) {
        collector.add(join(stagePath, 'cumulativeWaterGrams'), 'invalid_field');
        valid = false;
        return;
      }
      if (atSeconds === null || label === null || instruction === null) {
        valid = false;
        return;
      }
      const action: ActionStage = { atSeconds, kind: 'action', label, instruction };
      stages.push(action);
      return;
    }

    if (kind === null) {
      valid = false;
      return;
    }

    const cumulativePath = join(stagePath, 'cumulativeWaterGrams');
    if (!Object.prototype.hasOwnProperty.call(raw, 'cumulativeWaterGrams')) {
      collector.add(cumulativePath, 'required');
      valid = false;
      return;
    }
    const cumulative = checkQuantity(raw.cumulativeWaterGrams, cumulativePath, 0.1, 2000, collector);
    if (cumulative === null || atSeconds === null || label === null || instruction === null) {
      valid = false;
      return;
    }
    const cumulativeTenths = toTenths(cumulative);
    if (cumulativeTenths <= previousPourTenths) {
      collector.add(cumulativePath, 'schedule_invalid');
      valid = false;
      return;
    }
    if (cumulativeTenths > hotWaterTenths) {
      collector.add(cumulativePath, 'out_of_range');
      valid = false;
      return;
    }
    previousPourTenths = cumulativeTenths;
    lastPourIndex = index;
    lastPourTenths = cumulativeTenths;
    const pour: PourStage = {
      atSeconds,
      kind: 'pour',
      label,
      instruction,
      cumulativeWaterGrams: cumulative,
    };
    stages.push(pour);
  });

  if (!valid) return null;

  const first = stages[0];
  if (first === undefined || first.kind !== 'pour') {
    collector.add(join(path, 0), 'schedule_invalid');
    return null;
  }
  if (first.atSeconds !== 0) {
    collector.add(join(path, '0/atSeconds'), 'schedule_invalid');
    return null;
  }
  if (lastPourIndex < 0 || lastPourTenths !== hotWaterTenths) {
    const target = lastPourIndex >= 0 ? lastPourIndex : 0;
    collector.add(join(join(path, target), 'cumulativeWaterGrams'), 'schedule_invalid');
    return null;
  }

  return stages;
}

function validatePourOverMethod(
  value: unknown,
  path: string,
  temperature: Temperature,
  collector: Collector,
): PourOverMethod | null {
  if (!isPlainObject(value)) {
    collector.add(path, 'invalid_field');
    return null;
  }
  const required = ['brewer', 'hotWaterGrams', 'waterTempCelsius', 'grind', 'durationSeconds', 'stages'];
  const optional = ['iceGrams'];
  checkKeys(value, path, required, optional, collector);

  const brewer = checkEnum(value.brewer, join(path, 'brewer'), BREWERS, collector);
  const grind = checkEnum(value.grind, join(path, 'grind'), GRINDS, collector);
  const hotWaterGrams = checkQuantity(value.hotWaterGrams, join(path, 'hotWaterGrams'), 10, 2000, collector);
  const waterTempCelsius = checkInteger(value.waterTempCelsius, join(path, 'waterTempCelsius'), 75, 100, collector);
  const durationSeconds = checkInteger(value.durationSeconds, join(path, 'durationSeconds'), 15, 1800, collector);

  let iceGrams: number | undefined;
  const icePath = join(path, 'iceGrams');
  if (temperature === 'iced') {
    if (!Object.prototype.hasOwnProperty.call(value, 'iceGrams')) {
      collector.add(icePath, 'required');
    } else {
      const ice = checkQuantity(value.iceGrams, icePath, 1, 1500, collector);
      if (ice !== null) iceGrams = ice;
    }
  } else if (Object.prototype.hasOwnProperty.call(value, 'iceGrams')) {
    collector.add(icePath, 'invalid_field');
  }

  let stages: Stage[] | null = null;
  if (hotWaterGrams !== null && durationSeconds !== null) {
    stages = validateStages(value.stages, join(path, 'stages'), durationSeconds, hotWaterGrams, collector);
  } else {
    collector.add(join(path, 'stages'), 'invalid_field');
  }

  if (brewer === null || grind === null || hotWaterGrams === null || waterTempCelsius === null) return null;
  if (durationSeconds === null || stages === null) return null;

  const method: PourOverMethod = {
    brewer,
    hotWaterGrams,
    waterTempCelsius,
    grind,
    durationSeconds,
    stages,
  };
  if (iceGrams !== undefined) method.iceGrams = iceGrams;
  return method;
}

function validateEspressoMethod(
  value: unknown,
  path: string,
  temperature: Temperature,
  collector: Collector,
): EspressoMethod | null {
  if (!isPlainObject(value)) {
    collector.add(path, 'invalid_field');
    return null;
  }
  const required = ['yieldGrams', 'waterTempCelsius', 'shotTargetSeconds'];
  const optional = [
    'milkMl',
    'milkTempCelsius',
    'iceGrams',
    'condensedMilkGrams',
    'tonicMl',
    'dilutionWaterMl',
    'cocoaGrams',
    'sugarGrams',
    'syrupMl',
    'caramelMl',
  ];
  checkKeys(value, path, required, optional, collector);

  const yieldGrams = checkQuantity(value.yieldGrams, join(path, 'yieldGrams'), 5, 150, collector);
  const waterTempCelsius = checkInteger(value.waterTempCelsius, join(path, 'waterTempCelsius'), 80, 100, collector);
  const shotTargetSeconds = checkInteger(value.shotTargetSeconds, join(path, 'shotTargetSeconds'), 5, 120, collector);

  let milkMl: number | undefined;
  if (Object.prototype.hasOwnProperty.call(value, 'milkMl')) {
    const milk = checkQuantity(value.milkMl, join(path, 'milkMl'), 1, 600, collector);
    if (milk !== null) milkMl = milk;
  }

  let milkTempCelsius: number | undefined;
  const milkTempPath = join(path, 'milkTempCelsius');
  if (Object.prototype.hasOwnProperty.call(value, 'milkTempCelsius')) {
    if (milkMl === undefined || temperature !== 'hot') {
      collector.add(milkTempPath, 'invalid_field');
    } else {
      const milkTemp = checkInteger(value.milkTempCelsius, milkTempPath, 40, 75, collector);
      if (milkTemp !== null) milkTempCelsius = milkTemp;
    }
  }

  let iceGrams: number | undefined;
  const icePath = join(path, 'iceGrams');
  if (temperature === 'iced') {
    if (!Object.prototype.hasOwnProperty.call(value, 'iceGrams')) {
      collector.add(icePath, 'required');
    } else {
      const ice = checkQuantity(value.iceGrams, icePath, 1, 500, collector);
      if (ice !== null) iceGrams = ice;
    }
  } else if (Object.prototype.hasOwnProperty.call(value, 'iceGrams')) {
    collector.add(icePath, 'invalid_field');
  }

  let condensedMilkGrams: number | undefined;
  if (Object.prototype.hasOwnProperty.call(value, 'condensedMilkGrams')) {
    const condensed = checkQuantity(value.condensedMilkGrams, join(path, 'condensedMilkGrams'), 1, 200, collector);
    if (condensed !== null) condensedMilkGrams = condensed;
  }

  let tonicMl: number | undefined;
  const tonicPath = join(path, 'tonicMl');
  if (Object.prototype.hasOwnProperty.call(value, 'tonicMl')) {
    if (temperature !== 'iced') {
      collector.add(tonicPath, 'invalid_field');
    } else {
      const tonic = checkQuantity(value.tonicMl, tonicPath, 1, 600, collector);
      if (tonic !== null) tonicMl = tonic;
    }
  }

  let dilutionWaterMl: number | undefined;
  if (Object.prototype.hasOwnProperty.call(value, 'dilutionWaterMl')) {
    const dilution = checkQuantity(value.dilutionWaterMl, join(path, 'dilutionWaterMl'), 1, 600, collector);
    if (dilution !== null) dilutionWaterMl = dilution;
  }

  // Flavourings. No temperature coupling: a hot caramel macchiato is as
  // legitimate as an iced one, so unlike tonicMl these are allowed either way.
  let cocoaGrams: number | undefined;
  if (Object.prototype.hasOwnProperty.call(value, 'cocoaGrams')) {
    const cocoa = checkQuantity(value.cocoaGrams, join(path, 'cocoaGrams'), 1, 200, collector);
    if (cocoa !== null) cocoaGrams = cocoa;
  }
  let sugarGrams: number | undefined;
  if (Object.prototype.hasOwnProperty.call(value, 'sugarGrams')) {
    const sugar = checkQuantity(value.sugarGrams, join(path, 'sugarGrams'), 1, 200, collector);
    if (sugar !== null) sugarGrams = sugar;
  }
  let syrupMl: number | undefined;
  if (Object.prototype.hasOwnProperty.call(value, 'syrupMl')) {
    const syrup = checkQuantity(value.syrupMl, join(path, 'syrupMl'), 1, 600, collector);
    if (syrup !== null) syrupMl = syrup;
  }
  let caramelMl: number | undefined;
  if (Object.prototype.hasOwnProperty.call(value, 'caramelMl')) {
    const caramel = checkQuantity(value.caramelMl, join(path, 'caramelMl'), 1, 600, collector);
    if (caramel !== null) caramelMl = caramel;
  }

  if (yieldGrams === null || waterTempCelsius === null || shotTargetSeconds === null) return null;

  const method: EspressoMethod = { yieldGrams, waterTempCelsius, shotTargetSeconds };
  if (milkMl !== undefined) method.milkMl = milkMl;
  if (milkTempCelsius !== undefined) method.milkTempCelsius = milkTempCelsius;
  if (iceGrams !== undefined) method.iceGrams = iceGrams;
  if (condensedMilkGrams !== undefined) method.condensedMilkGrams = condensedMilkGrams;
  if (tonicMl !== undefined) method.tonicMl = tonicMl;
  if (dilutionWaterMl !== undefined) method.dilutionWaterMl = dilutionWaterMl;
  if (cocoaGrams !== undefined) method.cocoaGrams = cocoaGrams;
  if (sugarGrams !== undefined) method.sugarGrams = sugarGrams;
  if (syrupMl !== undefined) method.syrupMl = syrupMl;
  if (caramelMl !== undefined) method.caramelMl = caramelMl;
  return method;
}

const RECIPE_REQUIRED = [
  'id',
  'title',
  'summary',
  'category',
  'temperature',
  'doseGrams',
  'method',
  'preparation',
  'assembly',
] as const;

function validateRecipeShape(
  input: unknown,
  base: string,
  kind: 'curated' | 'custom',
  collector: Collector,
): Recipe | null {
  if (!isPlainObject(input)) {
    collector.add(base, 'invalid_field');
    return null;
  }

  const required =
    kind === 'curated' ? [...RECIPE_REQUIRED, 'provenance'] : [...RECIPE_REQUIRED, 'createdAt', 'updatedAt'];
  checkKeys(input, base, required, [], collector);

  const idPath = join(base, 'id');
  if (typeof input.id !== 'string') {
    collector.add(idPath, 'invalid_field');
  } else if (kind === 'curated' ? !isCuratedId(input.id) : !isCustomId(input.id)) {
    collector.add(idPath, 'invalid_field');
  }

  const title = checkText(input.title, join(base, 'title'), 1, 80, collector);
  const summary = checkText(input.summary, join(base, 'summary'), 1, 180, collector);
  const category = checkEnum(input.category, join(base, 'category'), CATEGORIES, collector);
  const temperature = checkEnum(input.temperature, join(base, 'temperature'), TEMPERATURES, collector);
  const preparation = checkTextList(input.preparation, join(base, 'preparation'), 1, 12, 1, 280, collector);
  const assembly = checkTextList(input.assembly, join(base, 'assembly'), 1, 12, 1, 280, collector);

  const dosePath = join(base, 'doseGrams');
  let doseGrams: number | null = null;
  if (category !== null) {
    const [min, max] = category === 'espresso' ? [5, 30] : [5, 100];
    doseGrams = checkQuantity(input.doseGrams, dosePath, min, max, collector);
  } else {
    checkQuantity(input.doseGrams, dosePath, 5, 100, collector);
  }

  const methodPath = join(base, 'method');
  let method: PourOverMethod | EspressoMethod | null = null;
  if (category !== null && temperature !== null) {
    method =
      category === 'pour-over'
        ? validatePourOverMethod(input.method, methodPath, temperature, collector)
        : validateEspressoMethod(input.method, methodPath, temperature, collector);
  }

  if (
    typeof input.id !== 'string' ||
    title === null ||
    summary === null ||
    category === null ||
    temperature === null ||
    doseGrams === null ||
    method === null ||
    preparation === null ||
    assembly === null
  ) {
    return null;
  }

  const base_ = {
    id: input.id,
    title,
    summary,
    temperature,
    doseGrams,
    preparation,
    assembly,
  };

  if (category === 'pour-over') {
    return { ...base_, category: 'pour-over', method: method as PourOverMethod };
  }
  return { ...base_, category: 'espresso', method: method as EspressoMethod };
}

function validateTimestamps(
  input: Record<string, unknown>,
  base: string,
  collector: Collector,
): { createdAt: string; updatedAt: string } | null {
  const createdPath = join(base, 'createdAt');
  const updatedPath = join(base, 'updatedAt');
  const createdAt = input.createdAt;
  const updatedAt = input.updatedAt;

  let valid = true;
  if (!isCanonicalTimestamp(createdAt)) {
    collector.add(createdPath, 'invalid_field');
    valid = false;
  }
  if (!isCanonicalTimestamp(updatedAt)) {
    collector.add(updatedPath, 'invalid_field');
    valid = false;
  }
  if (!valid) return null;
  if ((createdAt as string) > (updatedAt as string)) {
    collector.add(updatedPath, 'invalid_field');
    return null;
  }
  return { createdAt: createdAt as string, updatedAt: updatedAt as string };
}

function validateCuratedRecipe(input: unknown, base: string, collector: Collector): CuratedRecipe | null {
  const recipe = validateRecipeShape(input, base, 'curated', collector);
  const provenance = validateProvenance(
    isPlainObject(input) ? input.provenance : undefined,
    join(base, 'provenance'),
    collector,
  );
  if (recipe === null || provenance === null) return null;
  return { ...recipe, provenance };
}

function validateCustomRecipeShape(input: unknown, base: string, collector: Collector): CustomRecipe | null {
  const recipe = validateRecipeShape(input, base, 'custom', collector);
  const timestamps = isPlainObject(input) ? validateTimestamps(input, base, collector) : null;
  if (recipe === null || timestamps === null) return null;
  return { ...recipe, createdAt: timestamps.createdAt, updatedAt: timestamps.updatedAt };
}

export function validateCatalog(input: unknown, options: CatalogOptions = {}): Result<RecipeCatalog> {
  const collector = new Collector();
  if (!isPlainObject(input)) {
    collector.add('', 'invalid_field');
    return fail(collector.issues);
  }
  checkKeys(input, '', ['schemaVersion', 'recipes'], [], collector);

  const version = input.schemaVersion;
  if (typeof version !== 'number' || !Number.isInteger(version)) {
    if (Object.prototype.hasOwnProperty.call(input, 'schemaVersion')) {
      collector.add('/schemaVersion', 'invalid_field');
    }
  } else if (version !== 1) {
    collector.add('/schemaVersion', 'unsupported_version');
  }

  const recipes: CuratedRecipe[] = [];
  const rawRecipes = input.recipes;
  if (!Array.isArray(rawRecipes)) {
    if (Object.prototype.hasOwnProperty.call(input, 'recipes')) {
      collector.add('/recipes', 'invalid_field');
    }
  } else {
    if (rawRecipes.length < 1 || rawRecipes.length > MAX_CATALOG_ENTRIES) {
      collector.add('/recipes', 'limit_exceeded');
    }
    if (options.release === true && (rawRecipes.length < RELEASE_MIN_ENTRIES || rawRecipes.length > RELEASE_MAX_ENTRIES)) {
      collector.add('/recipes', 'limit_exceeded');
    }
    const seen = new Set<string>();
    rawRecipes.forEach((raw, index) => {
      const path = join('/recipes', index);
      const recipe = validateCuratedRecipe(raw, path, collector);
      if (recipe === null) return;
      if (seen.has(recipe.id)) {
        collector.add(join(path, 'id'), 'duplicate_id');
        return;
      }
      seen.add(recipe.id);
      recipes.push(recipe);
    });
  }

  if (!collector.ok) return fail(collector.issues);
  return ok({ schemaVersion: 1, recipes });
}

export function validateCustomRecipe(input: unknown): Result<CustomRecipe> {
  const collector = new Collector();
  const recipe = validateCustomRecipeShape(input, '', collector);
  if (recipe === null || !collector.ok) return fail(collector.issues);
  return ok(recipe);
}

export function validateBackup(input: unknown): Result<Backup> {
  const collector = new Collector();
  if (!isPlainObject(input)) {
    collector.add('', 'invalid_field');
    return fail(collector.issues);
  }
  checkKeys(input, '', ['format', 'schemaVersion', 'exportedAt', 'recipes', 'favoriteIds'], [], collector);

  if (input.format !== 'cuppa-backup') {
    if (Object.prototype.hasOwnProperty.call(input, 'format')) {
      collector.add('/format', 'invalid_field');
    }
  }

  const version = input.schemaVersion;
  if (typeof version !== 'number' || !Number.isInteger(version)) {
    if (Object.prototype.hasOwnProperty.call(input, 'schemaVersion')) {
      collector.add('/schemaVersion', 'invalid_field');
    }
  } else if (version !== 1) {
    collector.add('/schemaVersion', 'unsupported_version');
  }

  if (!isCanonicalTimestamp(input.exportedAt)) {
    if (Object.prototype.hasOwnProperty.call(input, 'exportedAt')) {
      collector.add('/exportedAt', 'invalid_field');
    }
  }

  const recipes: CustomRecipe[] = [];
  const rawRecipes = input.recipes;
  if (!Array.isArray(rawRecipes)) {
    if (Object.prototype.hasOwnProperty.call(input, 'recipes')) {
      collector.add('/recipes', 'invalid_field');
    }
  } else {
    if (rawRecipes.length > MAX_CUSTOM_RECIPES) {
      collector.add('/recipes', 'limit_exceeded');
    }
    const seen = new Set<string>();
    rawRecipes.forEach((raw, index) => {
      const path = join('/recipes', index);
      const recipe = validateCustomRecipeShape(raw, path, collector);
      if (recipe === null) return;
      if (seen.has(recipe.id)) {
        collector.add(join(path, 'id'), 'duplicate_id');
        return;
      }
      seen.add(recipe.id);
      recipes.push(recipe);
    });
  }

  const favoriteIds: string[] = [];
  const rawFavorites = input.favoriteIds;
  if (!Array.isArray(rawFavorites)) {
    if (Object.prototype.hasOwnProperty.call(input, 'favoriteIds')) {
      collector.add('/favoriteIds', 'invalid_field');
    }
  } else {
    if (rawFavorites.length > MAX_FAVORITE_IDS) {
      collector.add('/favoriteIds', 'limit_exceeded');
    }
    const seen = new Set<string>();
    rawFavorites.forEach((raw, index) => {
      const path = join('/favoriteIds', index);
      if (typeof raw !== 'string' || (!isCuratedId(raw) && !isCustomId(raw))) {
        collector.add(path, 'invalid_field');
        return;
      }
      if (seen.has(raw)) {
        collector.add(path, 'invalid_field');
        return;
      }
      seen.add(raw);
      favoriteIds.push(raw);
    });
  }

  if (!collector.ok) return fail(collector.issues);
  return ok({
    format: 'cuppa-backup',
    schemaVersion: 1,
    exportedAt: input.exportedAt as string,
    recipes,
    favoriteIds,
  });
}

/** Framing plus full validation for an imported backup file. */
export function parseImportBytes(bytes: Uint8Array): Result<Backup> {
  const parsed = parseStrictJson(bytes);
  if (!parsed.ok) return parsed;
  return validateBackup(parsed.value);
}
