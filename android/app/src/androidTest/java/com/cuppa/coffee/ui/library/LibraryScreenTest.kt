package com.cuppa.coffee.ui.library

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cuppa.coffee.core.backup.ImportPreview
import com.cuppa.coffee.core.model.CuppaJson
import com.cuppa.coffee.core.model.CustomRecipe
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.model.fail
import com.cuppa.coffee.core.model.ok
import com.cuppa.coffee.core.validation.validateCustomRecipe
import com.cuppa.coffee.data.repository.LibraryRepository
import com.cuppa.coffee.data.repository.LibrarySnapshot
import com.cuppa.coffee.ui.theme.CuppaTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The library list: the user's own recipes, newest first, reusing the same card
 * as the Explorer so the two lists cannot drift.
 */
@RunWith(AndroidJUnit4::class)
class LibraryScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableListOf<String>()

    private val isToggleOff = SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off)
    private val isAddToFavorites = hasContentDescription("to favorites", substring = true)

    private fun custom(
        id: String,
        title: String,
        createdAt: String,
        updatedAt: String = createdAt,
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
              "preparation": ["Prepare the cup."],
              "assembly": ["Serve."],
              "createdAt": "$createdAt",
              "updatedAt": "$updatedAt"
            }
            """.trimIndent(),
        )
        val result = validateCustomRecipe(json)
        assertTrue("the custom record must validate, got $result", result is Result.Ok)
        return (result as Result.Ok).value
    }

    private fun launch(library: LibraryRepository, viewportHeight: Dp? = null) {
        val viewModel = LibraryViewModel(library)
        compose.setContent {
            CuppaTheme {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, 1f)) {
                    Box(
                        Modifier
                            .requiredWidth(400.dp)
                            .then(if (viewportHeight != null) Modifier.requiredHeight(viewportHeight) else Modifier),
                    ) {
                        val state by viewModel.state.collectAsStateWithLifecycle()
                        val notice by viewModel.notice.collectAsStateWithLifecycle()
                        LibraryScreen(
                            state = state,
                            onOpen = { opened += it },
                            onToggleFavorite = viewModel::toggleFavorite,
                            notice = notice,
                        )
                    }
                }
            }
        }
        compose.waitUntil(10_000) { viewModel.state.value !is LibraryUiState.Loading }
        compose.waitForIdle()
    }

    private fun scrollTo(text: String) {
        compose.onNodeWithTag("library-list").performScrollToNode(hasText(text))
        compose.waitForIdle()
    }

    @Test
    fun anEmptyLibraryShowsTheEmptyCopyAndNoCardsAndNoAddButton() {
        launch(FakeLibrary())

        compose.onNodeWithText("No custom recipes yet").assertExists()
        assertEquals("no card may be rendered", 0, compose.onAllNodes(isAddToFavorites).fetchSemanticsNodes().size)
        // The "Add recipe" call to action belongs to plan E.
        compose.onAllNodesWithText("Add recipe").fetchSemanticsNodes().isEmpty().let {
            assertTrue("no add call to action in this plan", it)
        }
    }

    @Test
    fun twoCustomRecipesRenderNewestFirst() {
        val library = FakeLibrary(
            recipes = listOf(
                custom("custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192", "Older", "2026-01-02T03:04:05.006Z"),
                custom("custom-6d2b1f77-8c4a-4b2e-9f3d-1a2b3c4d5e6f", "Newer", "2026-03-02T03:04:05.006Z"),
            ),
        )
        launch(library, viewportHeight = 4_000.dp)

        val older = compose.onNodeWithText("Older").fetchSemanticsNode().boundsInRoot
        val newer = compose.onNodeWithText("Newer").fetchSemanticsNode().boundsInRoot
        assertTrue("the newer recipe must be above the older one, was $newer over $older", newer.top < older.top)
    }

    @Test
    fun tappingACardOpensThatRecipe() {
        launch(
            FakeLibrary(
                recipes = listOf(
                    custom("custom-6d2b1f77-8c4a-4b2e-9f3d-1a2b3c4d5e6f", "Newer", "2026-03-02T03:04:05.006Z"),
                ),
            ),
            viewportHeight = 4_000.dp,
        )

        compose.onNodeWithText("Newer").performClick()
        compose.waitForIdle()

        assertEquals(listOf("custom-6d2b1f77-8c4a-4b2e-9f3d-1a2b3c4d5e6f"), opened)
    }

    @Test
    fun anUnreadableLibraryShowsTheNoticeAndDisablesTheFavoriteControls() {
        launch(
            FakeLibrary(
                recipes = listOf(custom("custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192", "Older", "2026-01-02T03:04:05.006Z")),
                unreadable = listOf("custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192"),
            ),
            viewportHeight = 4_000.dp,
        )

        compose.onNodeWithText("Couldn't load your saved data.").assertExists()
        scrollTo("Older")
        compose.onAllNodes(isAddToFavorites)[0].assertIsNotEnabled()
    }

    @Test
    fun aFavouriteWriteIsNeverOptimistic() {
        val recipe = custom("custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192", "Older", "2026-01-02T03:04:05.006Z")
        val library = FakeLibrary(recipes = listOf(recipe))
        launch(library, viewportHeight = 4_000.dp)

        library.moveRevision()
        compose.onAllNodes(isAddToFavorites)[0].performClick()
        compose.waitUntil(10_000) { library.setFavoriteCalls.isNotEmpty() }
        compose.waitForIdle()

        assertEquals("nothing may be written", emptyList<String>(), library.favorites)
        compose.onAllNodes(isAddToFavorites)[0].assert(isToggleOff)
        scrollTo("Could not save. Nothing was changed.")
        compose.onNodeWithText("Could not save. Nothing was changed.").assertExists()
    }

    private class FakeLibrary(
        private val recipes: List<CustomRecipe> = emptyList(),
        private val unreadable: List<String> = emptyList(),
    ) : LibraryRepository {

        private var revision: Long = 0
        private val favoriteIds = mutableListOf<String>()
        private val snapshots = MutableStateFlow(snapshot())

        val setFavoriteCalls = mutableListOf<Triple<String, Boolean, Long>>()
        val favorites: List<String> get() = favoriteIds.toList()

        private fun snapshot() = LibrarySnapshot(revision, recipes, favoriteIds.toList(), unreadable)

        fun moveRevision() {
            revision += 1
        }

        override fun observeLibrary(): Flow<LibrarySnapshot> = snapshots

        override suspend fun readLibrary(): Result<LibrarySnapshot> =
            if (unreadable.isEmpty()) ok(snapshots.value) else fail(emptyList())

        override suspend fun setFavorite(id: String, favorite: Boolean, expectedRevision: Long): Result<Long> {
            setFavoriteCalls += Triple(id, favorite, expectedRevision)
            if (expectedRevision != revision) return fail(emptyList())
            if (favorite) favoriteIds += id else favoriteIds.remove(id)
            revision += 1
            snapshots.value = snapshot()
            return ok(revision)
        }

        override suspend fun upsertCustom(recipe: CustomRecipe, expectedRevision: Long): Result<Long> =
            fail(emptyList())

        override suspend fun deleteCustom(id: String, expectedRevision: Long): Result<Long> = fail(emptyList())

        override suspend fun applyImport(preview: ImportPreview, expectedRevision: Long): Result<Long> =
            fail(emptyList())

        override suspend fun resetLibrary(): Result<Long> = fail(emptyList())
    }
}
