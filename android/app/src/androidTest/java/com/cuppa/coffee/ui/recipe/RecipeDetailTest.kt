package com.cuppa.coffee.ui.recipe

import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cuppa.coffee.core.backup.ImportPreview
import com.cuppa.coffee.core.model.CuppaJson
import com.cuppa.coffee.core.model.CustomRecipe
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.model.Source
import com.cuppa.coffee.core.model.fail
import com.cuppa.coffee.core.model.ok
import com.cuppa.coffee.core.validation.validateCustomRecipe
import com.cuppa.coffee.data.catalog.CatalogRepository
import com.cuppa.coffee.data.repository.LibraryRepository
import com.cuppa.coffee.data.repository.LibrarySnapshot
import com.cuppa.coffee.ui.theme.CuppaTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The recipe detail screen: the sections doc 03 orders, the one brewer's rule
 * below the title, the dose calculator that never applies partial input, and
 * the source rows that validate before they open anything.
 */
@RunWith(AndroidJUnit4::class)
class RecipeDetailTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var catalog: CatalogRepository
    private lateinit var viewModel: RecipeViewModel
    private var library = FakeLibrary()

    private val opened = mutableListOf<String>()
    private var openResult = SourceOpenResult.OPENED

    @Before
    fun setUp() {
        catalog = CatalogRepository.create(ApplicationProvider.getApplicationContext())
    }

    private fun launch(
        id: String = "hoffmann-ultimate-v60",
        viewportHeight: Dp? = null,
        fontScale: Float = 1f,
    ) {
        val created = RecipeViewModel(id, catalog, library)
        viewModel = created
        compose.setContent {
            CuppaTheme {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                    Box(
                        Modifier
                            .requiredWidth(400.dp)
                            .then(
                                // `height` is coerced to the parent's constraints, so a
                                // tall viewport has to be required.
                                if (viewportHeight != null) Modifier.requiredHeight(viewportHeight) else Modifier,
                            ),
                    ) {
                        val state by created.state.collectAsStateWithLifecycle()
                        val notice by created.notice.collectAsStateWithLifecycle()
                        RecipeDetailScreen(
                            state = state,
                            onBack = {},
                            onToggleFavorite = created::toggleFavorite,
                            onDraft = created::setDraft,
                            onStep = created::step,
                            onResetDose = created::resetDose,
                            onDoseBlur = created::onDoseBlur,
                            notice = notice,
                            openSource = { url ->
                                opened += url
                                openResult
                            },
                        )
                    }
                }
            }
        }
        compose.waitUntil(10_000) { created.state.value !is RecipeUiState.Loading }
        compose.waitForIdle()
    }

    private fun scrollTo(text: String) {
        compose.onNodeWithTag("recipe-detail").performScrollToNode(hasText(text))
        compose.waitForIdle()
    }

    private fun ready(): RecipeUiState.Ready = viewModel.state.value as RecipeUiState.Ready

    private fun customRecipe(pour: Boolean = false): CustomRecipe {
        val method = if (pour) """{"brewer":"v60","hotWaterGrams":300,"waterTempCelsius":93,"grind":"medium","durationSeconds":180,"stages":[{"kind":"pour","atSeconds":0,"label":"Pour","instruction":"Pour all water.","cumulativeWaterGrams":300}]}"""
            else """{"yieldGrams":36,"waterTempCelsius":93,"shotTargetSeconds":28}"""
        val json = CuppaJson.parseToJsonElement(
            """
            {
              "id": "custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192",
              "title": "Bench test",
              "summary": "A short bench note.",
              "category": "${if (pour) "pour-over" else "espresso"}",
              "temperature": "hot",
              "doseGrams": 18,
              "method": $method,
              "preparation": ["Prepare the cup."],
              "assembly": ["Serve."],
              "createdAt": "2026-01-02T03:04:05.006Z",
              "updatedAt": "2026-01-02T03:04:05.006Z"
            }
            """.trimIndent(),
        )
        val result = validateCustomRecipe(json)
        assertTrue("the custom record must validate, got $result", result is Result.Ok)
        return (result as Result.Ok).value
    }

    @Test
    fun aCuratedRecipeRendersEverySectionAndExactlyOneRuleBelowTheTitle() {
        launch(viewportHeight = 6_000.dp)

        compose.onNodeWithText("Hoffmann Ultimate V60").assertExists()
        compose.onNodeWithText("At a glance").assertExists()
        compose.onNodeWithText("Scale").assertExists()
        compose.onNodeWithText("Preparation").assertExists()
        compose.onNodeWithText("Pour schedule").assertExists()
        compose.onNodeWithText("Assembly").assertExists()
        compose.onNodeWithText("Attribution").assertExists()

        assertEquals(
            "the brewer's rule must appear exactly once on this screen",
            1,
            compose.onAllNodesWithTag("brewers-rule").fetchSemanticsNodes().size,
        )

        val title = compose.onNodeWithText("Hoffmann Ultimate V60").getUnclippedBoundsInRoot()
        val rule = compose.onNodeWithTag("brewers-rule").getUnclippedBoundsInRoot()
        assertTrue("the rule must sit below the title, was $rule under $title", rule.top >= title.bottom)
    }

    @Test
    fun aCustomRecipeRendersTheSameSectionsAndNoAttribution() {
        library = FakeLibrary(recipes = listOf(customRecipe()))
        launch(id = "custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192", viewportHeight = 6_000.dp)

        compose.onNodeWithText("Bench test").assertExists()
        compose.onNodeWithText("At a glance").assertExists()
        compose.onNodeWithText("Scale").assertExists()
        compose.onNodeWithText("Preparation").assertExists()
        compose.onNodeWithText("Shot").assertExists()
        compose.onNodeWithText("Assembly").assertExists()

        // A custom record cannot carry provenance: validation refuses the key, so
        // there is nothing to attribute and web hides the section too.
        compose.onNodeWithText("Attribution").assertDoesNotExist()
        assertTrue("a custom recipe is not curated", ready().isCustom)
    }

    /**
     * Review Focus 4: partial input never becomes applied state.
     */
    @Test
    fun anOutOfRangeDoseMarksThePreviewStaleAndLeavesTheFiguresAtTheBaseDose() {
        launch(viewportHeight = 6_000.dp)

        val base = ready().scaled
        compose.onNodeWithTag("dose-field").performTextClearance()
        compose.onNodeWithTag("dose-field").performTextInput("1")
        compose.waitForIdle()

        assertTrue("the preview must be marked stale", ready().dose.stale)
        assertEquals("the applied dose must not move", base.doseTenths, ready().scaled.doseTenths)
        assertEquals("the figures must stay at the base", base.hotWaterTenths, ready().scaled.hotWaterTenths)
        compose.onNodeWithText("The figures below are stale until the dose is valid.").assertExists()
    }

    @Test
    fun aValidDoseAppliesItAndUpdatesThePourTargets() {
        launch(viewportHeight = 6_000.dp)

        val base = ready().scaled
        compose.onNodeWithTag("dose-field").performTextClearance()
        compose.onNodeWithTag("dose-field").performTextInput("20")
        compose.waitForIdle()

        val scaled = ready().scaled
        assertEquals("the applied dose must be 20 g", 200, scaled.doseTenths)
        assertTrue("the dose must have moved", scaled.doseTenths != base.doseTenths)
        assertTrue(
            "the pour targets must have moved",
            scaled.stages!!.first().cumulativeTenths != base.stages!!.first().cumulativeTenths,
        )
        assertEquals("the first target at 20 g", 400, scaled.stages!!.first().cumulativeTenths)
        compose.onAllNodesWithText("40 g").fetchSemanticsNodes().isNotEmpty().let {
            assertTrue("the scaled first target must be visible", it)
        }
    }

    @Test
    fun theStepperClampsAtTheCategoryMaximum() {
        launch(id = "latte", viewportHeight = 6_000.dp)

        assertEquals("the base dose is 18 g", 180, ready().scaled.doseTenths)
        repeat(30) {
            compose.onNodeWithTag("dose-increase").performClick()
        }
        compose.waitForIdle()

        assertEquals("espresso clamps at 30 g", 300, ready().scaled.doseTenths)
        assertEquals("30", ready().dose.draft)
    }

    @Test
    fun resetDoseReturnsToTheBase() {
        launch(id = "latte", viewportHeight = 6_000.dp)

        repeat(4) { compose.onNodeWithTag("dose-increase").performClick() }
        compose.waitForIdle()
        assertEquals(200, ready().scaled.doseTenths)

        compose.onNodeWithTag("dose-reset").performClick()
        compose.waitForIdle()

        assertEquals(180, ready().scaled.doseTenths)
        assertEquals("18", ready().dose.draft)
    }

    @Test
    fun anIdThatNamesNothingShowsTheNotFoundCopy() {
        launch(id = "no-such-recipe", viewportHeight = 6_000.dp)

        assertTrue("the state must be not found", viewModel.state.value is RecipeUiState.NotFound)
        compose.onNodeWithText("Recipe not found").assertExists()
        compose.onNodeWithText("Back to Explore").assertExists()
    }

    @Test
    fun anUnreadableLibraryShowsTheNoticeAndDisablesTheFavoriteControl() {
        library = FakeLibrary(unreadable = listOf("custom-3f1c8a52-6b1e-4c3d-9a8b-2d4e6f708192"))
        launch(viewportHeight = 6_000.dp)

        compose.onNodeWithText("Couldn't load your saved data.").assertExists()
        compose.onNodeWithTag("recipe-favorite").assertIsNotEnabled()
    }

    /**
     * Review Focus 5: the intent is built only for a URL the validator accepts.
     */
    @Test
    fun theDefaultOpenerBuildsAnActionViewIntentOnlyForAValidHttpsUrl() {
        val good = sourceIntent("https://www.hario-usa.com/blogs/recipes-and-more-from-friends/james-hoffmann-uitimate-v60-technique")
        assertNotNull("a valid https URL must build an intent", good)
        assertEquals(Intent.ACTION_VIEW, good!!.action)
        assertEquals(
            Uri.parse("https://www.hario-usa.com/blogs/recipes-and-more-from-friends/james-hoffmann-uitimate-v60-technique"),
            good.data,
        )

        assertNull("plain http is refused", sourceIntent("http://example.com/a"))
        assertNull("a script URL is refused", sourceIntent("javascript:alert(1)"))
        assertNull("a credential URL is refused", sourceIntent("https://user:pass@example.com/a"))
        assertNull("a hostless URL is refused", sourceIntent("https:///a"))
    }

    @Test
    fun tappingAValidSourceOpensItThroughTheOpener() {
        launch(viewportHeight = 6_000.dp)
        scrollTo("James Hoffmann — Ultimate V60 Technique")

        compose.onNodeWithText("The Ultimate V60 Technique").performClick()
        compose.waitForIdle()

        assertEquals(
            "the validated URL must reach the opener",
            listOf("https://www.youtube.com/watch?v=AI4ynXzkSQo"),
            opened,
        )
        compose.onNodeWithTag("source-message").assertDoesNotExist()
    }

    @Test
    fun aDeviceWithNoBrowserShowsTheNoAppCopyInsteadOfCrashing() {
        openResult = SourceOpenResult.NO_APP
        launch(viewportHeight = 6_000.dp)
        scrollTo("James Hoffmann — Ultimate V60 Technique")

        compose.onNodeWithText("The Ultimate V60 Technique").performClick()
        compose.waitForIdle()

        assertEquals(1, opened.size)
        compose.onNodeWithText("No app can open this link.").assertExists()
    }

    @Test
    fun anInvalidSourceUrlOpensNothingAndShowsTheErrorCopy() {
        var invalid = 0
        var openedCount = 0
        compose.setContent {
            CuppaTheme {
                var message by remember { mutableStateOf<SourceMessage?>(null) }
                Column {
                    ProvenanceDisclosure(
                        sources = listOf(Source("Bad link", "Nowhere", "javascript:alert(1)")),
                        onOpen = { openedCount += 1 },
                        onInvalid = {
                            invalid += 1
                            message = SourceMessage.INVALID
                        },
                    )
                    SourceMessageBanner(message)
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Bad link").performClick()
        compose.waitForIdle()

        assertEquals("nothing may be opened", 0, openedCount)
        assertEquals("the refusal must be reported", 1, invalid)
        compose.onNodeWithText("This link is not valid, so nothing was opened.").assertExists()
    }

    @Test
    fun theAtAGlanceFiguresAndTheRuleStayReadableAtTwoHundredPercentText() {
        launch(viewportHeight = 6_000.dp, fontScale = 2f)

        // `onNodeWithText` matches the smallest node, which for an unwrapped
        // title is the text node itself. At 200 % the title shares its row with
        // the favourite control, so it may be split over several text nodes;
        // the merged parent carries the whole sentence either way.
        val title = compose.onAllNodes(hasText("Hoffmann Ultimate V60"))
        assertTrue("the title must be rendered", title.fetchSemanticsNodes().isNotEmpty())

        assertEquals(
            "the rule is still the only one",
            1,
            compose.onAllNodesWithTag("brewers-rule").fetchSemanticsNodes().size,
        )
        compose.onAllNodesWithText("500 g").fetchSemanticsNodes().isNotEmpty().let {
            assertTrue("the base hot water figure must still be visible", it)
        }

        val rule = compose.onNodeWithTag("brewers-rule").getUnclippedBoundsInRoot()
        assertTrue("the rule must keep a height at 200 %", rule.bottom > rule.top)
    }

    /** A library the test can move under the screen. */
    @Test
    fun editedRecipeResetsDoseWhileFavoriteChangeRetainsIt() {
        val pour = customRecipe(pour = true)
        library = FakeLibrary(listOf(pour))
        launch(id = pour.wire.id)
        compose.runOnIdle { viewModel.setDraft("40") }
        compose.waitUntil { ready().scaled.doseTenths == 400 }
        compose.runOnIdle { viewModel.toggleFavorite() }
        compose.waitUntil { ready().isFavorite }
        assertEquals(400, ready().scaled.doseTenths)
        library.replaceRecipe(customRecipe())
        compose.waitUntil { ready().revision == 2L }
        assertEquals(180, ready().scaled.doseTenths)
    }

    @Test
    fun failedDeleteKeepsRecipeAndReportsFailure() {
        val custom = customRecipe()
        library = FakeLibrary(listOf(custom), deleteError = android.database.sqlite.SQLiteDiskIOException())
        launch(id = custom.wire.id)
        compose.runOnIdle { viewModel.delete(ready().revision) { error("Unexpected navigation") } }
        compose.waitUntil { viewModel.notice.value == RecipeNotice.DELETE_FAILED }
        compose.onNodeWithText("Could not delete this recipe. Try again.").assertExists()
        assertEquals(custom.wire.id, ready().recipe.id)
    }

    @Test
    fun cancelledDeleteDoesNotReportFailureOrNavigate() {
        val custom = customRecipe()
        library = FakeLibrary(listOf(custom), deleteError = kotlinx.coroutines.CancellationException())
        launch(id = custom.wire.id)
        compose.runOnIdle { viewModel.delete(ready().revision) { error("Unexpected navigation") } }
        compose.waitForIdle()
        assertEquals(null, viewModel.notice.value)
        assertEquals(custom.wire.id, ready().recipe.id)
    }

    private class FakeLibrary(
        private var recipes: List<CustomRecipe> = emptyList(),
        private val unreadable: List<String> = emptyList(),
        private val deleteError: Exception? = null,
    ) : LibraryRepository {

        private var revision: Long = 0
        private val favoriteIds = mutableListOf<String>()
        private val snapshots = MutableStateFlow(snapshot())

        private fun snapshot() = LibrarySnapshot(revision, recipes, favoriteIds.toList(), unreadable)

        override fun observeLibrary(): Flow<LibrarySnapshot> = snapshots

        override suspend fun readLibrary(): Result<LibrarySnapshot> =
            if (unreadable.isEmpty()) ok(snapshots.value) else fail(emptyList())

        override suspend fun setFavorite(id: String, favorite: Boolean, expectedRevision: Long): Result<Long> {
            if (expectedRevision != revision) return fail(emptyList())
            if (favorite) favoriteIds += id else favoriteIds.remove(id)
            revision += 1
            snapshots.value = snapshot()
            return ok(revision)
        }

        override suspend fun upsertCustom(recipe: CustomRecipe, expectedRevision: Long): Result<Long> =
            fail(emptyList())

        fun replaceRecipe(recipe: CustomRecipe) {
            recipes = listOf(recipe)
            revision++
            snapshots.value = snapshot()
        }

        override suspend fun deleteCustom(id: String, expectedRevision: Long): Result<Long> {
            deleteError?.let { throw it }
            return fail(emptyList())
        }

        override suspend fun applyImport(preview: ImportPreview, expectedRevision: Long): Result<Long> =
            fail(emptyList())

        override suspend fun resetLibrary(expectedRevision: Long): Result<Long> = fail(emptyList())
    }
}
