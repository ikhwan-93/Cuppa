package com.cuppa.coffee.core.scaling

import com.cuppa.coffee.core.model.Brewer
import com.cuppa.coffee.core.model.Category
import com.cuppa.coffee.core.model.EspressoRecipe
import com.cuppa.coffee.core.model.Grind
import com.cuppa.coffee.core.model.PourOverRecipe
import com.cuppa.coffee.core.model.PourStage
import com.cuppa.coffee.core.model.Recipe
import com.cuppa.coffee.core.model.RecipeWire
import com.cuppa.coffee.core.model.StageKind
import com.cuppa.coffee.core.model.Temperature
import com.cuppa.coffee.core.model.toDomain
import com.cuppa.coffee.core.model.toTenths
import com.cuppa.coffee.testing.Fixtures
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.fail
import org.junit.Test

@Serializable
private data class RoundDivVector(
    val name: String,
    val n: Int,
    val d: Int,
    val expected: Int,
)

@Serializable
private data class ScalingCase(
    val name: String,
    val recipeId: String? = null,
    val recipe: RecipeWire? = null,
    val doseTenths: Int,
    val expected: JsonObject,
)

@Serializable
private data class ScalingFixture(
    val roundDiv: List<RoundDivVector>,
    val cases: List<ScalingCase>,
)

class ScaleTest {

    private val fixture: ScalingFixture =
        Fixtures.FixtureJson.decodeFromString(ScalingFixture.serializer(), Fixtures.text("scaling.json"))

    private fun JsonElement.intValue(): Int? =
        if (this is JsonNull) null else (this as JsonPrimitive).content.toInt()

    private fun JsonElement.intList(): List<Int> = jsonArray.map { it.intValue()!! }

    private fun JsonElement.boolValue(): Boolean = (this as JsonPrimitive).content.toBoolean()

    @Test
    fun roundDivMatchesEveryFixtureVector() {
        assertEquals(6, fixture.roundDiv.size)
        fixture.roundDiv.forEach { vector ->
            assertEquals(vector.name, vector.expected, roundDiv(vector.n, vector.d))
        }
    }

    @Test
    fun roundDivRejectsANonPositiveDivisorAndANegativeNumerator() {
        assertThrows(IllegalArgumentException::class.java) { roundDiv(1, 0) }
        assertThrows(IllegalArgumentException::class.java) { roundDiv(1, -2) }
        assertThrows(IllegalArgumentException::class.java) { roundDiv(-1, 2) }
    }

    /** Review Focus 2: the doubled numerator must not wrap into a negative. */
    @Test
    fun roundDivDoesNotOverflowAtTheTopOfThePourOverBounds() {
        assertEquals(1_000_000_000, roundDiv(2_000_000_000, 2))
        assertEquals(Int.MAX_VALUE, roundDiv(Int.MAX_VALUE, 1))
    }

    @Test
    fun scaleRecipeMatchesEveryFixtureCase() {
        assertEquals(5, fixture.cases.size)
        fixture.cases.forEach { case ->
            val wire = case.recipe ?: Fixtures.recipe(requireNotNull(case.recipeId))
            val recipe = wire.toDomain()
            val actual = scaleRecipe(recipe, case.doseTenths)

            assertEquals(case.name, recipe.id, actual.recipeId)
            assertEquals(case.name, recipe.category, actual.category)
            assertEquals(case.name, recipe.temperature, actual.temperature)
            assertEquals(case.name, case.doseTenths, actual.doseTenths)
            assertEquals(case.name, toTenths(recipe.doseGrams), actual.baseDoseTenths)
            assertExpected(case.name, case.expected, actual)
        }
    }

