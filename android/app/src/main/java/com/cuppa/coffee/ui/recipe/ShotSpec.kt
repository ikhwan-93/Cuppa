package com.cuppa.coffee.ui.recipe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.cuppa.coffee.R
import com.cuppa.coffee.core.model.formatClock
import com.cuppa.coffee.core.model.formatTenths
import com.cuppa.coffee.core.scaling.ScaledRecipe
import com.cuppa.coffee.ui.components.CuppaCard
import com.cuppa.coffee.ui.components.Figure
import com.cuppa.coffee.ui.theme.CuppaSpace
import com.cuppa.coffee.ui.theme.CuppaTheme

/** One extraction phase with the yield target; the timer cannot sense yield. */
@Composable
fun ShotSpec(scaled: ScaledRecipe, modifier: Modifier = Modifier) {
    val colors = CuppaTheme.colors
    val type = CuppaTheme.type

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CuppaSpace.s16),
    ) {
        Text(
            text = stringResource(R.string.recipe_shot_heading),
            style = type.section,
            color = colors.ink,
        )

        CuppaCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(CuppaTheme.spacing.cardPadding),
                verticalArrangement = Arrangement.spacedBy(CuppaSpace.s16),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.recipe_shot_stop_at),
                            style = type.meta,
                            color = colors.mutedInk,
                        )
                        Figure(
                            text = "${formatTenths(scaled.yieldTenths ?: 0)} ${stringResource(R.string.unit_grams)}",
                            style = type.figure,
                            color = colors.ink,
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.recipe_shot_time),
                            style = type.meta,
                            color = colors.mutedInk,
                        )
                        Figure(
                            text = formatClock((scaled.shotTargetSeconds ?: 0) * 1000L),
                            style = type.figure,
                            color = colors.ink,
                            textAlign = TextAlign.End,
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.recipe_shot_note),
                    style = type.body,
                    color = colors.secondaryInk,
                )
            }
        }
    }
}
