package com.cuppa.coffee.ui.explorer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cuppa.coffee.R
import com.cuppa.coffee.core.model.RecipeWire
import com.cuppa.coffee.ui.components.BrewerIllustration
import com.cuppa.coffee.ui.components.CuppaIcon
import com.cuppa.coffee.ui.components.CuppaIcons
import com.cuppa.coffee.ui.components.FavoriteToggle
import com.cuppa.coffee.ui.components.GlassBackdropLayer
import com.cuppa.coffee.ui.theme.CuppaShape
import com.cuppa.coffee.ui.theme.CuppaSpace
import com.cuppa.coffee.ui.theme.CuppaTarget
import com.cuppa.coffee.ui.theme.CuppaTheme

/**
 * The sample's featured card: title and chip at the top left, the brewer art
 * floating right, four figures divided by hairlines, then the ratio line and
 * the start action.
 *
 * The plate stays the strongest glass face (`raised`), with the blurred canvas
 * behind it and the `glassLine` rim. A tap anywhere opens the recipe; the
 * favourite and start controls are separate hit areas.
 */
@Composable
fun FeaturedSpread(
    recipe: RecipeWire,
    isFavorite: Boolean,
    favoriteEnabled: Boolean,
    onOpen: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CuppaTheme.colors
    val type = CuppaTheme.type
    val spacing = CuppaTheme.spacing
    val facts = recipeFacts(recipe)
    val lead = CuppaTheme.elevations.e2.firstOrNull()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .testTag("featured-spread")
            .clickable(onClick = { onOpen(recipe.id) })
            .then(
                if (lead != null) {
                    Modifier.shadow(
                        elevation = lead.blur,
                        shape = CuppaShape.featured,
                        clip = false,
                        ambientColor = colors.shadowInk,
                        spotColor = colors.shadowInk,
                    )
                } else {
                    Modifier
                },
            )
            .clip(CuppaShape.featured),
    ) {
        GlassBackdropLayer(Modifier.matchParentSize())

        // The fill, rim and specular sit above the blurred canvas so the glass
        // reads as one material; content is drawn above both.
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(colors.raised)
                .border(1.dp, colors.glassLine, CuppaShape.featured)
                .drawWithContent {
                    drawContent()
                    // The 1-unit top specular, inset so it stays inside the corners.
                    val inset = 24.dp.toPx()
                    val y = 0.5.dp.toPx()
                    drawLine(
                        color = colors.glassSpecTop,
                        start = Offset(inset, y),
                        end = Offset(size.width - inset, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                },
        )

        Column(modifier = Modifier.padding(spacing.cardPadding)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(CuppaSpace.s8),
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = recipe.title,
                        style = type.recipeTitle,
                        color = colors.ink,
                    )

                    if (facts.chip.isNotEmpty()) {
                        Text(
                            text = facts.chip,
                            style = type.meta,
                            color = colors.secondaryInk,
                            modifier = Modifier
                                .clip(CuppaShape.chip)
                                .border(1.dp, colors.controlLine, CuppaShape.chip)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                // The sample's brewer art is about a quarter of the card's
                // width, not a full-width column.
                BrewerIllustration(
                    Modifier
                        .width(96.dp)
                        .offset(y = (-4).dp),
                )
            }

            Figures(facts = facts, modifier = Modifier.padding(top = 14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(CuppaSpace.s8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = facts.summaryLine,
                    style = type.meta,
                    color = colors.secondaryInk,
                    modifier = Modifier.weight(1f),
                )
                FavoriteToggle(
                    title = recipe.title,
                    isFavorite = isFavorite,
                    enabled = favoriteEnabled,
                    onToggle = { onToggleFavorite(recipe.id) },
                )
                StartBrew(onStart)
            }
        }
    }
}

/** Four figures divided by hairlines, exactly as the sample sets them. */
@Composable
private fun Figures(facts: RecipeFacts, modifier: Modifier = Modifier) {
    val colors = CuppaTheme.colors
    val type = CuppaTheme.type
    val figures = featuredFigures(facts)

    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        figures.forEachIndexed { index, (value, label) ->
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(CuppaSpace.hairline),
            ) {
                Text(text = value, style = type.figureSm, color = colors.ink)
                Text(text = label, style = type.label, color = colors.mutedInk)
            }
            if (index < figures.lastIndex) {
                Box(
                    Modifier
                        .padding(horizontal = 2.dp)
                        .width(1.dp)
                        .height(40.dp)
                        .background(colors.hairline),
                )
            }
        }
    }
}

/** The featured card's tinted glass capsule, not the solid accent button. */
@Composable
private fun StartBrew(onStart: () -> Unit) {
    val colors = CuppaTheme.colors
    val type = CuppaTheme.type

    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = CuppaTarget.min)
            .clip(CuppaShape.chip)
            .background(colors.accentFill.copy(alpha = 0.30f))
            .border(1.dp, Color.White.copy(alpha = 0.28f), CuppaShape.chip)
            .clickable(onClick = onStart)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(CuppaSpace.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CuppaIcon(
            icon = CuppaIcons.Clock,
            tint = colors.ink,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = stringResource(R.string.explorer_start_brew),
            style = type.control,
            color = colors.ink,
        )
    }
}
