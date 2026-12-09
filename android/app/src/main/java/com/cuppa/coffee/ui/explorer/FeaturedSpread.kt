package com.cuppa.coffee.ui.explorer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cuppa.coffee.R
import com.cuppa.coffee.core.model.RecipeWire
import com.cuppa.coffee.ui.components.BrewersRule
import com.cuppa.coffee.ui.components.BrewerIllustration
import com.cuppa.coffee.ui.components.GlassBackdropLayer
import com.cuppa.coffee.ui.theme.CuppaShape
import com.cuppa.coffee.ui.theme.CuppaSpace
import com.cuppa.coffee.ui.theme.CuppaTheme
import com.cuppa.coffee.ui.theme.CuppaWidth

/**
 * The featured plate. The regular 5:7 leading-text / trailing-illustration
 * split at medium and expanded width, stacking copy then visual at compact.
 *
 * The brewer's rule sits below the recipe title, which is the one place doc 01
 * allows it. The plate is the strongest glass face (`raised`), with the blurred
 * canvas behind it and the `glassLine` rim; there is no paper texture.
 */
@Composable
fun FeaturedSpread(
    recipe: RecipeWire,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CuppaTheme.colors
    val spacing = CuppaTheme.spacing
    val wide = CuppaTheme.width != CuppaWidth.COMPACT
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

        if (wide) {
            Row(
                modifier = Modifier.padding(spacing.cardPadding),
                horizontalArrangement = Arrangement.spacedBy(CuppaSpace.s24),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FeaturedCopy(recipe, onOpen, Modifier.weight(5f))
                BrewerIllustration(Modifier.weight(7f))
            }
        } else {
            Column(
                modifier = Modifier.padding(spacing.cardPadding),
                verticalArrangement = Arrangement.spacedBy(CuppaSpace.s16),
            ) {
                FeaturedCopy(recipe, onOpen)
                BrewerIllustration(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun FeaturedCopy(
    recipe: RecipeWire,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CuppaTheme.colors
    val type = CuppaTheme.type

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(CuppaSpace.s12),
    ) {
        Text(
            text = stringResource(R.string.explorer_featured_label),
            style = type.meta,
            color = colors.mutedInk,
        )
        Text(
            text = recipe.title,
            style = type.recipeTitle,
            color = colors.ink,
        )
        BrewersRule()
        Text(text = recipe.summary, style = type.body, color = colors.secondaryInk)
        RecipeMeta(recipe)
    }
}
