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
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cuppa.coffee.AppContainer
import com.cuppa.coffee.CuppaApplication
import com.cuppa.coffee.data.room.CuppaDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The shell and the routes. Doc 01 chooses the navigation shape from the
 * available width, never the device name, so both shapes are exercised here at
 * two explicit widths inside a constrained container.
 */
@RunWith(AndroidJUnit4::class)
class ShellTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var database: CuppaDatabase
    private lateinit var container: AppContainer
    private var navController: NavHostController? = null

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

    @After
    fun close() {
        database.close()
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
                    CuppaApp(container = container, navController = controller)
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

    @Test
    fun atCompactWidthThePrimaryNavigationIsABottomBar() {
        launch(widthDp = 400)

        compose.onNodeWithText("Explore").assertIsDisplayed()
        compose.onNodeWithText("My recipes").assertIsDisplayed()
        compose.onNodeWithTag("primary-nav-bar").assertExists()
        compose.onNodeWithTag("primary-nav-rail").assertDoesNotExist()
    }

    /**
     * Doc 04 puts the rail at 960 and above, so a medium-width window keeps the
     * bottom bar even though doc 01 gives it the two-column grid.
     */
    @Test
    fun atMediumWidthThePrimaryNavigationIsStillABottomBar() {
        launch(widthDp = 700)

        compose.onNodeWithTag("primary-nav-bar").assertExists()
        compose.onNodeWithTag("primary-nav-rail").assertDoesNotExist()
    }

    @Test
    fun atExpandedWidthThePrimaryNavigationIsARail() {
        launch(widthDp = 1000)

        compose.onNodeWithTag("primary-nav-bar").assertDoesNotExist()
        compose.onNodeWithText("Explore").assertIsDisplayed()
        compose.onNodeWithText("My recipes").assertIsDisplayed()

        val rail = compose.onNodeWithTag("primary-nav-rail").getUnclippedBoundsInRoot()
        assertEquals("the rail must start at the shell's leading edge", 0.dp, rail.left)
        assertTrue("the rail must have width, was $rail", rail.right > rail.left)
    }

    @Test
    fun theHeaderAlwaysShowsTheWordmark() {
        launch(widthDp = 400)
        compose.onNodeWithText("Cuppa").assertIsDisplayed()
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
