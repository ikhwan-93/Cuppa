import { fail, ok, type Issue, type Result } from '@/core/errors';
import { formatTenths } from '@/core/format';
import type {
  AnyRecipe,
  Brewer,
  Category,
  CustomRecipe,
  Grind,
  Temperature,
} from '@/core/model';
import { parseQuantity } from '@/core/scale';
import { toTenths } from '@/core/tenths';
import { validateCustomRecipe } from '@/core/validate';

/** Draft-only stable row identity; never written to storage. */
export interface DraftStage {
  rowId: string;
  kind: 'pour' | 'action';
  at: string;
  label: string;
  instruction: string;
  cumulative: string;
}

export interface DraftStep {
  rowId: string;
  text: string;
}

export interface PourOverDraft {
  brewer: Brewer;
  grind: Grind;
  hotWater: string;
  ice: string;
  waterTemp: string;
  duration: string;
  stages: DraftStage[];
}

export interface EspressoDraft {
  yield: string;
  shotTime: string;
  waterTemp: string;
  milkMl: string;
  milkTemp: string;
  ice: string;
  condensedMilk: string;
  tonic: string;
  dilution: string;
}

/**
 * The whole editor draft. Both method branches are always present so switching
 * category or serving temperature keeps the stashed values for this session.
 */
export interface RecipeDraft {
  title: string;
  summary: string;
  category: Category;
  temperature: Temperature;
  dose: string;
  preparation: DraftStep[];
  assembly: DraftStep[];
  pourOver: PourOverDraft;
  espresso: EspressoDraft;
}

export interface DraftIdentity {
  id: string;
  createdAt: string;
  updatedAt: string;
}

export type RowIdFactory = () => string;

export function defaultRowId(): string {
  return `row-${crypto.randomUUID()}`;
}

/** `m:ss` with two-digit seconds, or whole seconds. */
export function parseTimeText(text: string): number | null {
  const match = /^([0-9]+)(?::([0-9]{2}))?$/.exec(text.trim());
  if (match === null) return null;
  const whole = match[1];
  if (whole === undefined) return null;
  if (match[2] === undefined) {
    const seconds = Number(whole);
    return Number.isSafeInteger(seconds) ? seconds : null;
  }
  const seconds = Number(match[2]);
  if (!Number.isSafeInteger(seconds) || seconds > 59) return null;
  const total = Number(whole) * 60 + seconds;
  return Number.isSafeInteger(total) ? total : null;
}

export function formatTimeText(seconds: number): string {
  const safe = Math.max(0, Math.floor(seconds));
  return `${Math.floor(safe / 60)}:${String(safe % 60).padStart(2, '0')}`;
}

function quantityText(value: number | undefined): string {
  return value === undefined ? '' : formatTenths(toTenths(value));
}

export function createDraft(rowId: RowIdFactory = defaultRowId): RecipeDraft {
  return {
    title: '',
    summary: '',
    category: 'pour-over',
    temperature: 'hot',
    dose: '',
    pourOver: {
      brewer: 'v60',
      grind: 'medium-fine',
      hotWater: '',
      ice: '',
      waterTemp: '94',
      duration: '3:00',
      stages: [{ rowId: rowId(), kind: 'pour', at: '0:00', label: '', instruction: '', cumulative: '' }],
    },
    preparation: [{ rowId: rowId(), text: '' }],
    assembly: [{ rowId: rowId(), text: '' }],
    espresso: {
      yield: '',
      shotTime: '0:28',
      waterTemp: '93',
      milkMl: '',
      milkTemp: '',
      ice: '',
      condensedMilk: '',
      tonic: '',
      dilution: '',
    },
  };
}

const EMPTY_POUR_OVER: PourOverDraft = {
  brewer: 'v60',
  grind: 'medium-fine',
  hotWater: '',
  ice: '',
  waterTemp: '94',
  duration: '3:00',
  stages: [],
};

