package com.cuppa.coffee.core.model

import com.cuppa.coffee.testing.Fixtures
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
    fun catalogDecodesWithSchemaVersionOneAndEighteenRecipes() {
        assertEquals(1, Fixtures.catalog.schemaVersion)
        assertEquals(18, Fixtures.catalog.recipes.size)
    }

    @Test
    fun catalogIdsAreDistinct() {
        val ids = Fixtures.catalog.recipes.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun everyCatalogRecipeMapsToADomainRecipe() {
        Fixtures.catalog.recipes.forEach { wire ->
            val domain = wire.toDomain()
            assertEquals(wire.id, domain.id)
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
}
