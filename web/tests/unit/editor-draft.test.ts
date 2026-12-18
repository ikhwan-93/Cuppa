import { describe, expect, test } from 'vitest';
import {
  addStage,
  addStep,
  createDraft,
  draftFromRecipe,
  draftToCandidate,
  fieldErrors,
  formatTimeText,
  isDraftDirty,
  issueMessage,
  moveStage,
  moveStep,
  parseTimeText,
  removeStage,
  removeStep,
  type RecipeDraft,
} from '@/components/editor/draft';
import type { CustomRecipe } from '@/core/model';

const IDENTITY = {
  id: 'custom-3f2504e0-4f89-41d3-9a0c-0305e82c3301',
  createdAt: '2026-12-06T10:00:00.000Z',
  updatedAt: '2026-12-06T10:00:00.000Z',
};

let counter = 0;
const rowId = (): string => `row-${(counter += 1)}`;

function validPourOverDraft(): RecipeDraft {
  let draft = createDraft(rowId);
  draft = { ...draft, title: '  Test pour  ', summary: 'A short summary.', dose: '20' };
  draft = {
    ...draft,
    pourOver: {
      ...draft.pourOver,
      hotWater: '300',
      stages: [
        { rowId: 'stage-a', kind: 'pour', at: '0:00', label: 'Bloom', instruction: 'Wet the bed.', cumulative: '60' },
        { rowId: 'stage-b', kind: 'pour', at: '0:45', label: 'Main pour', instruction: 'Pour to target.', cumulative: '300' },
      ],
    },
  };
  draft = {
    ...draft,
    preparation: [{ rowId: 'prep-a', text: 'Rinse the filter.' }],
    assembly: [{ rowId: 'asm-a', text: 'Serve.' }],
  };
  return draft;
}

function validEspressoDraft(): RecipeDraft {
  let draft = createDraft(rowId);
  draft = {
    ...draft,
    title: 'Test shot',
    summary: 'A short summary.',
    category: 'espresso',
    dose: '18',
    preparation: [{ rowId: 'prep-a', text: 'Grind fine.' }],
    assembly: [{ rowId: 'asm-a', text: 'Stir.' }],
    espresso: { ...draft.espresso, yield: '36', shotTime: '28' },
  };
  return draft;
}

describe('time text', () => {
  test('parses m:ss and whole seconds', () => {
    expect(parseTimeText('3:00')).toBe(180);
    expect(parseTimeText('0:45')).toBe(45);
    expect(parseTimeText('45')).toBe(45);
    expect(parseTimeText(' 12 ')).toBe(12);
  });

  test('refuses malformed times', () => {
    expect(parseTimeText('')).toBeNull();
    expect(parseTimeText('3:60')).toBeNull();
    expect(parseTimeText('3:5')).toBeNull();
    expect(parseTimeText('1:2:3')).toBeNull();
    expect(parseTimeText('-5')).toBeNull();
    expect(parseTimeText('1.5')).toBeNull();
  });

  test('formats seconds as m:ss', () => {
    expect(formatTimeText(180)).toBe('3:00');
    expect(formatTimeText(45)).toBe('0:45');
    expect(formatTimeText(0)).toBe('0:00');
  });
});

describe('createDraft', () => {
  test('uses the documented new-recipe defaults', () => {
    const draft = createDraft(rowId);
    expect(draft.category).toBe('pour-over');
    expect(draft.temperature).toBe('hot');
    expect(draft.title).toBe('');
    expect(draft.summary).toBe('');
    expect(draft.dose).toBe('');
    expect(draft.pourOver.brewer).toBe('v60');
    expect(draft.pourOver.grind).toBe('medium-fine');
    expect(draft.pourOver.waterTemp).toBe('94');
    expect(draft.pourOver.duration).toBe('3:00');
    expect(draft.pourOver.hotWater).toBe('');
    expect(draft.pourOver.stages).toEqual([
      { rowId: 'row-1', kind: 'pour', at: '0:00', label: '', instruction: '', cumulative: '' },
    ]);
    expect(draft.preparation).toEqual([{ rowId: 'row-2', text: '' }]);
    expect(draft.assembly).toEqual([{ rowId: 'row-3', text: '' }]);
    expect(draft.espresso.waterTemp).toBe('93');
    expect(draft.espresso.shotTime).toBe('0:28');
  });
});

