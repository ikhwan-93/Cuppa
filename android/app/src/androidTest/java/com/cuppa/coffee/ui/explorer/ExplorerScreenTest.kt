package com.cuppa.coffee.ui.explorer

import androidx.activity.ComponentActivity
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cuppa.coffee.core.backup.ImportPreview
import com.cuppa.coffee.core.model.CustomRecipe
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.RecipeWire
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.model.fail
import com.cuppa.coffee.core.model.issue
import com.cuppa.coffee.core.model.ok
import com.cuppa.coffee.data.catalog.CatalogRepository
import com.cuppa.coffee.data.repository.LibraryRepository
import com.cuppa.coffee.data.repository.LibrarySnapshot
import com.cuppa.coffee.ui.theme.CuppaTheme
import com.cuppa.coffee.ui.theme.ProvideCuppaMetrics
import com.cuppa.coffee.ui.theme.cuppaWidthFor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.roundToInt

/**
 * The Explorer screen: the filters, the grid, the zero states and — the two
 * Review Focus items — the grid columns chosen from the available width, and a
 * favourite control that never shows a checkmark the database does not have.
 */
@RunWith(AndroidJUnit4::class)
class ExplorerScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var catalog: CatalogRepository
    private lateinit var viewModel: ExplorerViewModel
    private var library = FakeLibrary()

    private val isRadioButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
    private val isToggleOff = SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off)

    /**
     * The web label is `Add {title} to favorites`, so the title sits between
     * the verb and the noun; "to favorites" is the part that only the add
     * state carries.
     */
    private val isAddToFavorites = hasContentDescription("to favorites", substring = true)

    @Before
    fun setUp() {
        catalog = CatalogRepository.create(ApplicationProvider.getApplicationContext())
    }

    private fun curatedRecipe(id: String): RecipeWire {
        val result = runBlocking { catalog.catalog() }
        assertTrue("the bundled catalog must load, got $result", result is Result.Ok)
        return (result as Result.Ok).value.recipes.first { it.id == id }
    }

    /**
     * A tall viewport composes the whole page, which the structural assertions
     * need; the interactive tests use the real viewport and scroll instead.
     */
    private fun launch(widthDp: Int = 400, fontScale: Float = 1f, viewportHeight: Dp? = null) {
        val created = ExplorerViewModel(catalog, library)
        viewModel = created
        compose.setContent {
            CuppaTheme {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        Box(
                            Modifier
                                .requiredWidth(widthDp.dp)
                                .then(
                                    if (viewportHeight != null) Modifier.height(viewportHeight) else Modifier,
                                ),
                        ) {
                            BoxWithConstraints {
                                ProvideCuppaMetrics(cuppaWidthFor(maxWidth.value.roundToInt())) {
                                    val state by created.state.collectAsStateWithLifecycle()
                                    val filters by created.filters.collectAsStateWithLifecycle()
                                    val notice by created.notice.collectAsStateWithLifecycle()
                                    ExplorerScreen(
                                        state = state,
                                        filters = filters,
                                        onCategory = created::setCategory,
                                        onTemperature = created::setTemperature,
                                        onFavoritesOnly = created::setFavoritesOnly,
                                        onClearFilters = created::clearFilters,
                                        onOpenRecipe = {},
                                        onToggleFavorite = created::toggleFavorite,
                                        notice = notice,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("explorer-grid").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun scrollTo(matcher: SemanticsMatcher) {
        compose.onNodeWithTag("explorer-grid").performScrollToNode(matcher)
        compose.waitForIdle()
    }

    private fun content(): ExplorerContent =
        (viewModel.state.value as ExplorerUiState.Ready).content

    @Test
    fun theDefaultStateShowsTheFeaturedSpreadBothFilterGroupsAndEighteenRecipes() {
        launch(viewportHeight = 4_000.dp)

        compose.onNodeWithTag("featured-spread").assertExists()
        compose.onNodeWithText("Recipes").assertExists()
        compose.onNodeWithText("18 recipes").assertExists()
        assertEquals(
            "two segmented groups of three options",
            6,
            compose.onAllNodes(isRadioButton).fetchSemanticsNodes().size,
        )
    }

    @Test
    fun atCompactWidthTheGridHasOneColumn() {
        launch(widthDp = 400)
        compose.onNodeWithTag("explorer-grid-columns-1").assertExists()
    }

    @Test
    fun atMediumWidthTheGridHasTwoColumns() {
        launch(widthDp = 700)
        compose.onNodeWithTag("explorer-grid-columns-2").assertExists()
    }

    @Test
    fun atExpandedWidthTheGridHasThreeColumns() {
        launch(widthDp = 1000)
        compose.onNodeWithTag("explorer-grid-columns-3").assertExists()
    }

    @Test
    fun choosingPourOverKeepsOnlyPourOverRecipesAndRemovesTheFeaturedSpread() {
        launch()
        scrollTo(hasText("Favorites only"))

        compose.onAllNodes(hasText("Pour-over") and isRadioButton)[0].performClick()
        compose.waitUntil(10_000) { content().results.size == 8 }

        assertNull("a filtered state carries no featured spread", content().featured)
        scrollTo(hasText("8 recipes"))
        compose.onNodeWithTag("featured-spread").assertDoesNotExist()

        scrollTo(hasText("Reset filters"))
        compose.onNodeWithText("Reset filters").performClick()
        compose.waitUntil(10_000) { content().results.size == 18 }

        assertNotNull("resetting restores the featured spread", content().featured)
    }

    @Test
    fun favoritesOnlyWithNoFavoritesShowsTheNoFavoritesZeroState() {
        launch()
        scrollTo(hasText("Favorites only"))

        compose.onNodeWithText("Favorites only").performClick()
        compose.waitUntil(10_000) { content().results.isEmpty() }

        assertEquals(ZeroState.NO_FAVORITES, content().zeroState)
        scrollTo(hasText("No favorites yet."))
        compose.onNodeWithText("Show all recipes").assertExists()
    }

    /**
     * Review Focus 3: the revision moved under the screen. The write must be
     * refused, nothing may be written, and the control must not show a
     * checkmark the database does not have.
     */
    @Test
    fun aStaleRevisionWritesNothingAndLeavesTheControlUnchecked() {
        launch()
        scrollTo(isAddToFavorites)

        library.moveRevision()

        compose.onAllNodes(isAddToFavorites)[0].performClick()
        compose.waitUntil(10_000) { library.setFavoriteCalls.isNotEmpty() }
        compose.waitForIdle()

        assertEquals("the write must have been attempted exactly once", 1, library.setFavoriteCalls.size)
        assertEquals("the screen must offer the revision it last saw", 0L, library.setFavoriteCalls[0].third)
        assertTrue("nothing may be written", library.favorites.isEmpty())

        compose.onAllNodes(isAddToFavorites)[0].assert(isToggleOff)

        scrollTo(hasText("Could not save. Nothing was changed."))
        compose.onNodeWithText("Could not save. Nothing was changed.").assertExists()
    }

    /** Review Focus 3: an unreadable library is reported and the control is off. */
    @Test
    fun anUnreadableLibraryShowsTheNoticeAndDisablesTheFavoriteControls() {
        library = FakeLibrary(unreadable = listOf("custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192"))
        launch()

        compose.waitUntil(10_000) { content().storageUnreadable }
        compose.onNodeWithText("Couldn't load your saved data.").assertExists()

        scrollTo(isAddToFavorites)
        compose.onAllNodes(isAddToFavorites)[0].assertIsNotEnabled()
    }

    /**
     * Doc 01: a recipe title is never truncated. At a 200 % text scale the
     * title must wrap onto more than one line and the card must grow with it,
     * so the title is measured against a single line of the same style.
     */
    @Test
    fun aCardTitleWrapsInsteadOfTruncatingAtTwoHundredPercentText() {
        val recipe = curatedRecipe("hedrick-1-2-1")
        compose.setContent {
            CuppaTheme {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                    Column {
                        RecipeCard(
                            recipe = recipe,
                            isFavorite = false,
                            favoriteEnabled = true,
                            onOpen = {},
                            onToggleFavorite = {},
                            modifier = Modifier
                                .width(320.dp)
                                .testTag("card"),
                        )
                        Text(
                            text = "x",
                            style = CuppaTheme.type.cardTitle,
                            modifier = Modifier.testTag("single-line"),
                        )
                    }
                }
            }
        }
        compose.waitForIdle()

        val title = compose.onNodeWithText("Hedrick 1-2-1 Pour-Over")
        title.assertIsDisplayed()

        val single = compose.onNodeWithTag("single-line").getUnclippedBoundsInRoot()
        val singleHeight = single.bottom - single.top
        val titleBounds = title.getUnclippedBoundsInRoot()
        val titleHeight = titleBounds.bottom - titleBounds.top

        assertTrue(
            "the title must wrap onto more than one line, was $titleHeight for a $singleHeight line",
            titleHeight > singleHeight,
        )

        val card = compose.onNodeWithTag("card").getUnclippedBoundsInRoot()
        assertTrue(
            "the title must fit inside the card, was $titleBounds in $card",
            titleBounds.bottom <= card.bottom,
        )
    }

    /** A library whose revision another writer can move without this observer seeing it. */
    private class FakeLibrary(private val unreadable: List<String> = emptyList()) : LibraryRepository {

        private var revision: Long = 0
        private val favoriteIds = mutableListOf<String>()
        private val snapshots = MutableStateFlow(snapshot())

        val setFavoriteCalls = mutableListOf<Triple<String, Boolean, Long>>()
        val favorites: List<String> get() = favoriteIds.toList()

        private fun snapshot() = LibrarySnapshot(revision, emptyList(), favoriteIds.toList(), unreadable)

        fun moveRevision() {
            revision += 1
        }

        override fun observeLibrary(): Flow<LibrarySnapshot> = snapshots

        override suspend fun readLibrary(): Result<LibrarySnapshot> =
            if (unreadable.isEmpty()) {
                ok(snapshots.value)
            } else {
                fail(unreadable.map { issue("/recipes/$it", IssueCode.STORAGE_FAILED) })
            }

        override suspend fun setFavorite(id: String, favorite: Boolean, expectedRevision: Long): Result<Long> {
            setFavoriteCalls += Triple(id, favorite, expectedRevision)
            if (expectedRevision != revision) {
                return fail(listOf(issue("/library_meta/revision", IssueCode.STORAGE_FAILED)))
            }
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

        override suspend fun resetLibrary(expectedRevision: Long): Result<Long> = fail(emptyList())
    }
}
