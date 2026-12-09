package com.cuppa.coffee.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.model.CustomRecipe
import com.cuppa.coffee.core.model.toDomain
import com.cuppa.coffee.MainActivity
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.runBlocking
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cuppa.coffee.AppContainer
import com.cuppa.coffee.CuppaApplication
import com.cuppa.coffee.data.room.CuppaDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runners.model.Statement

/**
 * The shell and the routes. Doc 01 chooses the navigation shape from the
 * available width, never the device name, so both shapes are exercised here at
 * two explicit widths inside a constrained container.
 */
@RunWith(AndroidJUnit4::class)
class ShellTest {

    private val compose = createAndroidComposeRule<ComponentActivity>()

    /**
     * Closes the test's database only after the compose rule has torn the
     * activity down. A plain `@After` runs while the composition is still
     * mounted, so a `LibraryDao.observeRecipes` collector that Room had already
     * dispatched could reach a closed connection pool on its query executor,
     * and the next test would be handed the error.
     */
    private val closeDatabase = object : TestRule {
        override fun apply(base: Statement, description: Description): Statement =
            object : Statement() {
                override fun evaluate() {
                    try {
                        base.evaluate()
                    } finally {
                        if (::database.isInitialized) database.close()
                    }
                }
            }
    }

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(closeDatabase).around(compose)

    private lateinit var database: CuppaDatabase
    private lateinit var container: AppContainer
    private var navController: NavHostController? = null
    private val requests = Channel<Unit>(Channel.CONFLATED)
    private val brewRequests = requests.receiveAsFlow()