describe('draftFromRecipe', () => {
  test('copies a pour-over recipe into editable text', () => {
    const recipe: CustomRecipe = {
      id: IDENTITY.id,
      title: 'Copied',
      summary: 'Summary',
      category: 'pour-over',
      temperature: 'iced',
      doseGrams: 21.7,
      preparation: ['Rinse'],
      assembly: ['Serve'],
      createdAt: IDENTITY.createdAt,
      updatedAt: IDENTITY.updatedAt,
      method: {
        brewer: 'chemex',
        hotWaterGrams: 300,
        iceGrams: 120,
        waterTempCelsius: 96,
        grind: 'coarse',
        durationSeconds: 240,
        stages: [
          { atSeconds: 0, kind: 'pour', label: 'Bloom', instruction: 'Wet', cumulativeWaterGrams: 60 },
          { atSeconds: 40, kind: 'action', label: 'Swirl', instruction: 'Swirl gently' },
        ],
      },
    };

    const draft = draftFromRecipe(recipe, rowId);
    expect(draft.category).toBe('pour-over');
    expect(draft.temperature).toBe('iced');
    expect(draft.dose).toBe('21.7');
    expect(draft.pourOver.brewer).toBe('chemex');
    expect(draft.pourOver.grind).toBe('coarse');
    expect(draft.pourOver.hotWater).toBe('300');
    expect(draft.pourOver.ice).toBe('120');
    expect(draft.pourOver.waterTemp).toBe('96');
    expect(draft.pourOver.duration).toBe('4:00');
    expect(draft.pourOver.stages.map((stage) => stage.rowId)).toEqual(['row-4', 'row-5']);
    expect(draft.pourOver.stages[1]).toEqual({
      rowId: 'row-5',
      kind: 'action',
      at: '0:40',
      label: 'Swirl',
      instruction: 'Swirl gently',
      cumulative: '',
    });
  });

  test('copies an espresso recipe into editable text', () => {
    const recipe: CustomRecipe = {
      id: IDENTITY.id,
      title: 'Shot',
      summary: 'Summary',
      category: 'espresso',
      temperature: 'hot',
      doseGrams: 18,
      preparation: ['Grind'],
      assembly: ['Serve'],
      createdAt: IDENTITY.createdAt,
      updatedAt: IDENTITY.updatedAt,
      method: { yieldGrams: 36, waterTempCelsius: 93, shotTargetSeconds: 28, milkMl: 150, milkTempCelsius: 60 },
    };

    const draft = draftFromRecipe(recipe, rowId);
    expect(draft.category).toBe('espresso');
    expect(draft.espresso.yield).toBe('36');
    expect(draft.espresso.shotTime).toBe('0:28');
    expect(draft.espresso.waterTemp).toBe('93');
    expect(draft.espresso.milkMl).toBe('150');
    expect(draft.espresso.milkTemp).toBe('60');
    expect(draft.espresso.ice).toBe('');
  });

  test('round-trips the flavour fields without loss', () => {
    const recipe: CustomRecipe = {
      id: IDENTITY.id,
      title: 'Mocha',
      summary: 'Summary',
      category: 'espresso',
      temperature: 'hot',
      doseGrams: 18,
      preparation: ['Grind'],
      assembly: ['Serve'],
      createdAt: IDENTITY.createdAt,
      updatedAt: IDENTITY.updatedAt,
      method: {
        yieldGrams: 36,
        waterTempCelsius: 93,
        shotTargetSeconds: 28,
        milkMl: 180,
        milkTempCelsius: 65,
        cocoaGrams: 5,
        sugarGrams: 8,
        dilutionWaterMl: 15,
      },
    };

    const draft = draftFromRecipe(recipe, rowId);
    expect(draft.espresso.cocoa).toBe('5');
    expect(draft.espresso.sugar).toBe('8');
    expect(draft.espresso.syrup).toBe('');
    expect(draft.espresso.caramel).toBe('');

    const result = draftToCandidate(draft, IDENTITY);
    expect(result.ok).toBe(true);
    if (!result.ok) return;
    expect(result.value.method).toMatchObject({
      cocoaGrams: 5,
      sugarGrams: 8,
      dilutionWaterMl: 15,
    });
    expect(result.value.method).not.toHaveProperty('syrupMl');
    expect(result.value.method).not.toHaveProperty('caramelMl');
  });

  test('typed flavour values survive a save', () => {
    const draft = {
      ...validEspressoDraft(),
      espresso: { ...validEspressoDraft().espresso, cocoa: '5', sugar: '8', syrup: '10', caramel: '10' },
    };
    const result = draftToCandidate(draft, IDENTITY);
    expect(result.ok).toBe(true);
    if (!result.ok) return;
    expect(result.value.method).toMatchObject({ cocoaGrams: 5, sugarGrams: 8, syrupMl: 10, caramelMl: 10 });
  });

  test('a flavour value stashed on a pour-over draft never reaches the recipe', () => {
    // Both method branches are kept in the draft for the session, so a value
    // typed while the category was espresso must not leak onto a pour-over.
    const base = validPourOverDraft();
    const draft = { ...base, espresso: { ...base.espresso, cocoa: '5', syrup: '10' } };
    const result = draftToCandidate(draft, IDENTITY);
    expect(result.ok).toBe(true);
    if (!result.ok) return;
    expect(result.value.method).not.toHaveProperty('cocoaGrams');
    expect(result.value.method).not.toHaveProperty('syrupMl');
  });

  test('reports an out-of-range flavour value with its own path', () => {
    const draft = {
      ...validEspressoDraft(),
      espresso: { ...validEspressoDraft().espresso, syrup: '900' },
    };
    const result = draftToCandidate(draft, IDENTITY);
    expect(result.ok).toBe(false);
    if (result.ok) return;
    expect(result.issues).toContainEqual({ path: '/method/syrupMl', code: 'out_of_range' });
  });
});