const EMPTY_ESPRESSO: EspressoDraft = {
  yield: '',
  shotTime: '0:28',
  waterTemp: '93',
  milkMl: '',
  milkTemp: '',
  ice: '',
  condensedMilk: '',
  tonic: '',
  dilution: '',
};

export function draftFromRecipe(recipe: AnyRecipe, rowId: RowIdFactory = defaultRowId): RecipeDraft {
  const draft: RecipeDraft = {
    title: recipe.title,
    summary: recipe.summary,
    category: recipe.category,
    temperature: recipe.temperature,
    dose: quantityText(recipe.doseGrams),
    pourOver: { ...EMPTY_POUR_OVER, stages: [] },
    espresso: { ...EMPTY_ESPRESSO },
    preparation: [],
    assembly: [],
  };

  if (recipe.category === 'pour-over') {
    const method = recipe.method;
    draft.pourOver = {
      brewer: method.brewer,
      grind: method.grind,
      hotWater: quantityText(method.hotWaterGrams),
      ice: quantityText(method.iceGrams),
      waterTemp: String(method.waterTempCelsius),
      duration: formatTimeText(method.durationSeconds),
      stages: method.stages.map((stage) => ({
        rowId: rowId(),
        kind: stage.kind,
        at: formatTimeText(stage.atSeconds),
        label: stage.label,
        instruction: stage.instruction,
        cumulative: stage.kind === 'pour' ? quantityText(stage.cumulativeWaterGrams) : '',
      })),
    };
  } else {
    const method = recipe.method;
    draft.espresso = {
      yield: quantityText(method.yieldGrams),
      shotTime: formatTimeText(method.shotTargetSeconds),
      waterTemp: String(method.waterTempCelsius),
      milkMl: quantityText(method.milkMl),
      milkTemp: method.milkTempCelsius === undefined ? '' : String(method.milkTempCelsius),
      ice: quantityText(method.iceGrams),
      condensedMilk: quantityText(method.condensedMilkGrams),
      tonic: quantityText(method.tonicMl),
      dilution: quantityText(method.dilutionWaterMl),
    };
  }

  draft.preparation = recipe.preparation.map((text) => ({ rowId: rowId(), text }));
  draft.assembly = recipe.assembly.map((text) => ({ rowId: rowId(), text }));
  return draft;
}

export function addStage(draft: RecipeDraft, kind: DraftStage['kind'], rowId: string): RecipeDraft {
  return {
    ...draft,
    pourOver: {
      ...draft.pourOver,
      stages: [
        ...draft.pourOver.stages,
        { rowId, kind, at: '', label: '', instruction: '', cumulative: '' },
      ],
    },
  };
}

export function removeStage(draft: RecipeDraft, rowId: string): RecipeDraft {
  return {
    ...draft,
    pourOver: { ...draft.pourOver, stages: draft.pourOver.stages.filter((stage) => stage.rowId !== rowId) },
  };
}

function move<T extends { rowId: string }>(items: readonly T[], rowId: string, direction: -1 | 1): T[] {
  const index = items.findIndex((item) => item.rowId === rowId);
  if (index < 0) return [...items];
  const target = index + direction;
  if (target < 0 || target >= items.length) return [...items];
  const next = [...items];
  const [moved] = next.splice(index, 1);
  if (moved === undefined) return [...items];
  next.splice(target, 0, moved);
  return next;
}

export function moveStage(draft: RecipeDraft, rowId: string, direction: -1 | 1): RecipeDraft {
  return { ...draft, pourOver: { ...draft.pourOver, stages: move(draft.pourOver.stages, rowId, direction) } };
}

export type StepListKey = 'preparation' | 'assembly';

export function addStep(draft: RecipeDraft, list: StepListKey, rowId: string): RecipeDraft {
  return { ...draft, [list]: [...draft[list], { rowId, text: '' }] };
}

export function removeStep(draft: RecipeDraft, list: StepListKey, rowId: string): RecipeDraft {
  return { ...draft, [list]: draft[list].filter((step) => step.rowId !== rowId) };
}