    private fun assertExpected(caseName: String, expected: JsonObject, actual: ScaledRecipe) {
        val pourStages = actual.stages.orEmpty().filter { it.kind == StageKind.POUR }
        expected.forEach { (key, element) ->
            when (key) {
                "hotWaterTenths" -> assertEquals(caseName, element.intValue(), actual.hotWaterTenths)
                "iceTenths" -> assertEquals(caseName, element.intValue(), actual.iceTenths)
                "totalWaterTenths" -> assertEquals(caseName, element.intValue(), actual.totalWaterTenths)
                "cumulativeTenths" -> assertEquals(
                    caseName,
                    element.intList(),
                    pourStages.map { it.cumulativeTenths },
                )
                "incrementTenths" -> assertEquals(
                    caseName,
                    element.intList(),
                    pourStages.map { it.incrementTenths },
                )
                "yieldTenths" -> assertEquals(caseName, element.intValue(), actual.yieldTenths)
                "milkMlTenths" -> assertEquals(caseName, element.intValue(), actual.milkMlTenths)
                "condensedMilkTenths" -> assertEquals(
                    caseName,
                    element.intValue(),
                    actual.condensedMilkTenths,
                )
                "tonicMlTenths" -> assertEquals(caseName, element.intValue(), actual.tonicMlTenths)
                "dilutionWaterMlTenths" -> assertEquals(
                    caseName,
                    element.intValue(),
                    actual.dilutionWaterMlTenths,
                )
                "shotTargetSeconds" -> assertEquals(
                    caseName,
                    element.intValue(),
                    actual.shotTargetSeconds,
                )
                "milkTempCelsius" -> assertEquals(caseName, element.intValue(), actual.milkTempCelsius)
                "ratioTenths" -> assertEquals(caseName, element.intValue(), actual.ratioTenths)
                "secondaryRatioTenths" -> assertEquals(
                    caseName,
                    element.intValue(),
                    actual.secondaryRatioTenths,
                )
                "iceSharePercent" -> assertEquals(caseName, element.intValue(), actual.iceSharePercent)
                "tooSmall" -> assertEquals(caseName, element.boolValue(), actual.tooSmall)
                else -> fail("$caseName: unexpected expected-key $key")
            }
        }
    }

    /** Review Focus 3: an out-of-bounds dose must throw rather than clamp. */
    @Test
    fun scaleRecipeRejectsADoseOutsideTheCategoryBounds() {
        val espresso: Recipe = Fixtures.recipe("iced-spanish-latte").toDomain()
        assertEquals(Category.ESPRESSO, espresso.category)
        assertThrows(IllegalArgumentException::class.java) { scaleRecipe(espresso, 49) }
        assertThrows(IllegalArgumentException::class.java) { scaleRecipe(espresso, 301) }

        val pourOver: Recipe = Fixtures.recipe("hoffmann-ultimate-v60").toDomain()
        assertEquals(Category.POUR_OVER, pourOver.category)
        assertThrows(IllegalArgumentException::class.java) { scaleRecipe(pourOver, 49) }
        assertThrows(IllegalArgumentException::class.java) { scaleRecipe(pourOver, 1001) }

        // The bounds themselves are inclusive.
        scaleRecipe(espresso, 50)
        scaleRecipe(espresso, 300)
        scaleRecipe(pourOver, 50)
        scaleRecipe(pourOver, 1000)
    }

    @Test
    fun parseQuantityAcceptsWholeAndSingleDecimalInput() {
        assertEquals(180, parseQuantity("18"))
        assertEquals(185, parseQuantity("18.5"))
        assertEquals(185, parseQuantity("18,5"))
        assertEquals(185, parseQuantity(" 18.5 "))
    }

    @Test
    fun parseQuantityRejectsAnythingElse() {
        listOf("", "18.55", ".5", "18.", "1e2", "-18").forEach { text ->
            assertNull("parseQuantity(\"$text\") must be null", parseQuantity(text))
        }
    }

    /**
     * A whole part large enough to wrap the tenths product must be refused, not
     * silently reduced to a small in-range number the bounds would then accept.
     */
    @Test
    fun parseQuantityRejectsAWholePartThatWouldWrapTheTenthsValue() {
        assertNull(parseQuantity("1844674407370955162"))
    }

    /**
     * The quotient, not just the product, has to stay inside the `Int` range:
     * the multiplication is safe in `Long`, but a silent `.toInt()` would turn a
     * huge water figure into a plausible-looking gram value.
     */
    @Test
    fun scalingRefusesAQuotientThatLeavesTheIntRange() {
        val recipe = pourOver(hotWaterGrams = 200_000_000.0, iceGrams = null, doseGrams = 5.0)
        assertThrows(IllegalArgumentException::class.java) { scaleRecipe(recipe, 1_000) }
    }