describe('stage and step editing', () => {
  test('adds a blank row below the last stage without shifting times', () => {
    const draft = validPourOverDraft();
    const next = addStage(draft, 'action', 'stage-c');
    expect(next.pourOver.stages.map((stage) => stage.rowId)).toEqual(['stage-a', 'stage-b', 'stage-c']);
    expect(next.pourOver.stages[2]).toEqual({
      rowId: 'stage-c',
      kind: 'action',
      at: '',
      label: '',
      instruction: '',
      cumulative: '',
    });
    expect(next.pourOver.stages[0]?.at).toBe('0:00');
  });

  test('removes and reorders stages while keeping row ids', () => {
    const draft = addStage(validPourOverDraft(), 'action', 'stage-c');
    const moved = moveStage(draft, 'stage-c', -1);
    expect(moved.pourOver.stages.map((stage) => stage.rowId)).toEqual(['stage-a', 'stage-c', 'stage-b']);
    const removed = removeStage(moved, 'stage-c');
    expect(removed.pourOver.stages.map((stage) => stage.rowId)).toEqual(['stage-a', 'stage-b']);
  });

  test('move is a no-op at the list edges', () => {
    const draft = validPourOverDraft();
    expect(moveStage(draft, 'stage-a', -1).pourOver.stages.map((s) => s.rowId)).toEqual(['stage-a', 'stage-b']);
    expect(moveStage(draft, 'stage-b', 1).pourOver.stages.map((s) => s.rowId)).toEqual(['stage-a', 'stage-b']);
  });

  test('adds, reorders and removes preparation and assembly steps', () => {
    let draft = validPourOverDraft();
    draft = addStep(draft, 'preparation', 'prep-b');
    expect(draft.preparation.map((step) => step.rowId)).toEqual(['prep-a', 'prep-b']);
    draft = moveStep(draft, 'preparation', 'prep-b', -1);
    expect(draft.preparation.map((step) => step.rowId)).toEqual(['prep-b', 'prep-a']);
    draft = removeStep(draft, 'preparation', 'prep-b');
    expect(draft.preparation.map((step) => step.rowId)).toEqual(['prep-a']);
    expect(draft.assembly.map((step) => step.rowId)).toEqual(['asm-a']);
  });
});