export function moveStep(draft: RecipeDraft, list: StepListKey, rowId: string, direction: -1 | 1): RecipeDraft {
  return { ...draft, [list]: move(draft[list], rowId, direction) };
}

export function isDraftDirty(a: RecipeDraft, b: RecipeDraft): boolean {
  return JSON.stringify(a) !== JSON.stringify(b);
}

function readQuantity(text: string, path: string, issues: Issue[], required: boolean): number | undefined {
  const trimmed = text.trim();
  if (trimmed === '') {
    if (required) issues.push({ path, code: 'required' });
    return undefined;
  }
  const tenths = parseQuantity(trimmed);
  if (tenths === null) {
    issues.push({ path, code: 'invalid_field' });
    return undefined;
  }
  return tenths / 10;
}

function readInteger(text: string, path: string, issues: Issue[], required: boolean): number | undefined {
  const trimmed = text.trim();
  if (trimmed === '') {
    if (required) issues.push({ path, code: 'required' });
    return undefined;
  }
  if (!/^[0-9]+$/.test(trimmed)) {
    issues.push({ path, code: 'invalid_field' });
    return undefined;
  }
  const value = Number(trimmed);
  if (!Number.isSafeInteger(value)) {
    issues.push({ path, code: 'invalid_field' });
    return undefined;
  }
  return value;
}

function readTime(text: string, path: string, issues: Issue[], required: boolean): number | undefined {
  const trimmed = text.trim();
  if (trimmed === '') {
    if (required) issues.push({ path, code: 'required' });
    return undefined;
  }
  const seconds = parseTimeText(trimmed);
  if (seconds === null) {
    issues.push({ path, code: 'invalid_field' });
    return undefined;
  }
  return seconds;
}

function assign(target: Record<string, unknown>, key: string, value: number | undefined): void {
  if (value !== undefined) target[key] = value;
}

/**
 * Blank text is reported here so a missing label or step is visible even when
 * an earlier field stops the validator from reaching the list.
 */
function requireText(text: string, path: string, issues: Issue[]): void {
  if (text.trim() === '') issues.push({ path, code: 'required' });
}

function buildPourOverMethod(draft: RecipeDraft, issues: Issue[]): Record<string, unknown> {
  const method: Record<string, unknown> = {
    brewer: draft.pourOver.brewer,
    grind: draft.pourOver.grind,
  };

  assign(method, 'hotWaterGrams', readQuantity(draft.pourOver.hotWater, '/method/hotWaterGrams', issues, true));
  assign(method, 'waterTempCelsius', readInteger(draft.pourOver.waterTemp, '/method/waterTempCelsius', issues, true));
  assign(method, 'durationSeconds', readTime(draft.pourOver.duration, '/method/durationSeconds', issues, true));

  if (draft.temperature === 'iced') {
    assign(method, 'iceGrams', readQuantity(draft.pourOver.ice, '/method/iceGrams', issues, true));
  }

  method.stages = draft.pourOver.stages.map((stage, index) => {
    const base = `/method/stages/${index}`;
    const row: Record<string, unknown> = {
      kind: stage.kind,
      label: stage.label,
      instruction: stage.instruction,
    };
    requireText(stage.label, `${base}/label`, issues);
    requireText(stage.instruction, `${base}/instruction`, issues);
    assign(row, 'atSeconds', readTime(stage.at, `${base}/atSeconds`, issues, true));
    if (stage.kind === 'pour') {
      assign(
        row,
        'cumulativeWaterGrams',
        readQuantity(stage.cumulative, `${base}/cumulativeWaterGrams`, issues, true),
      );
    }
    return row;
  });

  return method;
}

