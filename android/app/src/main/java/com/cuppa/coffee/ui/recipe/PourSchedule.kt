package com.cuppa.coffee.ui.recipe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.cuppa.coffee.R
import com.cuppa.coffee.core.model.StageKind
import com.cuppa.coffee.core.model.formatClock
import com.cuppa.coffee.core.model.formatTenths
import com.cuppa.coffee.core.scaling.ScaledRecipe
import com.cuppa.coffee.ui.components.CuppaCard
import com.cuppa.coffee.ui.components.Figure
import com.cuppa.coffee.ui.theme.CuppaSpace
import com.cuppa.coffee.ui.theme.CuppaTheme

/**
 * Cumulative hot water after a fresh tare plus this pour's increment. Action
 * rows carry no numeric target at all, exactly as on web.
 */
@Composable
fun PourSchedule(scaled: ScaledRecipe, modifier: Modifier = Modifier) {
    val colors = CuppaTheme.colors
    val type = CuppaTheme.type
    val grams = stringResource(R.string.unit_grams)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CuppaSpace.s16),
    ) {
        Text(
            text = stringResource(R.string.recipe_schedule_heading),
            style = type.section,
            color = colors.ink,
        )
        Text(
            text = stringResource(R.string.recipe_schedule_note),
            style = type.meta,
            color = colors.mutedInk,
        )

        (scaled.stages ?: emptyList()).forEach { stage ->
            CuppaCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(CuppaTheme.spacing.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(CuppaSpace.s12),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(CuppaSpace.s16),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(CuppaSpace.s4),
                        ) {
                            Figure(
                                text = formatClock(stage.atSeconds * 1000L),
                                style = type.meta.merge(type.numericInline),
                                color = colors.mutedInk,
                            )
                            Text(text = stage.label, style = type.cardTitle, color = colors.ink)
                        }

                        if (stage.kind == StageKind.POUR) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = stringResource(R.string.recipe_schedule_scale_target),
                                    style = type.meta,
                                    color = colors.mutedInk,
                                )
                                Figure(
                                    text = "${formatTenths(stage.cumulativeTenths ?: 0)} $grams",
                                    style = type.figure,
                                    color = colors.ink,
                                    textAlign = TextAlign.End,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = stringResource(R.string.recipe_schedule_this_pour),
                                    style = type.meta,
                                    color = colors.mutedInk,
                                )
                                Figure(
                                    text = "${formatTenths(stage.incrementTenths ?: 0)} $grams",
                                    style = type.figure,
                                    color = colors.ink,
                                    textAlign = TextAlign.End,
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.recipe_schedule_no_target),
                                style = type.meta,
                                color = colors.mutedInk,
                            )
                        }
                    }

                    Text(text = stage.instruction, style = type.body, color = colors.secondaryInk)
                }
            }
        }
    }
}
