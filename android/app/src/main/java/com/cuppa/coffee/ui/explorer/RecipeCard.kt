package com.cuppa.coffee.ui.explorer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.cuppa.coffee.core.model.Category
import com.cuppa.coffee.core.model.RecipeWire
import com.cuppa.coffee.core.model.formatClock
import com.cuppa.coffee.core.model.formatTenths
import com.cuppa.coffee.core.model.toTenths
import com.cuppa.coffee.ui.components.CuppaCard
import com.cuppa.coffee.ui.components.FavoriteToggle
import com.cuppa.coffee.ui.components.Figure
import com.cuppa.coffee.ui.recipe.Labels
import com.cuppa.coffee.ui.theme.CuppaSpace
import com.cuppa.coffee.ui.theme.CuppaTarget
import com.cuppa.coffee.ui.theme.CuppaTheme

/**
 * One recipe in a grid. The title is the link and the favourite control is a
 * separate hit area, exactly as on web, so the two targets can never be
 * confused by a tap or by assistive technology.
 *
 * The title is never truncated and the card has no fixed height, so a large
 * text size makes the card grow instead of clipping the recipe's name.
 */
@Composable
fun RecipeCard(
    recipe: RecipeWire,
    isFavorite: Boolean,
    favoriteEnabled: Boolean,
    onOpen: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CuppaTheme.colors
    val type = CuppaTheme.type
    val spacing = CuppaTheme.spacing

    CuppaCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(CuppaSpace.s12),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(CuppaTarget.gap),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = recipe.title,
                    style = type.cardTitle,
                    color = colors.ink,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = CuppaTarget.min)
                        .clickable(onClick = { onOpen(recipe.id) }),
                )
                FavoriteToggle(
                    title = recipe.title,
                    isFavorite = isFavorite,
                    enabled = favoriteEnabled,
                    onToggle = { onToggleFavorite(recipe.id) },
                )
            }

            Text(text = recipe.summary, style = type.body, color = colors.secondaryInk)

            RecipeMeta(recipe)
        }
    }
}

/**
 * Method, serving, dose and time. The line wraps rather than truncating, so a
 * large text size never hides a figure.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecipeMeta(recipe: RecipeWire, modifier: Modifier = Modifier) {
    val colors = CuppaTheme.colors
    val meta = CuppaTheme.type.meta
    val numeric = meta.merge(CuppaTheme.type.numericInline)
    val seconds = when (recipe.category) {
        Category.POUR_OVER -> recipe.method.durationSeconds
        Category.ESPRESSO -> recipe.method.shotTargetSeconds
    } ?: 0

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(CuppaSpace.s16),
        verticalArrangement = Arrangement.spacedBy(CuppaSpace.s4),
    ) {
        Text(text = Labels.category(recipe.category), style = meta, color = colors.mutedInk)
        Text(text = Labels.temperature(recipe.temperature), style = meta, color = colors.mutedInk)
        Figure(
            text = "${formatTenths(toTenths(recipe.doseGrams))} g",
            style = numeric,
            color = colors.mutedInk,
        )
        Figure(text = formatClock(seconds * 1000L), style = numeric, color = colors.mutedInk)
    }
}
