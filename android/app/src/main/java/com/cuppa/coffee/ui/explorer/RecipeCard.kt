package com.cuppa.coffee.ui.explorer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cuppa.coffee.core.model.RecipeWire
import com.cuppa.coffee.ui.components.CuppaCard
import com.cuppa.coffee.ui.components.FavoriteToggle
import com.cuppa.coffee.ui.theme.CuppaSpace
import com.cuppa.coffee.ui.theme.CuppaTheme
import com.cuppa.coffee.ui.theme.CuppaWidth

/**
 * One recipe in the list under the featured card, as the sample sets it:
 * title, a short subtitle, then one derived figure line.
 *
 * The whole card is the link, so a tap anywhere on it opens the recipe; the
 * favourite control floats in the card's corner as a separate hit area, so it
 * does not add a row of its own and a tap on it never opens the recipe. The
 * title is never truncated and the card has no fixed height, so a large text
 * size makes the card grow instead of clipping the recipe's name.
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
    val facts = recipeFacts(recipe)
    // The sample's list card is a shade under 80 units tall: horizontal padding
    // stays at the page's card value, vertical padding is tighter at compact.
    val vertical = if (CuppaTheme.width == CuppaWidth.COMPACT) CuppaSpace.s8 else spacing.cardPadding

    Box(modifier = modifier) {
        CuppaCard(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = { onOpen(recipe.id) }),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.cardPadding, vertical = vertical),
                verticalArrangement = Arrangement.spacedBy(CuppaSpace.hairline),
            ) {
                Text(
                    text = recipe.title,
                    style = type.cardTitle,
                    color = colors.ink,
                    modifier = Modifier.padding(end = 44.dp),
                )

                Text(text = recipe.summary, style = type.meta, color = colors.secondaryInk)

                Text(
                    text = facts.figureLine,
                    style = type.figureLine,
                    color = colors.secondaryInk,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }

        FavoriteToggle(
            title = recipe.title,
            isFavorite = isFavorite,
            enabled = favoriteEnabled,
            onToggle = { onToggleFavorite(recipe.id) },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(2.dp),
            plain = true,
        )
    }
}
