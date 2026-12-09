package com.cuppa.coffee.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cuppa.coffee.R
import com.cuppa.coffee.ui.components.CanvasBackdrop
import com.cuppa.coffee.ui.components.CuppaIcon
import com.cuppa.coffee.ui.components.CuppaIcons
import com.cuppa.coffee.ui.components.Wordmark
import com.cuppa.coffee.ui.theme.CuppaShape
import com.cuppa.coffee.ui.theme.CuppaTheme
import com.cuppa.coffee.ui.theme.CuppaWidth
import com.cuppa.coffee.ui.theme.ProvideCuppaMetrics
import com.cuppa.coffee.ui.theme.cuppaWidthFor
import kotlin.math.roundToInt

/** The same destinations are available in the bottom bar and the rail. */
private enum class TopLevel(
    val route: String,
    @StringRes val label: Int,
    val icon: ImageVector,
) {
    EXPLORE(Routes.EXPLORE, R.string.nav_explore, CuppaIcons.Compass),
    LIBRARY(Routes.LIBRARY, R.string.nav_library, CuppaIcons.BookOpen),
    SETTINGS(Routes.SETTINGS, R.string.nav_settings, CuppaIcons.Sliders),
}

/**
 * The app shell: the wordmark header and the primary navigation, over a canvas
 * backdrop. Doc 01 chooses the layout from the **available width**, never the
 * device name, and doc 04 puts the rail at 960 and above.
 *
 * The brewer's rule is deliberately not rendered here: it belongs to content,
 * below a recipe title or beside the live target heading.
 */
@Composable
fun Shell(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val width = cuppaWidthFor(maxWidth.value.roundToInt())
        val useRail = width == CuppaWidth.EXPANDED

        // The canvas is the room the glass refracts; every screen sits on it.
        CanvasBackdrop(Modifier.matchParentSize())

        ProvideCuppaMetrics(width) {
            val colors = CuppaTheme.colors

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = { WordmarkBar() },
                bottomBar = {
                    if (!useRail) PrimaryNavBar(currentRoute, onNavigate)
                },
            ) { padding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                ) {
                    if (useRail) PrimaryNavRail(currentRoute, onNavigate)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        content()
                    }
                }
            }
        }
    }
}

@Composable
private fun WordmarkBar() {
    val spacing = CuppaTheme.spacing

    Row(
        modifier = Modifier
            .fillMaxWidth()
            // The reference's top band is bare canvas, so the header has no
            // slab of its own; the wordmark sits straight on the gradient.
            // The Scaffold hands insets to the content slot but not to a
            // custom top bar, so the wordmark pads for the status bar
            // itself; otherwise it draws under the clock in edge-to-edge.
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = spacing.margin, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Wordmark()
    }
}

/**
 * Doc 01 forbids pills, so the selected destination does not use Material's
 * pill indicator: it gets the `selected` fill and an `accentInk` outline, and
 * the icon tint and label weight change with it.
 */
@Composable
private fun NavIcon(item: TopLevel, selected: Boolean) {
    val colors = CuppaTheme.colors

    Box(
        modifier = Modifier
            .then(
                if (selected) {
                    Modifier
                        .background(colors.selected, CuppaShape.control)
                        .border(1.dp, colors.accentInk, CuppaShape.control)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 12.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        CuppaIcon(
            icon = item.icon,
            tint = if (selected) colors.accentInk else colors.secondaryInk,
        )
    }
}

@Composable
private fun NavLabel(item: TopLevel, selected: Boolean) {
    val colors = CuppaTheme.colors
    val type = CuppaTheme.type

    Text(
        text = stringResource(item.label),
        style = if (selected) type.control else type.meta,
        color = if (selected) colors.ink else colors.secondaryInk,
    )
}

@Composable
private fun PrimaryNavBar(currentRoute: String?, onNavigate: (String) -> Unit) {
    val colors = CuppaTheme.colors

    NavigationBar(
        modifier = Modifier.testTag("primary-nav-bar"),
        containerColor = colors.surface,
        contentColor = colors.ink,
        tonalElevation = 0.dp,
    ) {
        TopLevel.entries.forEach { item ->
            val selected = currentRoute == item.route
            NavigationBarItem(
                selected = selected,
                onClick = { onNavigate(item.route) },
                icon = { NavIcon(item, selected) },
                label = { NavLabel(item, selected) },
                alwaysShowLabel = true,
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.accentInk,
                    unselectedIconColor = colors.secondaryInk,
                    selectedTextColor = colors.ink,
                    unselectedTextColor = colors.secondaryInk,
                    indicatorColor = Color.Transparent,
                ),
            )
        }
    }
}

@Composable
private fun PrimaryNavRail(currentRoute: String?, onNavigate: (String) -> Unit) {
    val colors = CuppaTheme.colors

    NavigationRail(
        modifier = Modifier.testTag("primary-nav-rail"),
        containerColor = colors.surface,
        contentColor = colors.ink,
    ) {
        TopLevel.entries.forEach { item ->
            val selected = currentRoute == item.route
            NavigationRailItem(
                selected = selected,
                onClick = { onNavigate(item.route) },
                icon = { NavIcon(item, selected) },
                label = { NavLabel(item, selected) },
                alwaysShowLabel = true,
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = colors.accentInk,
                    unselectedIconColor = colors.secondaryInk,
                    selectedTextColor = colors.ink,
                    unselectedTextColor = colors.secondaryInk,
                    indicatorColor = Color.Transparent,
                ),
            )
        }
    }
}

/** The explicit not-found state, for an id that names nothing. */
@Composable
fun NotFoundScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = CuppaTheme.colors
    val spacing = CuppaTheme.spacing

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(spacing.margin),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(
            spacing.contentGap,
            Alignment.CenterVertically,
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.recipe_not_found),
            style = CuppaTheme.type.section,
            color = colors.ink,
        )
        com.cuppa.coffee.ui.components.CuppaButton(
            text = stringResource(R.string.recipe_back_to_explore),
            onClick = onBack,
            variant = com.cuppa.coffee.ui.components.CuppaButtonVariant.NEUTRAL,
        )
    }
}
