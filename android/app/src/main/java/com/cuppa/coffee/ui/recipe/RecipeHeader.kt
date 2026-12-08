package com.cuppa.coffee.ui.recipe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.cuppa.coffee.R
import com.cuppa.coffee.core.model.EspressoRecipe
import com.cuppa.coffee.core.model.PourOverRecipe
import com.cuppa.coffee.core.model.Recipe
import com.cuppa.coffee.ui.components.BrewersRule
import com.cuppa.coffee.ui.components.FavoriteToggle
import com.cuppa.coffee.ui.theme.CuppaSpace
import com.cuppa.coffee.ui.theme.CuppaTarget
import com.cuppa.coffee.ui.theme.CuppaTheme

/**
 * Title, method line, the one brewer's rule and the summary.
 *
 * Doc 01 allows the brewer's rule below a recipe title **or** beside the live
 * target heading, never both, so this is the only place on the detail screen
 * that renders one. The wrapper carries the test tag because the rule itself
 * clears its semantics — it is decorative.
 */
@Composable
fun RecipeHeader(
    recipe: Recipe,
    isFavorite: Boolean,
    favoriteEnabled: Boolean,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CuppaTheme.colors
    val type = CuppaTheme.type

    val methodLine = when (recipe) {
        is PourOverRecipe -> listOf(
            Labels.category(recipe.category),
            Labels.temperature(recipe.temperature),
            Labels.brewer(recipe.brewer),
            stringResource(R.string.recipe_method_grind, Labels.grind(recipe.grind)),
        ).joinToString(" · ")

        is EspressoRecipe -> listOf(
            Labels.category(recipe.category),
            Labels.temperature(recipe.temperature),
        ).joinToString(" · ")
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CuppaSpace.s16),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CuppaTarget.gap),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(CuppaSpace.s8),
            ) {
                Text(text = recipe.title, style = type.recipeTitle, color = colors.ink)
                Text(text = methodLine, style = type.meta, color = colors.mutedInk)
            }
            FavoriteToggle(
                title = recipe.title,
                isFavorite = isFavorite,
                enabled = favoriteEnabled,
                onToggle = onToggleFavorite,
                modifier = Modifier.testTag("recipe-favorite"),
            )
        }

        Box(Modifier.testTag("brewers-rule")) { BrewersRule() }

        Text(text = recipe.summary, style = type.body, color = colors.secondaryInk)
    }
}
