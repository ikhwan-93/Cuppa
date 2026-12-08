package com.cuppa.coffee.ui.recipe

import com.cuppa.coffee.core.model.Category
import com.cuppa.coffee.core.model.toTenths
import com.cuppa.coffee.testing.Fixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The pure half of the dose calculator. Every rule here is
 * `web/src/components/recipe/dose.ts`: an invalid draft never becomes applied
 * state, the stepper moves in half-gram steps and clamps, and the range copy
 * comes from the same bounds the scaler enforces.
 */
class DoseStateTest {

    @Test
    fun aWholeGramDraftParsesToTenths() {
        assertEquals(DoseDraft.Valid(180), parseDoseDraft("18", Category.ESPRESSO))
        assertEquals(DoseDraft.Valid(300), parseDoseDraft("30", Category.POUR_OVER))
    }

    @Test
    fun aOneDecimalDraftParsesWithEitherSeparator() {
        assertEquals(DoseDraft.Valid(185), parseDoseDraft("18.5", Category.ESPRESSO))
        assertEquals(DoseDraft.Valid(185), parseDoseDraft("18,5", Category.ESPRESSO))
    }

    @Test
    fun surroundingSpaceIsIgnored() {
        assertEquals(DoseDraft.Valid(180), parseDoseDraft("  18 ", Category.ESPRESSO))
    }

    @Test
    fun anythingThatIsNotANumberWithAtMostOneDecimalIsAFormatRefusal() {
        listOf("", " ", "abc", "1.234", "1.", ".5", "-1", "1e1", "18 5").forEach { text ->
            assertEquals("\"$text\" must be refused as a format error", DoseDraft.Format, parseDoseDraft(text, Category.ESPRESSO))
        }
    }

    @Test
    fun aValueOutsideTheCategoryBoundsIsARangeRefusal() {
        // Espresso is 5 g to 30 g; pour-over is 5 g to 100 g.
        assertEquals(DoseDraft.Range, parseDoseDraft("4.9", Category.ESPRESSO))
        assertEquals(DoseDraft.Range, parseDoseDraft("30.1", Category.ESPRESSO))
        assertEquals(DoseDraft.Range, parseDoseDraft("100.1", Category.POUR_OVER))
        assertEquals(DoseDraft.Valid(50), parseDoseDraft("5", Category.ESPRESSO))
        assertEquals(DoseDraft.Valid(300), parseDoseDraft("30", Category.ESPRESSO))
        assertEquals(DoseDraft.Valid(1000), parseDoseDraft("100", Category.POUR_OVER))
    }

    @Test
    fun theStepperMovesInHalfGramSteps() {
        assertEquals(185, stepDose(180, 1, Category.ESPRESSO))
        assertEquals(175, stepDose(180, -1, Category.ESPRESSO))
        assertEquals(205, stepDose(200, 1, Category.POUR_OVER))
    }

    @Test
    fun theStepperClampsAtBothBounds() {
        assertEquals(300, stepDose(300, 1, Category.ESPRESSO))
        assertEquals(50, stepDose(50, -1, Category.ESPRESSO))
        assertEquals(1000, stepDose(1000, 1, Category.POUR_OVER))
        assertEquals(50, stepDose(50, -1, Category.POUR_OVER))
    }

    @Test
    fun theRangeCopyReadsLikeTheWebCopy() {
        assertEquals("5–30 g", doseRangeCopy(Category.ESPRESSO))
        assertEquals("5–100 g", doseRangeCopy(Category.POUR_OVER))
    }

    @Test
    fun theInitialStateIsTheBaseDoseAsADraft() {
        val state = initialDoseState(300)

        assertEquals(300, state.appliedTenths)
        assertEquals("30", state.draft)
        assertEquals(DoseDraft.Valid(300), state.draftResult)
        assertFalse("a fresh state is never stale", state.stale)
    }

    @Test
    fun anInvalidDraftLeavesTheAppliedDoseUntouchedAndMarksThePreviewStale() {
        val state = initialDoseState(300).withDraft("1", Category.POUR_OVER)

        assertEquals("partial input must never become applied state", 300, state.appliedTenths)
        assertEquals("1", state.draft)
        assertEquals(DoseDraft.Range, state.draftResult)
        assertTrue("the preview must be marked stale", state.stale)
    }

    @Test
    fun aFormatRefusalAlsoLeavesTheAppliedDoseUntouched() {
        val state = initialDoseState(300).withDraft("1.234", Category.POUR_OVER)

        assertEquals(300, state.appliedTenths)
        assertEquals(DoseDraft.Format, state.draftResult)
        assertTrue(state.stale)
    }

    @Test
    fun aValidDraftAppliesAndClearsStale() {
        val state = initialDoseState(300).withDraft("1", Category.POUR_OVER).withDraft("20", Category.POUR_OVER)

        assertEquals(200, state.appliedTenths)
        assertEquals("20", state.draft)
        assertEquals(DoseDraft.Valid(200), state.draftResult)
        assertFalse(state.stale)
    }

    @Test
    fun steppingRewritesTheDraftSoTheFieldAndTheFiguresAgree() {
        val state = initialDoseState(200).withStep(1, Category.POUR_OVER)

        assertEquals(205, state.appliedTenths)
        assertEquals("20.5", state.draft)
        assertEquals(DoseDraft.Valid(205), state.draftResult)
        assertFalse(state.stale)
    }

    @Test
    fun resettingReturnsToTheBaseDose() {
        val state = initialDoseState(300).withDraft("20", Category.POUR_OVER).reset(300)

        assertEquals(300, state.appliedTenths)
        assertEquals("30", state.draft)
        assertFalse(state.stale)
    }

    @Test
    fun resetIsOfferedOnlyWhenSomethingDiffersFromTheBase() {
        val base = initialDoseState(300)

        assertFalse("a fresh state needs no reset", canResetDose(base, 300))
        assertTrue("a changed dose can be reset", canResetDose(base.withDraft("20", Category.POUR_OVER), 300))
        assertTrue(
            "an invalid draft can be reset",
            canResetDose(base.withDraft("1", Category.POUR_OVER), 300),
        )
    }

    /**
     * The scaler refuses a dose outside the calculator bounds, so a base dose
     * outside them would make the detail screen throw. Validation already keeps
     * every record inside, and this pins that for the whole bundled catalog.
     */
    @Test
    fun theBaseDoseOfEveryCatalogRecipeSitsInsideTheCalculatorBounds() {
        Fixtures.catalog.recipes.forEach { recipe ->
            val tenths = toTenths(recipe.doseGrams)
            val bounds = com.cuppa.coffee.core.scaling.DOSE_BOUNDS_TENTHS.getValue(recipe.category)
            assertTrue(
                "${recipe.id} has a base dose of $tenths tenths, outside $bounds",
                tenths in bounds,
            )
            assertEquals(
                "the base dose must parse back from its own draft",
                DoseDraft.Valid(tenths),
                parseDoseDraft(formatDose(tenths), recipe.category),
            )
        }
    }
}
