package com.cuppa.coffee.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cuppa.coffee.R
import com.cuppa.coffee.ui.components.CanvasBackdrop
import com.cuppa.coffee.ui.components.CuppaIcon
import com.cuppa.coffee.ui.components.CuppaIcons
import com.cuppa.coffee.ui.components.GlassBackdropLayer
import com.cuppa.coffee.ui.components.Wordmark
import com.cuppa.coffee.ui.theme.CuppaShape
import com.cuppa.coffee.ui.theme.CuppaSpace
import com.cuppa.coffee.ui.theme.CuppaTheme
import com.cuppa.coffee.ui.theme.CuppaWidth
import com.cuppa.coffee.ui.theme.ProvideCuppaMetrics
import com.cuppa.coffee.ui.theme.cuppaWidthFor
import kotlin.math.roundToInt

/** The same destinations are available everywhere, in the one floating pill. */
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
 * device name; the navigation itself is the same floating glass pill at every
 * width, which is the one piece of chrome the reference keeps on top.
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

        // The canvas is the room the glass refracts; every screen sits on it.
        CanvasBackdrop(Modifier.matchParentSize())

        ProvideCuppaMetrics(width) {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = { WordmarkBar() },
                bottomBar = { PrimaryNavBar(currentRoute, onNavigate) },
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                ) {
                    content()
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
 * One destination in the pill, as the sample draws it: the current item is a
 * lighter glass oval with a white icon and a heavier label. Selection is never
 * colour alone (doc 01 §Color, Controls): the oval also carries a white rim and
 * the label gains weight, and [selectable] exposes the state to assistive
 * technology.
 */
@Composable
private fun NavItem(
    item: TopLevel,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CuppaTheme.colors

    Column(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(CuppaShape.chip)
            .then(
                if (selected) {
                    Modifier
                        .background(colors.recessed)
                        .border(1.dp, Color.White.copy(alpha = 0.40f), CuppaShape.chip)
                } else {
                    Modifier
                },
            )
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .testTag("primary-nav-item")
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        CuppaIcon(
            icon = item.icon,
            tint = if (selected) colors.ink else colors.mutedInk,
        )
        Text(
            text = stringResource(item.label),
            style = CuppaTheme.type.label.copy(
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) colors.ink else colors.mutedInk,
            maxLines = 1,
        )
    }
}

/**
 * The primary navigation: one floating glass pill at every width, centred and
 * inset from the screen edges. It sits in the Scaffold's bottom bar, so the
 * content slot reserves its height and no screen's last element hides under
 * it, and it pads for the navigation-bar inset itself. The pill is a
 * `navBar` capsule over the blurred canvas rather than a Material container,
 * so the rim, specular and fill stay under doc 01's control.
 */
@Composable
private fun PrimaryNavBar(currentRoute: String?, onNavigate: (String) -> Unit) {
    val colors = CuppaTheme.colors

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(vertical = CuppaSpace.s12),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier = Modifier
                // The sample's pill is ~76% of the screen, centred, not a
                // full-width bar: 44 units of inset at 360 wide gives 273.
                .fillMaxWidth(0.76f)
                .widthIn(max = 320.dp)
                .shadow(
                    elevation = 12.dp,
                    shape = CuppaShape.navBar,
                    clip = false,
                    ambientColor = colors.shadowInk,
                    spotColor = colors.shadowInk,
                )
                .testTag("primary-nav-bar"),
        ) {
            GlassBackdropLayer(Modifier.matchParentSize().clip(CuppaShape.navBar))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CuppaShape.navBar)
                    .background(colors.navPill)
                    .border(1.dp, colors.glassLine, CuppaShape.navBar)
                    .drawWithContent {
                        drawContent()
                        // The 1-unit top specular, inset so it stays inside
                        // the capsule's rounded ends.
                        val inset = size.height / 2f
                        val y = 0.5.dp.toPx()
                        drawLine(
                            color = colors.glassSpecTop,
                            start = Offset(inset, y),
                            end = Offset(size.width - inset, y),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TopLevel.entries.forEach { item ->
                    NavItem(
                        item = item,
                        selected = currentRoute == item.route,
                        onClick = { onNavigate(item.route) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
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
