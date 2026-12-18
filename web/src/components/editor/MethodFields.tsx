'use client';

import type { ReactNode } from 'react';
import { BREWER_LABEL, GRIND_LABEL } from '@/components/labels';
import { TextField } from '@/components/ui/Field';
import { Segmented } from '@/components/ui/Segmented';
import type { Brewer, Grind } from '@/core/model';
import { fieldId } from './ErrorSummary';
import { StageListEditor } from './StageListEditor';
import type { RecipeDraft } from './draft';

export interface MethodFieldsProps {
  draft: RecipeDraft;
  onChange: (next: RecipeDraft) => void;
  errorFor: (path: string) => string | undefined;
  onBlur: (path: string) => void;
  newRowId: () => string;
}

const BREWERS: readonly Brewer[] = ['v60', 'kalita-wave', 'chemex', 'other'];
const GRINDS: readonly Grind[] = ['fine', 'medium-fine', 'medium', 'medium-coarse', 'coarse'];

export function MethodFields({ draft, onChange, errorFor, onBlur, newRowId }: MethodFieldsProps): ReactNode {
  if (draft.category === 'pour-over') {
    const method = draft.pourOver;
    const set = (patch: Partial<typeof method>): void =>
      onChange({ ...draft, pourOver: { ...method, ...patch } });

    return (
      <>
        <div className="mt-8 grid gap-4 sm:grid-cols-2">
          <Segmented<Brewer>
            name="brewer"
            legend="Brewer"
            value={method.brewer}
            options={BREWERS.map((value) => ({ value, label: BREWER_LABEL[value] }))}
            onChange={(value) => set({ brewer: value })}
          />
          <Segmented<Grind>
            name="grind"
            legend="Grind"
            value={method.grind}
            options={GRINDS.map((value) => ({ value, label: GRIND_LABEL[value] }))}
            onChange={(value) => set({ grind: value })}
          />
        </div>

        <div className="mt-6 grid gap-4 sm:grid-cols-2">
          <TextField
            id={fieldId('/method/hotWaterGrams')}
            label="Hot water (g)"
            inputMode="decimal"
            autoComplete="off"
            numeric
            value={method.hotWater}
            error={errorFor('/method/hotWaterGrams')}
            onChange={(event) => set({ hotWater: event.target.value })}
            onBlur={() => onBlur('/method/hotWaterGrams')}
          />
          <TextField
            id={fieldId('/method/waterTempCelsius')}
            label="Water temperature (°C)"
            inputMode="numeric"
            autoComplete="off"
            numeric
            value={method.waterTemp}
            error={errorFor('/method/waterTempCelsius')}
            onChange={(event) => set({ waterTemp: event.target.value })}
            onBlur={() => onBlur('/method/waterTempCelsius')}
          />
          <TextField
            id={fieldId('/method/durationSeconds')}
            label="Brew time (m:ss)"
            inputMode="numeric"
            autoComplete="off"
            numeric
            value={method.duration}
            error={errorFor('/method/durationSeconds')}
            onChange={(event) => set({ duration: event.target.value })}
            onBlur={() => onBlur('/method/durationSeconds')}
          />
          {draft.temperature === 'iced' ? (
            <TextField
              id={fieldId('/method/iceGrams')}
              label="Ice (g)"
              inputMode="decimal"
              autoComplete="off"
              numeric
              value={method.ice}
              error={errorFor('/method/iceGrams')}
              onChange={(event) => set({ ice: event.target.value })}
              onBlur={() => onBlur('/method/iceGrams')}
            />
          ) : null}
        </div>

        <StageListEditor
          stages={method.stages}
          onChange={(stages) => set({ stages })}
          errorFor={errorFor}
          onBlur={onBlur}
          newRowId={newRowId}
        />
      </>
    );
  }

  const method = draft.espresso;
  const set = (patch: Partial<typeof method>): void =>
    onChange({ ...draft, espresso: { ...method, ...patch } });

  return (
    <div className="mt-8 grid gap-4 sm:grid-cols-2">
      <TextField
        id={fieldId('/method/yieldGrams')}
        label="Yield (g)"
        inputMode="decimal"
        autoComplete="off"
        numeric
        value={method.yield}
        error={errorFor('/method/yieldGrams')}
        onChange={(event) => set({ yield: event.target.value })}
        onBlur={() => onBlur('/method/yieldGrams')}
      />
      <TextField
        id={fieldId('/method/shotTargetSeconds')}
        label="Shot time (m:ss)"
        inputMode="numeric"
        autoComplete="off"
        numeric
        value={method.shotTime}
        error={errorFor('/method/shotTargetSeconds')}
        onChange={(event) => set({ shotTime: event.target.value })}
        onBlur={() => onBlur('/method/shotTargetSeconds')}
      />
      <TextField
        id={fieldId('/method/waterTempCelsius')}
        label="Water temperature (°C)"
        inputMode="numeric"
        autoComplete="off"
        numeric
        value={method.waterTemp}
        error={errorFor('/method/waterTempCelsius')}
        onChange={(event) => set({ waterTemp: event.target.value })}
        onBlur={() => onBlur('/method/waterTempCelsius')}
      />
      <TextField
        id={fieldId('/method/milkMl')}
        label="Milk (mL, optional)"
        inputMode="decimal"
        autoComplete="off"
        numeric
        value={method.milkMl}
        error={errorFor('/method/milkMl')}
        onChange={(event) => set({ milkMl: event.target.value })}
        onBlur={() => onBlur('/method/milkMl')}
      />
      {draft.temperature === 'hot' && method.milkMl.trim() !== '' ? (
        <TextField
          id={fieldId('/method/milkTempCelsius')}
          label="Milk temperature (°C, optional)"
          inputMode="numeric"
          autoComplete="off"
          numeric
          value={method.milkTemp}
          error={errorFor('/method/milkTempCelsius')}
          onChange={(event) => set({ milkTemp: event.target.value })}
          onBlur={() => onBlur('/method/milkTempCelsius')}
        />
      ) : null}
      <TextField
        id={fieldId('/method/condensedMilkGrams')}
        label="Condensed milk (g, optional)"
        inputMode="decimal"
        autoComplete="off"
        numeric
        value={method.condensedMilk}
        error={errorFor('/method/condensedMilkGrams')}
        onChange={(event) => set({ condensedMilk: event.target.value })}
        onBlur={() => onBlur('/method/condensedMilkGrams')}
      />
      <TextField
        id={fieldId('/method/dilutionWaterMl')}
        label="Dilution water (mL, optional)"
        inputMode="decimal"
        autoComplete="off"
        numeric
        value={method.dilution}
        error={errorFor('/method/dilutionWaterMl')}
        onChange={(event) => set({ dilution: event.target.value })}
        onBlur={() => onBlur('/method/dilutionWaterMl')}
      />
      <TextField
        id={fieldId('/method/cocoaGrams')}
        label="Cocoa (g, optional)"
        inputMode="decimal"
        autoComplete="off"
        numeric
        value={method.cocoa}
        error={errorFor('/method/cocoaGrams')}
        onChange={(event) => set({ cocoa: event.target.value })}
        onBlur={() => onBlur('/method/cocoaGrams')}
      />
      <TextField
        id={fieldId('/method/sugarGrams')}
        label="Sugar (g, optional)"
        inputMode="decimal"
        autoComplete="off"
        numeric
        value={method.sugar}
        error={errorFor('/method/sugarGrams')}
        onChange={(event) => set({ sugar: event.target.value })}
        onBlur={() => onBlur('/method/sugarGrams')}
      />
      <TextField
        id={fieldId('/method/syrupMl')}
        label="Vanilla syrup (mL, optional)"
        inputMode="decimal"
        autoComplete="off"
        numeric
        value={method.syrup}
        error={errorFor('/method/syrupMl')}
        onChange={(event) => set({ syrup: event.target.value })}
        onBlur={() => onBlur('/method/syrupMl')}
      />
      <TextField
        id={fieldId('/method/caramelMl')}
        label="Caramel (mL, optional)"
        inputMode="decimal"
        autoComplete="off"
        numeric
        value={method.caramel}
        error={errorFor('/method/caramelMl')}
        onChange={(event) => set({ caramel: event.target.value })}
        onBlur={() => onBlur('/method/caramelMl')}
      />
      {draft.temperature === 'iced' ? (
        <>
          <TextField
            id={fieldId('/method/iceGrams')}
            label="Ice (g)"
            inputMode="decimal"
            autoComplete="off"
            numeric
            value={method.ice}
            error={errorFor('/method/iceGrams')}
            onChange={(event) => set({ ice: event.target.value })}
            onBlur={() => onBlur('/method/iceGrams')}
          />
          <TextField
            id={fieldId('/method/tonicMl')}
            label="Tonic (mL, optional)"
            inputMode="decimal"
            autoComplete="off"
            numeric
            value={method.tonic}
            error={errorFor('/method/tonicMl')}
            onChange={(event) => set({ tonic: event.target.value })}
            onBlur={() => onBlur('/method/tonicMl')}
          />
        </>
      ) : null}
    </div>
  );
}
