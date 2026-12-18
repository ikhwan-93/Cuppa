package com.cuppa.coffee.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import com.cuppa.coffee.ui.editor.EditorRoute
import com.cuppa.coffee.ui.settings.SettingsRoute
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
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
import com.cuppa.coffee.R
import com.cuppa.coffee.core.model.RecipeWire
import com.cuppa.coffee.core.model.toDomain
import com.cuppa.coffee.core.model.toTenths
import com.cuppa.coffee.data.preferences.Settings
import com.cuppa.coffee.ui.explorer.ExplorerScreen
import com.cuppa.coffee.ui.explorer.ExplorerViewModel
import com.cuppa.coffee.ui.library.LibraryRoute
import com.cuppa.coffee.ui.recipe.RecipeRoute
import com.cuppa.coffee.ui.theme.CUPPA_IS_DARK
import com.cuppa.coffee.ui.theme.CuppaTheme

@Composable
private fun ExplorerRoute(
    container: AppContainer,
    onOpenRecipe: (String) -> Unit,
    onSettings: () -> Unit,
    onStartBrew: (RecipeWire) -> Unit,
) {
    val viewModel: ExplorerViewModel = viewModel(factory = container.viewModelFactory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()

    ExplorerScreen(
        state = state,
        filters = filters,
        onSettings = onSettings,
        onCategory = viewModel::setCategory,
        onTemperature = viewModel::setTemperature,
        onFavoritesOnly = viewModel::setFavoritesOnly,
        onClearFilters = viewModel::clearFilters,
        onOpenRecipe = onOpenRecipe,
        onToggleFavorite = viewModel::toggleFavorite,
        notice = notice,
        onStartBrew = onStartBrew,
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
    container: AppContainer,
    modifier: Modifier = Modifier,
) {
    val openRecipe: (String) -> Unit = { id -> navController.navigate(Routes.recipe(id)) }
    val goBack: () -> Unit = { navController.popBackStack() }
    /** The featured card's start action prepares the recipe at its own dose. */
    val startBrew: (RecipeWire) -> Unit = { recipe ->
        container.brew.prepare(recipe.toDomain(), toTenths(recipe.doseGrams))
        navController.navigate("brew") { launchSingleTop = true }
    }

    val openSettings: () -> Unit = { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } }
    val saved: (String) -> Unit = { id ->
        navController.popBackStack()
        if (navController.currentBackStackEntry?.arguments?.getString(Routes.RECIPE_ID) != id) openRecipe(id)
    }

    NavHost(
        navController = navController,
        startDestination = Routes.EXPLORE,
        modifier = modifier,
    ) {
        composable(Routes.EXPLORE) {
            ExplorerRoute(container, openRecipe, openSettings, startBrew)
        }

        composable(Routes.LIBRARY) {
            LibraryRoute(container, openRecipe, { navController.navigate(Routes.newRecipe()) }, openSettings)
        }

        composable("brew") { com.cuppa.coffee.ui.brew.BrewScreen(container, openRecipe) }
        composable(Routes.SETTINGS) { SettingsRoute(container) }
        composable(Routes.NEW, arguments = listOf(navArgument("slug") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
            val from = entry.arguments?.getString("slug")
            if (from == null || Routes.isValidId(from)) EditorRoute(container, null, from, saved, goBack)
            else NotFoundScreen(goBack)
        }
        composable(Routes.EDIT, arguments = listOf(navArgument(Routes.RECIPE_ID) { type = NavType.StringType })) { entry ->
            val id = entry.arguments?.getString(Routes.RECIPE_ID).orEmpty()
            if (Routes.isValidId(id)) EditorRoute(container, id, null, saved, goBack)
            else NotFoundScreen(goBack)
        }

        composable(
            route = Routes.RECIPE,
            arguments = listOf(navArgument(Routes.RECIPE_ID) { type = NavType.StringType }),
        ) { entry ->
            val id = entry.arguments?.getString(Routes.RECIPE_ID).orEmpty()
            if (Routes.isValidId(id)) {
                RecipeRoute(container, id, goBack, { navController.navigate(Routes.edit(id)) },
                    { navController.navigate(Routes.newRecipe(id)) }, openSettings, { navController.navigate("brew") { launchSingleTop = true } })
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
    brewRequests: Flow<Unit> = emptyFlow(),
) {
    val settings by container.settings.settings.collectAsStateWithLifecycle(
        initialValue = Settings(sound = true, haptics = true, backgroundCues = false),
    )
    val dark = CUPPA_IS_DARK

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? ComponentActivity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    CuppaTheme {
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route

        var pendingRoute by rememberSaveable { mutableStateOf<String?>(null) }
        fun navigate(route: String, discardEditor: Boolean = false) {
            val leaving = navController.currentDestination?.id
            navController.navigate(route) {
                if (route != "brew") popUpTo(Routes.EXPLORE) { inclusive = false }
                else if (discardEditor && leaving != null) popUpTo(leaving) { inclusive = true }
                launchSingleTop = true
            }
        }
        fun requestRoute(route: String) {
            if (navController.currentBackStackEntry?.savedStateHandle?.get<Boolean>(Routes.EDITOR_DIRTY) == true) pendingRoute = route
            else navigate(route)
        }
        LaunchedEffect(navController, brewRequests) { brewRequests.collect { requestRoute("brew") } }
        pendingRoute?.let { target ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { pendingRoute = null },
                title = { androidx.compose.material3.Text(stringResource(R.string.editor_discard)) },
                text = { androidx.compose.material3.Text(stringResource(R.string.nav_discard_body)) },
                confirmButton = { com.cuppa.coffee.ui.components.CuppaButton(stringResource(R.string.editor_discard_action), { pendingRoute = null; navigate(target, discardEditor = true) }) },
                dismissButton = { com.cuppa.coffee.ui.components.CuppaButton(stringResource(R.string.editor_keep_editing), { pendingRoute = null }) },
            )
        }
        Shell(currentRoute = currentRoute, onNavigate = ::requestRoute) {
            androidx.compose.foundation.layout.Column {
                val brew by container.brew.state.collectAsStateWithLifecycle()
                if (brew.active && currentRoute != "brew") com.cuppa.coffee.ui.components.CuppaButton(stringResource(R.string.return_to_brew), { requestRoute("brew") })
                CuppaNavHost(navController = navController, container = container)
            }
        }
    }
}
