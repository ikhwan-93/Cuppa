package com.cuppa.coffee.core.model

import com.cuppa.coffee.testing.Fixtures
import com.cuppa.coffee.testing.ValidationFixture
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class WireModelsTest {

    @Test
    fun catalogDecodesWithSchemaVersionOneAndTheExpectedRecipeCount() {
        assertEquals(1, Fixtures.catalog.schemaVersion)
        // Derived from the shared fixture rather than pinned: the catalog grows
        // every few releases and a literal here went stale twice.
        val expected = Fixtures.FixtureJson
            .decodeFromString(ValidationFixture.serializer(), Fixtures.text("validation.json"))
            .expectCatalogEntries
        assertEquals(expected, Fixtures.catalog.recipes.size)
    }

    @Test
    fun catalogIdsAreDistinct() {
        val ids = Fixtures.catalog.recipes.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun everyCatalogRecipeRoundTripsThroughDomain() {
        Fixtures.catalog.recipes.forEach { wire ->
            assertEquals(wire.id, wire, wire.toDomain().toWire())
        }
    }

    @Test
    fun customTimestampsRoundTripForBothCategories() {
        Category.entries.forEach { category ->
            val wire = Fixtures.catalog.recipes.first { it.category == category }.copy(
                id = "custom-00000000-0000-4000-8000-000000000000",
                provenance = null,
                createdAt = "2026-01-02T03:04:05.000Z",
                updatedAt = "2026-02-03T04:05:06.123Z",
            )
            assertEquals(category.name, wire, wire.toDomain().toWire())
        }
    }

    @Test
    fun unknownRootKeyIsRejected() {
        val json = """{"schemaVersion":1,"recipes":[],"extra":true}"""
        try {
            CuppaJson.decodeFromString<RecipeCatalog>(json)
            fail("an unknown root key should be rejected")
        } catch (expected: SerializationException) {
            // ignoreUnknownKeys = false
        }
    }

    @Test
    fun encodingOmitsNullOptionalFields() {
        val wire = RecipeWire(
            id = "custom-00000000-0000-4000-8000-000000000000",
            title = "T",
            summary = "S",
            category = Category.ESPRESSO,
            temperature = Temperature.HOT,
            doseGrams = 18.0,
            method = MethodWire(
                waterTempCelsius = 93,
                yieldGrams = 36.0,
                shotTargetSeconds = 28,
            ),
            preparation = listOf("Prepare."),
            assembly = listOf("Serve."),
        )
        val text = CuppaJson.encodeToString(wire)
        assertTrue(text.contains("\"doseGrams\""))
        assertFalse(text.contains("provenance"))
        assertFalse(text.contains("createdAt"))
        assertFalse(text.contains("updatedAt"))
    }

    @Test
    fun actionStageDecodesWithoutCumulativeWater() {
        val json = """{"atSeconds":45,"kind":"action","label":"Stir","instruction":"Stir."}"""
        val stage = CuppaJson.decodeFromString<StageWire>(json)
        assertEquals(StageKind.ACTION, stage.kind)
        assertNull(stage.cumulativeWaterGrams)
    }

    @Test
    fun fixturesExposeACatalogRecipeById() {
        val wire = Fixtures.recipe("hoffmann-ultimate-v60")
        assertEquals("hoffmann-ultimate-v60", wire.id)
    }

    /** `isLenient = false`: an unquoted key is not JSON. */
    @Test
    fun anUnquotedKeyIsRejected() {
        val json = """{atSeconds:0,"kind":"pour","label":"Bloom","instruction":"Bloom."}"""
        try {
            CuppaJson.decodeFromString<StageWire>(json)
            fail("an unquoted key should be rejected")
        } catch (expected: SerializationException) {
            // isLenient = false
        }
    }

    /** `allowSpecialFloatingPointValues = false`: `NaN` is not a JSON number. */
    @Test
    fun aNonFiniteNumberIsRejected() {
        val json =
            """{"atSeconds":0,"kind":"pour","label":"Bloom","instruction":"Bloom.","cumulativeWaterGrams":NaN}"""
        try {
            CuppaJson.decodeFromString<StageWire>(json)
            fail("NaN should be rejected")
        } catch (expected: SerializationException) {
            // allowSpecialFloatingPointValues = false
        }
    }

    /**
     * An unknown enum token must throw. This guards strict enum decoding; note
     * that `coerceInputValues` has no observable effect on today's DTOs, because
     * no non-nullable property carries a default for it to coerce to.
     */
    @Test
    fun anUnknownEnumTokenIsRejected() {
        val json = """{"atSeconds":0,"kind":"pourx","label":"Bloom","instruction":"Bloom."}"""
        try {
            CuppaJson.decodeFromString<StageWire>(json)
            fail("an unknown enum token should be rejected")
        } catch (expected: SerializationException) {
            // strict enum decoding
        }
    }
}