describe('draftToCandidate', () => {
  test('builds a validated custom recipe with normalized text', () => {
    const result = draftToCandidate(validPourOverDraft(), IDENTITY);
    expect(result.ok).toBe(true);
    if (!result.ok) return;
    expect(result.value.title).toBe('Test pour');
    expect(result.value.category).toBe('pour-over');
    expect(result.value.method).toMatchObject({
      brewer: 'v60',
      hotWaterGrams: 300,
      waterTempCelsius: 94,
      grind: 'medium-fine',
      durationSeconds: 180,
    });
    expect(result.value.method).not.toHaveProperty('iceGrams');
    expect(result.value.createdAt).toBe(IDENTITY.createdAt);
  });

  test('reports required fields with JSON pointer paths', () => {
    const draft = createDraft(rowId);
    const result = draftToCandidate(draft, IDENTITY);
    expect(result.ok).toBe(false);
    if (result.ok) return;
    const paths = result.issues.map((entry) => entry.path);
    expect(paths).toContain('/title');
    expect(paths).toContain('/summary');
    expect(paths).toContain('/doseGrams');
    expect(paths).toContain('/method/hotWaterGrams');
    expect(paths).toContain('/method/stages/0/label');
    expect(paths).toContain('/method/stages/0/instruction');
    expect(paths).toContain('/method/stages/0/cumulativeWaterGrams');
    expect(paths).toContain('/preparation/0');
    expect(paths).toContain('/assembly/0');
  });

  test('refuses quantities that are not one-decimal numbers', () => {
    const draft = { ...validPourOverDraft(), dose: '21.75' };
    const result = draftToCandidate(draft, IDENTITY);
    expect(result.ok).toBe(false);
    if (result.ok) return;
    expect(result.issues).toContainEqual({ path: '/doseGrams', code: 'invalid_field' });
  });

  test('refuses out-of-range quantities', () => {
    const draft = { ...validPourOverDraft(), dose: '500' };
    const result = draftToCandidate(draft, IDENTITY);
    expect(result.ok).toBe(false);
    if (result.ok) return;
    expect(result.issues).toContainEqual({ path: '/doseGrams', code: 'out_of_range' });
  });

  test('requires ice once the recipe is iced and omits it when hot', () => {
    const iced = { ...validPourOverDraft(), temperature: 'iced' as const };
    const missing = draftToCandidate(iced, IDENTITY);
    expect(missing.ok).toBe(false);
    if (!missing.ok) {
      expect(missing.issues).toContainEqual({ path: '/method/iceGrams', code: 'required' });
    }

    const hot = { ...validPourOverDraft(), pourOver: { ...validPourOverDraft().pourOver, ice: '100' } };
    const result = draftToCandidate(hot, IDENTITY);
    expect(result.ok).toBe(true);
    if (result.ok) expect(result.value.method).not.toHaveProperty('iceGrams');
  });

  test('surfaces schedule errors from the validator', () => {
    const base = validPourOverDraft();
    const draft = {
      ...base,
      pourOver: {
        ...base.pourOver,
        stages: base.pourOver.stages.map((stage, index) =>
          index === 1 ? { ...stage, cumulative: '200' } : stage,
        ),
      },
    };
    const result = draftToCandidate(draft, IDENTITY);
    expect(result.ok).toBe(false);
    if (result.ok) return;
    expect(result.issues.some((entry) => entry.code === 'schedule_invalid')).toBe(true);
  });

  test('builds an espresso recipe and omits hidden fields', () => {
    const base = validEspressoDraft();
    const draft = { ...base, espresso: { ...base.espresso, tonic: '100', ice: '' } };
    const result = draftToCandidate(draft, IDENTITY);
    expect(result.ok).toBe(true);
    if (!result.ok) return;
    expect(result.value.method).toEqual({ yieldGrams: 36, waterTempCelsius: 93, shotTargetSeconds: 28 });
  });

  test('requires espresso ice when iced', () => {
    const draft = { ...validEspressoDraft(), temperature: 'iced' as const };
    const result = draftToCandidate(draft, IDENTITY);
    expect(result.ok).toBe(false);
    if (result.ok) return;
    expect(result.issues).toContainEqual({ path: '/method/iceGrams', code: 'required' });
  });
});

describe('issue copy', () => {
  test('every code maps to non-empty actionable text', () => {
    const codes = [
      'invalid_json',
      'too_large',
      'unsupported_version',
      'invalid_field',
      'required',
      'out_of_range',
      'duplicate_id',
      'schedule_invalid',
      'limit_exceeded',
      'storage_failed',
    ] as const;
    for (const code of codes) {
      expect(issueMessage({ path: '/x', code }).length).toBeGreaterThan(0);
    }
  });

  test('fieldErrors keys by JSON pointer', () => {
    const errors = fieldErrors([
      { path: '/title', code: 'required' },
      { path: '/method/stages/1/atSeconds', code: 'schedule_invalid' },
    ]);
    expect(Object.keys(errors)).toEqual(['/title', '/method/stages/1/atSeconds']);
    expect(errors['/title']).toBe(issueMessage({ path: '/title', code: 'required' }));
  });

  test('a quantity error names the unit and an example', () => {
    expect(issueMessage({ path: '/method/cocoaGrams', code: 'invalid_field' })).toBe(
      'Enter a number in grams, for example 5.',
    );
    expect(issueMessage({ path: '/method/syrupMl', code: 'invalid_field' })).toBe(
      'Enter a number in millilitres, for example 10.',
    );
  });

  test('a range error states the allowed range', () => {
    expect(issueMessage({ path: '/method/cocoaGrams', code: 'out_of_range' })).toBe(
      'Enter a number between 1 and 200 grams.',
    );
    expect(issueMessage({ path: '/method/syrupMl', code: 'out_of_range' })).toBe(
      'Enter a number between 1 and 600 millilitres.',
    );
  });

  test('a non-quantity field keeps the generic copy', () => {
    expect(issueMessage({ path: '/title', code: 'required' })).toBe('This field is required.');
    expect(issueMessage({ path: '/method/grind', code: 'invalid_field' })).toBe('This value is not valid here.');
  });

  test('a nested stage field still reads as a schedule problem', () => {
    expect(issueMessage({ path: '/method/stages/2/atSeconds', code: 'schedule_invalid' })).toBe(
      'Stage times must increase and stay before the brew duration.',
    );
  });
});

describe('isDraftDirty', () => {
  test('is false for an unchanged draft and true after an edit', () => {
    const draft = validPourOverDraft();
    expect(isDraftDirty(draft, draft)).toBe(false);
    expect(isDraftDirty(draft, { ...draft, title: 'Changed' })).toBe(true);
  });
});