    @Before
    fun open() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        // The process already holds one SettingsStore and one SessionStore on
        // their real files, and DataStore refuses a second live instance, so the
        // test container reuses them and only swaps in an in-memory database.
        val application = ApplicationProvider.getApplicationContext<CuppaApplication>()
        database = CuppaDatabase.inMemory(context)
        container = AppContainer(
            context = context,
            database = database,
            settings = application.container.settings,
            session = application.container.session,
        )
    }

    private fun launch(widthDp: Int, thenNavigateTo: String? = null) {
        compose.setContent {
            val controller = rememberNavController()
            navController = controller
            // A horizontally scrollable row gives the shell an unbounded width,
            // so the test can ask for a width the screen does not have while the
            // content still starts at the leading edge.
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                Box(Modifier.requiredWidth(widthDp.dp)) {
                    CuppaApp(container = container, navController = controller, brewRequests = brewRequests)
                }
            }
        }
        compose.waitForIdle()
        if (thenNavigateTo != null) {
            compose.runOnUiThread { navController!!.navigate(thenNavigateTo) }
            compose.waitForIdle()
        }
    }

    private fun currentRoute(): String? = navController?.currentBackStackEntry?.destination?.route

    private fun waitForText(text: String) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun enter(label: String, value: String) {
        compose.onNode(hasText(label) and hasSetTextAction()).performScrollTo().performTextReplacement(value)
    }

    private fun startRecipe() {
        launch(widthDp = 400)
        compose.onNodeWithText("My recipes").performClick()
        waitForText("Add recipe")
        compose.onNodeWithText("Add recipe").performClick()
        waitForText("Title")
    }

    @Test
    fun createSaveReopenAndConfirmDeletionThroughRoom() {
        startRecipe()
        val title = "Saturday espresso"
        enter("Title", title)
        enter("Summary", "A balanced morning shot.")
        enter("Coffee dose (g)", "18")
        compose.onNodeWithText("Espresso").performScrollTo().performClick()
        enter("Yield grams", "36")
        enter("Preparation 1", "Grind and tamp the coffee.")
        enter("Assembly 1", "Pull the shot into the cup.")
        compose.onNodeWithText("Save and open").performClick()
        waitForText("Edit recipe")
        val record = runBlocking { (container.library.readLibrary() as Result.Ok).value.recipes.single().wire }
        assertEquals(title, record.title)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        waitForText("Add recipe")
        compose.onNodeWithText(title).performClick()
        waitForText("Delete recipe")
        compose.onNodeWithText("Delete recipe").performScrollTo().performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(1, runBlocking { (container.library.readLibrary() as Result.Ok).value.recipes.size })
        compose.onNodeWithText("Delete recipe").performClick()
        compose.onNodeWithText("Delete").performClick()
        waitForText("No custom recipes yet")
        assertTrue(runBlocking { (container.library.readLibrary() as Result.Ok).value.recipes.isEmpty() })
    }

    @Test
    fun leavingADirtyEditorRequiresExplicitDiscard() {
        startRecipe()
        enter("Title", "Unsaved shot")
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Keep editing").performClick()
        compose.onNodeWithText("Unsaved shot").assertExists()
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Discard").performClick()
        compose.waitForIdle()
        assertEquals(Routes.SETTINGS, currentRoute())
        assertTrue(runBlocking { (container.library.readLibrary() as Result.Ok).value.recipes.isEmpty() })
    }

    @Test
    fun notificationRequestGuardsCompactDraft() = verifyBrewRequestGuard(400)

    @Test
    fun notificationRequestGuardsExpandedDraft() = verifyBrewRequestGuard(1000)

    private fun verifyBrewRequestGuard(width: Int) {
        launch(width, Routes.newRecipe())
        waitForText("Title")
        enter("Title", "Unsaved shot")
        // Match MainActivity.onNewIntent: deliver on main after the edit has composed.
        compose.runOnIdle { requests.trySend(Unit) }
        waitForText("Keep editing")
        compose.onNodeWithText("Keep editing").performClick()
        compose.onNodeWithText("Unsaved shot").assertExists()
        compose.runOnIdle { requests.trySend(Unit) }
        waitForText("Discard")
        compose.onNodeWithText("Discard").performClick()
        compose.waitForIdle()
        assertEquals("brew", currentRoute())
        compose.runOnIdle { assertEquals(Routes.EXPLORE, navController!!.previousBackStackEntry?.destination?.route) }
    }

    @Test
    fun deletingOriginalKeepsFrozenFinishedBrewUntilStartOver() {
        val stamp = "2026-01-01T00:00:00.000Z"
        val original = runBlocking { (container.catalog.catalog() as Result.Ok).value.recipes.first() }.copy(
            id = "custom-00000000-0000-4000-8000-000000000001", createdAt = stamp, updatedAt = stamp, provenance = null,
        )
        val revision = runBlocking { (container.library.upsertCustom(CustomRecipe(original), 0) as Result.Ok).value }
        launch(400, "brew")
        container.brew.prepare(original.toDomain(), 150)
        waitForText("Start")
        compose.onNodeWithText("Start").performScrollTo().performClick()
        compose.onNodeWithText("Pause").performScrollTo().performClick()
        val finish = if (original.method.shotTargetSeconds != null) "Stop shot" else "Finish brew"
        compose.onNodeWithText(finish).performScrollTo().performClick()
        waitForText("Back to recipe")
        assertTrue(runBlocking { container.library.deleteCustom(original.id, revision) } is Result.Ok)
        compose.waitUntil(10000) { compose.onAllNodesWithText("Back to recipe").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText(original.title).assertExists()
        compose.onNodeWithText("Start over").performScrollTo().performClick()
        waitForText("Start")
    }

    /**
     * Doc 01 makes the primary navigation one floating glass pill at every
     * width, so a compact window and an expanded one get the same bar. The
     * bar floats clear of the window bottom and exactly one destination is
     * selected.
     */
    private fun assertOneFloatingPillAt(widthDp: Int) {
        launch(widthDp = widthDp)

        compose.onNodeWithText("Explore").assertIsDisplayed()
        compose.onNodeWithText("My recipes").assertIsDisplayed()
        compose.onNodeWithTag("primary-nav-bar").assertExists()
        compose.onNodeWithTag("primary-nav-rail").assertDoesNotExist()
        compose.onAllNodesWithTag("primary-nav-item").assertCountEquals(3)
        compose.onAllNodes(hasTestTag("primary-nav-item") and isSelected()).assertCountEquals(1)

        val bar = compose.onNodeWithTag("primary-nav-bar").getUnclippedBoundsInRoot()
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        assertTrue("the pill must have width, was $bar", bar.right > bar.left)
        assertTrue("the pill must have height, was $bar", bar.bottom > bar.top)

        // The pill must clear the system navigation-bar inset and still float
        // just above it, never glued to the window edge.
        val activity = compose.activity
        val density = activity.resources.displayMetrics.density
        val navBottomPx = androidx.core.view.ViewCompat.getRootWindowInsets(activity.window.decorView)
            ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
        val navBottomDp = (navBottomPx / density).dp
        val gap = root.bottom - bar.bottom
        assertTrue("the pill must clear the navigation-bar inset ($navBottomDp), gap was $gap", gap >= navBottomDp)
        assertTrue(
            "the pill must float within 24dp above the inset (gap $gap, inset $navBottomDp)",
            gap <= navBottomDp + 24.dp,
        )
    }

    @Test
    fun atCompactWidthThePrimaryNavigationIsAFloatingPill() {
        assertOneFloatingPillAt(widthDp = 400)
    }

    @Test
    fun atExpandedWidthThePrimaryNavigationIsStillAFloatingPill() {
        assertOneFloatingPillAt(widthDp = 1100)
    }

    @Test
    fun theHeaderAlwaysShowsTheWordmark() {
        launch(widthDp = 400)
        compose.onNodeWithText("Cuppa").assertIsDisplayed()
    }

    /**
     * Unless the manifest names a NoActionBar theme, the activity runs under
     * the platform default, which has a window ActionBar. That bar shrinks
     * the Compose viewport and the Scaffold's safe insets then stop matching
     * the real top edge, so content draws under the wordmark. Launch the
     * real activity, not the test's ComponentActivity, so its manifest
     * theme is what is checked.
     */
    @Test
    fun theRealActivityHasNoSystemActionBarAboveTheWordmark() {
        val scenario = androidx.test.core.app.ActivityScenario.launch(MainActivity::class.java)
        try {
            var activity: MainActivity? = null
            scenario.onActivity { activity = it }
            assertNull("MainActivity must not run under a theme with a window ActionBar", activity!!.actionBar)
        } finally {
            scenario.close()
        }
    }

    /**
     * The app has one appearance. The window itself must be dark and start on
     * the navy canvas, not the platform's light background, or the cold-start
     * splash flashes white before Compose draws.
     */
    @Test
    fun theWindowThemeIsDarkAndStartsOnTheNavyCanvas() {
        val scenario = androidx.test.core.app.ActivityScenario.launch(MainActivity::class.java)
        try {
            scenario.onActivity { activity ->
                val background = android.util.TypedValue()
                assertTrue(
                    "Theme.Cuppa must set a windowBackground",
                    activity.theme.resolveAttribute(android.R.attr.windowBackground, background, true),
                )
                assertEquals(
                    "the window must start on the navy canvas",
                    0xFF0B1538.toInt(),
                    androidx.core.content.ContextCompat.getColor(activity, background.resourceId),
                )

                val light = android.util.TypedValue()
                activity.theme.resolveAttribute(android.R.attr.isLightTheme, light, true)
                assertEquals("Theme.Cuppa must not be a light theme", 0, light.data)
            }
        } finally {
            scenario.close()
        }
    }

    /**
     * The way back to a running brew, and every screen's first content,
     * must sit clear of the wordmark.
     */
    @Test
    fun contentSitsClearOfTheWordmark() {
        launch(widthDp = 400, thenNavigateTo = Routes.recipe("hoffmann-ultimate-v60"))
        waitForText("Start guided brew")
        compose.onNodeWithText("Start guided brew").performScrollTo().performClick()
        waitForText("Start")
        compose.onNodeWithText("Start").performScrollTo().performClick()
        waitForText("Pause")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        val bottom = compose.onNodeWithText("Cuppa").getUnclippedBoundsInRoot().bottom
        val link = compose.onNodeWithText("Return to brew").getUnclippedBoundsInRoot()
        assertTrue("the brew link must start at or below the wordmark's bottom ($bottom), was ${link.top}", link.top >= bottom)
        val title = compose.onNodeWithText("Hoffmann Ultimate V60").getUnclippedBoundsInRoot()
        assertTrue("content must start at or below the wordmark's bottom ($bottom), was ${title.top}", title.top >= bottom)
    }

    /** The whole featured plate opens the recipe, not only its title. */
    @Test
    fun tappingAnywhereOnTheFeaturedPlateOpensTheRecipe() {
        launch(widthDp = 400)
        assertEquals(Routes.EXPLORE, currentRoute())

        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("featured-spread").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("featured-spread").performClick()
        waitForText("Start guided brew")

        assertEquals(Routes.RECIPE, currentRoute())
    }

    /** The whole grid card opens the recipe, and the heart inside it still only toggles. */
    @Test
    fun tappingAnywhereOnAGridCardOpensTheRecipeWithoutTogglingTheHeart() {
        launch(widthDp = 400)
        assertEquals(Routes.EXPLORE, currentRoute())

        // The first grid card's summary text: a spot that is not the title and not the heart.
        waitForText("A large cone brew with a swirl and continuous main pour.")
        compose.onNodeWithText("A large cone brew with a swirl and continuous main pour.").performScrollTo().performClick()
        waitForText("Start guided brew")

        assertEquals(Routes.RECIPE, currentRoute())
        val library = runBlocking { container.library.readLibrary() }
        assertTrue("opening a card must not favourite it", (library as Result.Ok).value.favoriteIds.isEmpty())
    }

    /**
     * The Scaffold hands insets to its content slot but not to a custom top
     * bar, so the wordmark has to pad for the status bar itself. Measured
     * against the window's real status-bar inset, not a constant.
     */
    @Test
    fun theWordmarkClearsTheStatusBar() {
        launch(widthDp = 400)
        val activity = compose.activity
        compose.runOnUiThread { androidx.core.view.WindowCompat.setDecorFitsSystemWindows(activity.window, false) }
        compose.waitForIdle()
        val statusBarBottomPx = androidx.core.view.ViewCompat.getRootWindowInsets(activity.window.decorView)
            ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars())?.top ?: 0
        val statusBarBottomDp = (statusBarBottomPx / activity.resources.displayMetrics.density).dp
        val top = compose.onNodeWithText("Cuppa").getUnclippedBoundsInRoot().top
        assertTrue(
            "the wordmark must start at or below the status bar ($statusBarBottomDp), was $top",
            top >= statusBarBottomDp,
        )
    }

    @Test
    fun tappingMyRecipesNavigatesToTheLibraryRoute() {
        launch(widthDp = 400)
        assertEquals(Routes.EXPLORE, currentRoute())

        compose.onNodeWithText("My recipes").performClick()
        compose.waitForIdle()

        assertEquals(Routes.LIBRARY, currentRoute())
    }

    @Test
    fun systemBackFromARecipeReturnsToExplore() {
        launch(widthDp = 400, thenNavigateTo = Routes.recipe("hoffmann-ultimate-v60"))
        assertEquals(Routes.RECIPE, currentRoute())

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        assertEquals(Routes.EXPLORE, currentRoute())
    }

    /** A route id that cannot name a recipe must show copy, never crash. */
    @Test
    fun aMalformedRouteIdShowsTheNotFoundCopy() {
        launch(widthDp = 400, thenNavigateTo = "recipe/%zz")

        compose.onNodeWithText("Recipe not found").assertIsDisplayed()
        compose.onNodeWithText("Back to Explore").assertIsDisplayed()
    }
}
