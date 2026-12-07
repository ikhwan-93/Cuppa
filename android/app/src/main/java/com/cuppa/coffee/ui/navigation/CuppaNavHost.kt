package com.cuppa.coffee.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.cuppa.coffee.AppContainer
import com.cuppa.coffee.data.preferences.Settings
import com.cuppa.coffee.data.preferences.ThemeSetting
import com.cuppa.coffee.ui.components.Skeleton
import com.cuppa.coffee.ui.explorer.ExplorerScreen
import com.cuppa.coffee.ui.explorer.ExplorerViewModel
import com.cuppa.coffee.ui.recipe.RecipeRoute
import com.cuppa.coffee.ui.theme.CuppaTheme

/**
 * The three destination bodies. Keeping them as a value lets each screen plan
 * replace one branch without touching the navigation graph.
 */
data class CuppaDestinations(
    val explore: @Composable (onOpenRecipe: (String) -> Unit) -> Unit,
    val library: @Composable (onOpenRecipe: (String) -> Unit) -> Unit,
    val recipe: @Composable (id: String, onBack: () -> Unit) -> Unit,
)

/**
 * The destinations the app currently wires. Tasks 5 and 6 replace the library
 * and recipe branches; until then each one says what it is still waiting for
 * rather than showing an empty page.
 */
@Composable
fun cuppaDestinations(container: AppContainer): CuppaDestinations = CuppaDestinations(
    explore = { onOpenRecipe -> ExplorerRoute(container, onOpenRecipe) },
    library = { _ -> Skeleton(text = "My recipes — not wired yet") },
    recipe = { id, onBack -> RecipeRoute(container, id, onBack) },
)

@Composable
private fun ExplorerRoute(container: AppContainer, onOpenRecipe: (String) -> Unit) {
    val viewModel: ExplorerViewModel = viewModel(factory = container.viewModelFactory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()

    ExplorerScreen(
        state = state,
        filters = filters,
        onCategory = viewModel::setCategory,
        onTemperature = viewModel::setTemperature,
        onFavoritesOnly = viewModel::setFavoritesOnly,
        onClearFilters = viewModel::clearFilters,
        onOpenRecipe = onOpenRecipe,
        onToggleFavorite = viewModel::toggleFavorite,
        notice = notice,
    )
}

/**
 * The navigation graph. Doc 04 passes only the id across a route and validates
 * it before any lookup, so a malformed id renders the not-found state instead
 * of reaching a repository.
 */
@Composable
fun CuppaNavHost(
    navController: NavHostController,
    destinations: CuppaDestinations,
    modifier: Modifier = Modifier,
) {
    val openRecipe: (String) -> Unit = { id -> navController.navigate(Routes.recipe(id)) }
    val goBack: () -> Unit = { navController.popBackStack() }

    NavHost(
        navController = navController,
        startDestination = Routes.EXPLORE,
        modifier = modifier,
    ) {
        composable(Routes.EXPLORE) {
            destinations.explore(openRecipe)
        }

        composable(Routes.LIBRARY) {
            destinations.library(openRecipe)
        }

        composable(
            route = Routes.RECIPE,
            arguments = listOf(navArgument(Routes.RECIPE_ID) { type = NavType.StringType }),
        ) { entry ->
            val id = entry.arguments?.getString(Routes.RECIPE_ID).orEmpty()
            if (Routes.isValidId(id)) {
                destinations.recipe(id, goBack)
            } else {
                NotFoundScreen(onBack = goBack)
            }
        }
    }
}

/**
 * The whole app: the theme from the persisted setting, the shell, and the
 * graph. The system bars follow the resolved scheme, as doc 04 requires.
 */
@Composable
fun CuppaApp(
    container: AppContainer,
    navController: NavHostController = rememberNavController(),
    destinations: CuppaDestinations = cuppaDestinations(container),
) {
    val settings by container.settings.settings.collectAsStateWithLifecycle(
        initialValue = Settings(ThemeSetting.SYSTEM, sound = true, haptics = true, backgroundCues = false),
    )
    val dark = when (settings.theme) {
        ThemeSetting.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
        ThemeSetting.LIGHT -> false
        ThemeSetting.DARK -> true
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? ComponentActivity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    CuppaTheme(darkTheme = dark) {
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route

        Shell(
            currentRoute = currentRoute,
            onNavigate = { route ->
                navController.navigate(route) {
                    popUpTo(Routes.EXPLORE) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            },
        ) {
            CuppaNavHost(navController = navController, destinations = destinations)
        }
    }
}