function buildEspressoMethod(draft: RecipeDraft, issues: Issue[]): Record<string, unknown> {
  const method: Record<string, unknown> = {};
  const source = draft.espresso;

  assign(method, 'yieldGrams', readQuantity(source.yield, '/method/yieldGrams', issues, true));
  assign(method, 'waterTempCelsius', readInteger(source.waterTemp, '/method/waterTempCelsius', issues, true));
  assign(method, 'shotTargetSeconds', readTime(source.shotTime, '/method/shotTargetSeconds', issues, true));

  const milkMl = readQuantity(source.milkMl, '/method/milkMl', issues, false);
  assign(method, 'milkMl', milkMl);
  if (milkMl !== undefined && draft.temperature === 'hot') {
    assign(method, 'milkTempCelsius', readInteger(source.milkTemp, '/method/milkTempCelsius', issues, false));
  }

  if (draft.temperature === 'iced') {
    assign(method, 'iceGrams', readQuantity(source.ice, '/method/iceGrams', issues, true));
    assign(method, 'tonicMl', readQuantity(source.tonic, '/method/tonicMl', issues, false));
  }

  assign(
    method,
    'condensedMilkGrams',
    readQuantity(source.condensedMilk, '/method/condensedMilkGrams', issues, false),
  );
  assign(method, 'dilutionWaterMl', readQuantity(source.dilution, '/method/dilutionWaterMl', issues, false));

  return method;
}

/**
 * Converts the draft to a candidate record and runs the authoritative
 * validator. Field-level problems detected while reading text are reported
 * first; the validator adds cross-field rules such as the pour schedule.
 */
export function draftToCandidate(draft: RecipeDraft, identity: DraftIdentity): Result<CustomRecipe> {
  const issues: Issue[] = [];

  // Text problems are reported first so the summary follows reading order.
  requireText(draft.title, '/title', issues);
  requireText(draft.summary, '/summary', issues);

  const candidate: Record<string, unknown> = {
    id: identity.id,
    title: draft.title,
    summary: draft.summary,
    category: draft.category,
    temperature: draft.temperature,
    preparation: draft.preparation.map((step) => step.text),
    assembly: draft.assembly.map((step) => step.text),
    createdAt: identity.createdAt,
    updatedAt: identity.updatedAt,
  };

  assign(candidate, 'doseGrams', readQuantity(draft.dose, '/doseGrams', issues, true));

  draft.preparation.forEach((step, index) => requireText(step.text, `/preparation/${index}`, issues));
  draft.assembly.forEach((step, index) => requireText(step.text, `/assembly/${index}`, issues));

  candidate.method =
    draft.category === 'pour-over' ? buildPourOverMethod(draft, issues) : buildEspressoMethod(draft, issues);

  const validated = validateCustomRecipe(candidate);
  const reported = new Set(issues.map((entry) => entry.path));
  const combined = [...issues];

  if (!validated.ok) {
    for (const entry of validated.issues) {
      if (reported.has(entry.path)) continue;
      reported.add(entry.path);
      combined.push(entry);
    }
  }

  if (combined.length > 0 || !validated.ok) return fail(combined);
  return ok(validated.value);
}

export function issueMessage(issue: Issue): string {
  switch (issue.code) {
    case 'required':
      return 'This field is required.';
    case 'invalid_field':
      return 'This value is not valid here.';
    case 'out_of_range':
      return 'This value is outside the allowed range.';
    case 'schedule_invalid':
      return issue.path.endsWith('atSeconds')
        ? 'Stage times must increase and stay before the brew duration.'
        : 'Pour targets must increase, and the last pour must equal the hot water.';
    case 'duplicate_id':
      return 'This recipe ID is already used.';
    case 'limit_exceeded':
      return 'This exceeds the supported limit.';
    case 'unsupported_version':
      return 'This file version is not supported.';
    case 'invalid_json':
      return 'This file is not valid JSON.';
    case 'too_large':
      return 'This file is too large.';
    case 'storage_failed':
      return 'Saving failed. Nothing was changed.';
  }
}

export function fieldErrors(issues: readonly Issue[]): Record<string, string> {
  const errors: Record<string, string> = {};
  for (const entry of issues) {
    if (errors[entry.path] !== undefined) continue;
    errors[entry.path] = issueMessage(entry);
  }
  return errors;
}