    @Test
    fun scalingRefusesATotalWaterSumThatLeavesTheIntRange() {
        val recipe = pourOver(hotWaterGrams = 200_000_000.0, iceGrams = 200_000_000.0, doseGrams = 100.0)
        assertThrows(IllegalArgumentException::class.java) { scaleRecipe(recipe, 1_000) }
    }

    /**
     * `scaling.json` has no case with tonic, dilution water or a milk
     * temperature, so those three branches have no fixture coverage at all —
     * swapping the tonic and dilution assignments would pass every other test.
     * The catalog uses all three.
     */
    @Test
    fun tonicAndDilutionWaterAreScaledIntoTheirOwnFields() {
        val tonic = scaleRecipe(Fixtures.recipe("espresso-tonic").toDomain(), 200)
        assertEquals(1_333, tonic.tonicMlTenths)
        assertNull(tonic.dilutionWaterMlTenths)
        assertEquals(1_111, tonic.iceTenths)
        assertEquals(400, tonic.yieldTenths)
        assertEquals(20, tonic.ratioTenths)
        assertNull(tonic.milkMlTenths)
        assertNull(tonic.condensedMilkTenths)

        val americano = scaleRecipe(Fixtures.recipe("iced-americano").toDomain(), 90)
        assertEquals(500, americano.dilutionWaterMlTenths)
        assertNull(americano.tonicMlTenths)
        assertEquals(500, americano.iceTenths)
        assertEquals(180, americano.yieldTenths)
    }

    @Test
    fun milkVolumeScalesButMilkTemperatureDoesNot() {
        val latte = Fixtures.recipe("latte").toDomain() as EspressoRecipe
        assertEquals(68, latte.milkTempCelsius)

        val scaled = scaleRecipe(latte, 200)
        assertEquals(2_000, scaled.milkMlTenths)
        assertEquals(68, scaled.milkTempCelsius)
    }

    /**
     * `scaling.json` has no case carrying cocoa, sugar, syrup or caramel, so
     * those four branches have no fixture coverage — swapping any two of the
     * assignments would pass every other test. Both catalog drinks that use
     * them are checked, at a 1.5x dose, and the unused fields must stay null.
     */
    @Test
    fun flavourFieldsAreScaledIntoTheirOwnFields() {
        val mocha = scaleRecipe(Fixtures.recipe("mocha").toDomain(), 270)
        assertEquals(75, mocha.cocoaTenths)
        assertEquals(120, mocha.sugarTenths)
        assertEquals(225, mocha.dilutionWaterMlTenths)
        assertNull(mocha.syrupTenths)
        assertNull(mocha.caramelTenths)

        val macchiato = scaleRecipe(Fixtures.recipe("iced-caramel-macchiato").toDomain(), 270)
        assertEquals(150, macchiato.syrupTenths)
        assertEquals(150, macchiato.caramelTenths)
        assertNull(macchiato.cocoaTenths)
        assertNull(macchiato.sugarTenths)
        assertNull(macchiato.dilutionWaterMlTenths)
    }

    /** A recipe without flavourings leaves all four fields absent. */
    @Test
    fun flavourFieldsStayNullWhenTheRecipeHasNone() {
        val latte = scaleRecipe(Fixtures.recipe("latte").toDomain(), 200)
        assertNull(latte.cocoaTenths)
        assertNull(latte.sugarTenths)
        assertNull(latte.syrupTenths)
        assertNull(latte.caramelTenths)
    }

    private fun pourOver(hotWaterGrams: Double, iceGrams: Double?, doseGrams: Double): PourOverRecipe =
        PourOverRecipe(
            id = "synthetic-pour-over",
            title = "Synthetic",
            summary = "Synthetic.",
            temperature = if (iceGrams == null) Temperature.HOT else Temperature.ICED,
            doseGrams = doseGrams,
            preparation = listOf("Prepare."),
            assembly = listOf("Assemble."),
            brewer = Brewer.V60,
            hotWaterGrams = hotWaterGrams,
            iceGrams = iceGrams,
            waterTempCelsius = 95,
            grind = Grind.MEDIUM,
            durationSeconds = 120,
            stages = listOf(PourStage(0, "Bloom", "Bloom.", hotWaterGrams)),
        )
}
