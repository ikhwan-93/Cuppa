package com.cuppa.coffee.ui.explorer

import com.cuppa.coffee.core.model.CuppaJson
import com.cuppa.coffee.core.model.CustomRecipe
import com.cuppa.coffee.core.model.RecipeWire
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.validation.validateCustomRecipe
import com.cuppa.coffee.testing.Fixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The pure half of the Explorer: the merged order, the filters and the zero
 * state. Everything here is `web/src/core/library.ts` plus `Explorer.tsx`, so a
 * Compose test only has to prove the wiring.
 */
class ExplorerStateTest {

    private val curated: List<RecipeWire> = Fixtures.catalog.recipes

    private fun custom(
        id: String,
        updatedAt: String,
        title: String = "Bench test",
    ): CustomRecipe {
        val json = CuppaJson.parseToJsonElement(
            """
            {
              "id": "$id",
              "title": "$title",
              "summary": "A short bench note.",
              "category": "espresso",
              "temperature": "hot",
              "doseGrams": 18,
              "method": { "yieldGrams": 36, "waterTempCelsius": 93, "shotTargetSeconds": 28 },
              "preparation": ["Prepare."],
              "assembly": ["Serve."],
              "createdAt": "$updatedAt",
              "updatedAt": "$updatedAt"
            }
            """.trimIndent(),
        )
        val result = validateCustomRecipe(json)
        assertTrue("the custom record must validate, got $result", result is Result.Ok)
        return (result as Result.Ok).value
    }

    private fun idA() = "custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192"
    private fun idB() = "custom-6d2b1f77-8c4a-4b2e-9f3d-1a2b3c4d5e6f"

    @Test
    fun theBundledCatalogIsTheOneTheScreenIsBuiltFor() {
        assertEquals("the bundled catalog must hold 24 recipes", 24, curated.size)
        assertNotNull("the featured id must exist", curated.firstOrNull { it.id == FEATURED_ID })
    }

    @Test
    fun sortLibraryKeepsCatalogOrderThenCustomNewestFirst() {
        val older = custom(idA(), "2026-01-02T03:04:05.006Z", "Older")
        val newer = custom(idB(), "2026-03-02T03:04:05.006Z", "Newer")

        val sorted = sortLibrary(curated, listOf(older, newer))

        assertEquals(curated.size + 2, sorted.size)
        assertEquals(
            "curated recipes keep catalog order",
            curated.map { it.id },
            sorted.take(curated.size).map { it.id },
        )
        assertEquals(
            "custom recipes follow, newest first",
            listOf(idB(), idA()),
            sorted.drop(curated.size).map { it.id },
        )
    }

    @Test
    fun sortLibraryBreaksAnUpdatedAtTieByIdAscending() {
        val stamp = "2026-01-02T03:04:05.006Z"
        val a = custom(idA(), stamp)
        val b = custom(idB(), stamp)

        val sorted = sortLibrary(curated, listOf(b, a))

        assertEquals(listOf(idA(), idB()), sorted.drop(curated.size).map { it.id })
    }

    @Test
    fun theDefaultStateFeaturesTheV60AndShowsEveryCuratedRecipe() {
        val content = explorerContent(curated, emptyList(), emptyList(), ExplorerFilters())

        assertEquals(FEATURED_ID, content.featured?.id)
        assertEquals(curated.size, content.results.size)
        assertEquals(ZeroState.NONE, content.zeroState)
        assertTrue("the default state must carry no favourites", content.favoriteIds.isEmpty())
    }

    @Test
    fun anyNonDefaultFilterRemovesTheFeaturedSpread() {
        val byCategory = explorerContent(curated, emptyList(), emptyList(), ExplorerFilters(category = CategoryFilter.POUR_OVER))
        val byTemperature = explorerContent(curated, emptyList(), emptyList(), ExplorerFilters(temperature = TemperatureFilter.ICED))
        val byFavorites = explorerContent(curated, emptyList(), listOf("latte"), ExplorerFilters(favoritesOnly = true))

        assertNull("a category filter removes the featured spread", byCategory.featured)
        assertNull("a temperature filter removes the featured spread", byTemperature.featured)
        assertNull("a favourites filter removes the featured spread", byFavorites.featured)
    }

    @Test
    fun theThreeFiltersAreAnded() {
        val icedPourOver = explorerContent(
            curated,
            emptyList(),
            listOf("philocoffea-iced-v60", "latte"),
            ExplorerFilters(
                category = CategoryFilter.POUR_OVER,
                temperature = TemperatureFilter.ICED,
                favoritesOnly = true,
            ),
        )

        assertEquals(
            "only the favourited iced pour-over may survive all three filters",
            listOf("philocoffea-iced-v60"),
            icedPourOver.results.map { it.id },
        )
    }

    @Test
    fun anEmptyResultIsNoFavoritesOnlyWhenFavoritesAreTheReason() {
        val noFavorites = explorerContent(curated, emptyList(), emptyList(), ExplorerFilters(favoritesOnly = true))
        // A filter that matches nothing while favourites are not the reason: the
        // only recipe offered is a pour-over and the filter asks for espresso.
        val noMatches = explorerContent(
            listOf(Fixtures.recipe("hoffmann-ultimate-v60")),
            emptyList(),
            emptyList(),
            ExplorerFilters(category = CategoryFilter.ESPRESSO),
        )
        val withResults = explorerContent(curated, emptyList(), listOf("latte"), ExplorerFilters(favoritesOnly = true))

        assertEquals(ZeroState.NO_FAVORITES, noFavorites.zeroState)
        assertTrue("no favourites means no results", noFavorites.results.isEmpty())
        assertEquals(ZeroState.NO_MATCHES, noMatches.zeroState)
        assertTrue("the mismatched filter must leave no results", noMatches.results.isEmpty())
        assertEquals(ZeroState.NONE, withResults.zeroState)
    }

    @Test
    fun aCustomRecipeAppearsAfterEveryCuratedRecipe() {
        val recipe = custom(idA(), "2026-01-02T03:04:05.006Z")

        val content = explorerContent(curated, listOf(recipe), emptyList(), ExplorerFilters())

        assertEquals(curated.size + 1, content.results.size)
        assertEquals(idA(), content.results.last().id)
        assertTrue(
            "the custom recipe must follow the last curated one",
            content.results.indexOfFirst { it.id == idA() } > curated.lastIndex,
        )
        assertEquals(FEATURED_ID, content.featured?.id)
    }

    @Test
    fun theContentCarriesTheRevisionAndTheUnreadableFlag() {
        val content = explorerContent(
            curated,
            emptyList(),
            emptyList(),
            ExplorerFilters(),
            revision = 7,
            storageUnreadable = true,
        )

        assertEquals(7L, content.revision)
        assertTrue(content.storageUnreadable)
    }
}
