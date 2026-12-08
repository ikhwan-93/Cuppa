package com.cuppa.coffee.ui.recipe

import com.cuppa.coffee.core.model.Category
import com.cuppa.coffee.core.model.formatTenths
import com.cuppa.coffee.core.scaling.DOSE_BOUNDS_TENTHS
import com.cuppa.coffee.core.scaling.parseQuantity

/** Why a draft dose was refused. The screen maps these to localized copy. */
sealed interface DoseDraft {
    data class Valid(val tenths: Int) : DoseDraft
    data object Format : DoseDraft
    data object Range : DoseDraft
}

/** The calculator bounds for a category, in tenths of a gram. */
fun doseBounds(category: Category): IntRange = DOSE_BOUNDS_TENTHS.getValue(category)

/**
 * Parses a draft dose field. Partial input is accepted by the field itself and
 * refused here, so an invalid draft never becomes applied state — exactly
 * `web/src/components/recipe/dose.ts`.
 */
fun parseDoseDraft(text: String, category: Category): DoseDraft {
    val tenths = parseQuantity(text) ?: return DoseDraft.Format
    val bounds = doseBounds(category)
    if (tenths < bounds.first || tenths > bounds.last) return DoseDraft.Range
    return DoseDraft.Valid(tenths)
}

/** Half-gram stepper, clamped to the calculator bounds. */
fun stepDose(appliedTenths: Int, direction: Int, category: Category): Int {
    val bounds = doseBounds(category)
    return (appliedTenths + direction * 5).coerceIn(bounds.first, bounds.last)
}

/** The draft text for an applied dose, e.g. `185` → `"18.5"`. */
fun formatDose(tenths: Int): String = formatTenths(tenths)

/** The range sentence the calculator shows, e.g. `"5–30 g"`. */
fun doseRangeCopy(category: Category): String {
    val bounds = doseBounds(category)
    return "${formatTenths(bounds.first)}–${formatTenths(bounds.last)} g"
}

/**
 * The calculator's state. [appliedTenths] is the only value the figures use;
 * [draft] is what the field shows and [draftResult] is why it was accepted or
 * refused. [stale] is true whenever the draft is not valid, which is the flag
 * the preview and the field hint both read.
 */
data class DoseState(
    val appliedTenths: Int,
    val draft: String,
    val draftResult: DoseDraft,
    val stale: Boolean,
)

/** The state a recipe starts in: its own base dose, already valid. */
fun initialDoseState(baseTenths: Int): DoseState = DoseState(
    appliedTenths = baseTenths,
    draft = formatDose(baseTenths),
    draftResult = DoseDraft.Valid(baseTenths),
    stale = false,
)

/**
 * A keystroke in the field. A valid draft applies immediately; an invalid one
 * leaves the applied dose exactly where it was and marks the preview stale.
 */
fun DoseState.withDraft(text: String, category: Category): DoseState {
    val result = parseDoseDraft(text, category)
    return when (result) {
        is DoseDraft.Valid -> copy(
            appliedTenths = result.tenths,
            draft = text,
            draftResult = result,
            stale = false,
        )

        DoseDraft.Format, DoseDraft.Range -> copy(draft = text, draftResult = result, stale = true)
    }
}

/** A stepper press. The draft is rewritten so the field and the figures agree. */
fun DoseState.withStep(direction: Int, category: Category): DoseState {
    val next = stepDose(appliedTenths, direction, category)
    return DoseState(
        appliedTenths = next,
        draft = formatDose(next),
        draftResult = DoseDraft.Valid(next),
        stale = false,
    )
}

/** Back to the recipe's own dose. */
fun DoseState.reset(baseTenths: Int): DoseState = initialDoseState(baseTenths)

/** Whether "Reset dose" has anything to do. */
fun canResetDose(state: DoseState, baseTenths: Int): Boolean =
    state.appliedTenths != baseTenths || state.draft != formatDose(baseTenths)
