import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { describe, expect, test } from 'vitest';
import { glanceRows } from '@/components/recipe/AtAGlance';
import { scaleRecipe } from '@/core/scale';
import type { AnyRecipe } from '@/core/model';

const seed = JSON.parse(
  readFileSync(fileURLToPath(new URL('../../../shared/recipes.json', import.meta.url)), 'utf8'),
) as { recipes: AnyRecipe[] };

function recipeById(id: string): AnyRecipe {
  const found = seed.recipes.find((r) => r.id === id);
  if (!found) throw new Error(`missing seed recipe ${id}`);
  return found;
}

function labelsFor(id: string, doseTenths = Math.round(recipeById(id).doseGrams * 10)) {
  const recipe = recipeById(id);
  return glanceRows(recipe, scaleRecipe(recipe, doseTenths));
}

describe('flavour rows in the at-a-glance card', () => {
  test('the mocha shows cocoa and sugar but no syrup or caramel', () => {
    const rows = labelsFor('mocha');
    const byLabel = new Map(rows.map((row) => [row.label, row]));
    expect(byLabel.get('Cocoa')).toEqual({ label: 'Cocoa', value: '5', unit: 'g' });
    expect(byLabel.get('Sugar')).toEqual({ label: 'Sugar', value: '8', unit: 'g' });
    expect(byLabel.has('Vanilla syrup')).toBe(false);
    expect(byLabel.has('Caramel')).toBe(false);
  });

  test('the iced caramel macchiato shows syrup and caramel but no cocoa or sugar', () => {
    const rows = labelsFor('iced-caramel-macchiato');
    const byLabel = new Map(rows.map((row) => [row.label, row]));
    expect(byLabel.get('Vanilla syrup')).toEqual({ label: 'Vanilla syrup', value: '10', unit: 'mL' });
    expect(byLabel.get('Caramel')).toEqual({ label: 'Caramel', value: '10', unit: 'mL' });
    expect(byLabel.has('Cocoa')).toBe(false);
    expect(byLabel.has('Sugar')).toBe(false);
  });

  test('a drink without flavourings shows no flavour rows at all', () => {
    const labels = labelsFor('latte').map((row) => row.label);
    for (const label of ['Cocoa', 'Sugar', 'Vanilla syrup', 'Caramel']) {
      expect(labels).not.toContain(label);
    }
  });

  test('flavour rows scale with the dose', () => {
    // 5 g cocoa at a 1.5x dose (27 g from the mocha's 18 g) reads 7.5 g.
    const rows = labelsFor('mocha', 270);
    const cocoa = rows.find((row) => row.label === 'Cocoa');
    expect(cocoa?.value).toBe('7.5');
  });

  test('a pour-over never shows flavour rows', () => {
    const recipe = recipeById('hoffmann-ultimate-v60');
    const rows = glanceRows(recipe, scaleRecipe(recipe, Math.round(recipe.doseGrams * 10)));
    const labels = rows.map((row) => row.label);
    for (const label of ['Cocoa', 'Sugar', 'Vanilla syrup', 'Caramel', 'Condensed milk']) {
      expect(labels).not.toContain(label);
    }
  });

  test('the condensed milk row still appears for the Spanish latte', () => {
    const condensed = labelsFor('spanish-latte').find((row) => row.label === 'Condensed milk');
    expect(condensed).toEqual({ label: 'Condensed milk', value: '15', unit: 'g' });
  });
});
