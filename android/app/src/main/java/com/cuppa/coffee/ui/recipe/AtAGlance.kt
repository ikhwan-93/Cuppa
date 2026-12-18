package com.cuppa.coffee.ui.recipe

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cuppa.coffee.R
import com.cuppa.coffee.core.model.EspressoRecipe
import com.cuppa.coffee.core.model.PourOverRecipe
import com.cuppa.coffee.core.model.Recipe
import com.cuppa.coffee.core.model.formatClock
import com.cuppa.coffee.core.model.formatPercent
import com.cuppa.coffee.core.model.formatRatio
import com.cuppa.coffee.core.model.formatTenths
import com.cuppa.coffee.core.scaling.ScaledRecipe
import com.cuppa.coffee.ui.components.Figure
import com.cuppa.coffee.ui.theme.CuppaSpace
import com.cuppa.coffee.ui.theme.CuppaTheme

private data class GlanceRow(
    val label: String,
    val value: String,
    val unit: String? = null,
    val note: String? = null,
)

/**
 * The figures. Pour-over shows brew water and ice separately and discloses the
 * optional volume estimate; espresso shows the yield and only the ingredients
 * the recipe actually has. Numbers are right-aligned, as doc 01 asks.
 */
@Composable
fun AtAGlance(
    recipe: Recipe,
    scaled: ScaledRecipe,
    modifier: Modifier = Modifier,
) {
    val colors = CuppaTheme.colors
    val type = CuppaTheme.type
    val grams = stringResource(R.string.unit_grams)
    val millilitres = stringResource(R.string.unit_millilitres)

    val rows = when (recipe) {
        is PourOverRecipe -> buildList {
            add(
                GlanceRow(
                    label = stringResource(R.string.glance_hot_water),
                    value = formatTenths(scaled.hotWaterTenths ?: 0),
                    unit = grams,
                    note = stringResource(R.string.glance_hot_water_note),
                ),
            )
            add(
                GlanceRow(
                    label = stringResource(R.string.glance_hot_water_volume),
                    value = stringResource(
                        R.string.glance_approx_value,
                        formatTenths(scaled.hotWaterTenths ?: 0),
                    ),
                    unit = millilitres,
                    note = stringResource(R.string.glance_hot_water_volume_note),
                ),
            )
            scaled.iceTenths?.let { ice ->
                add(
                    GlanceRow(
                        label = stringResource(R.string.glance_ice),
                        value = formatTenths(ice),
                        unit = grams,
                        note = stringResource(R.string.glance_ice_note),
                    ),
                )
            }
            add(
                GlanceRow(
                    label = stringResource(R.string.glance_total_water),
                    value = formatTenths(scaled.totalWaterTenths ?: 0),
                    unit = grams,
                    note = stringResource(R.string.glance_total_water_note),
                ),
            )
            add(
                GlanceRow(
                    label = stringResource(R.string.glance_water_temp),
                    value = scaled.waterTempCelsius.toString(),
                    unit = stringResource(R.string.unit_celsius),
                ),
            )
            add(GlanceRow(label = stringResource(R.string.glance_grind), value = Labels.grind(recipe.grind)))
            add(
                GlanceRow(
                    label = stringResource(R.string.glance_brew_time),
                    value = formatClock(recipe.durationSeconds * 1000L),
                ),
            )
            add(
                GlanceRow(
                    label = stringResource(R.string.glance_ratio_total),
                    value = formatRatio(scaled.ratioTenths),
                ),
            )
            scaled.secondaryRatioTenths?.let { secondary ->
                add(
                    GlanceRow(
                        label = stringResource(R.string.glance_ratio_hot),
                        value = formatRatio(secondary),
                    ),
                )
            }
            scaled.iceSharePercent?.let { share ->
                add(
                    GlanceRow(
                        label = stringResource(R.string.glance_ice_share),
                        value = formatPercent(share),
                    ),
                )
            }
        }

        is EspressoRecipe -> buildList {
            add(
                GlanceRow(
                    label = stringResource(R.string.glance_yield),
                    value = formatTenths(scaled.yieldTenths ?: 0),
                    unit = grams,
                    note = stringResource(R.string.glance_yield_note),
                ),
            )
            add(
                GlanceRow(
                    label = stringResource(R.string.glance_shot_time),
                    value = formatClock((scaled.shotTargetSeconds ?: 0) * 1000L),
                ),
            )
            add(
                GlanceRow(
                    label = stringResource(R.string.glance_water_temp),
                    value = scaled.waterTempCelsius.toString(),
                    unit = stringResource(R.string.unit_celsius),
                ),
            )
            add(
                GlanceRow(
                    label = stringResource(R.string.glance_ratio_yield),
                    value = formatRatio(scaled.ratioTenths),
                ),
            )
            scaled.milkMlTenths?.let { milk ->
                add(
                    GlanceRow(
                        label = stringResource(R.string.glance_milk),
                        value = formatTenths(milk),
                        unit = millilitres,
                        note = stringResource(R.string.glance_milk_note),
                    ),
                )
            }
            scaled.milkTempCelsius?.let { temp ->
                add(
                    GlanceRow(
                        label = stringResource(R.string.glance_milk_temp),
                        value = temp.toString(),
                        unit = stringResource(R.string.unit_celsius),
                    ),
                )
            }
            scaled.iceTenths?.let { ice ->
                add(GlanceRow(label = stringResource(R.string.glance_ice), value = formatTenths(ice), unit = grams))
            }
            scaled.condensedMilkTenths?.let { condensed ->
                add(
                    GlanceRow(
                        label = stringResource(R.string.glance_condensed_milk),
                        value = formatTenths(condensed),
                        unit = grams,
                    ),
                )
            }
            scaled.tonicMlTenths?.let { tonic ->
                add(
                    GlanceRow(
                        label = stringResource(R.string.glance_tonic),
                        value = formatTenths(tonic),
                        unit = millilitres,
                    ),
                )
            }
            scaled.dilutionWaterMlTenths?.let { dilution ->
                add(
                    GlanceRow(
                        label = stringResource(R.string.glance_dilution_water),
                        value = formatTenths(dilution),
                        unit = millilitres,
                        note = stringResource(R.string.glance_dilution_water_note),
                    ),
                )
            }
            scaled.cocoaTenths?.let { add(GlanceRow(label = stringResource(R.string.glance_cocoa), value = formatTenths(it), unit = grams)) }
            scaled.sugarTenths?.let { add(GlanceRow(label = stringResource(R.string.glance_sugar), value = formatTenths(it), unit = grams)) }
            scaled.syrupTenths?.let { add(GlanceRow(label = stringResource(R.string.glance_vanilla_syrup), value = formatTenths(it), unit = millilitres)) }
            scaled.caramelTenths?.let { add(GlanceRow(label = stringResource(R.string.glance_caramel), value = formatTenths(it), unit = millilitres)) }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CuppaSpace.s8),
    ) {
        Text(
            text = stringResource(R.string.recipe_glance_heading),
            style = type.section,
            color = colors.ink,
        )

        rows.forEachIndexed { index, row ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(colors.hairline),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = CuppaSpace.s12),
                horizontalArrangement = Arrangement.spacedBy(CuppaSpace.s24),
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(CuppaSpace.s4),
                ) {
                    Text(text = row.label, style = type.body, color = colors.secondaryInk)
                    row.note?.let { note ->
                        Text(text = note, style = type.meta, color = colors.mutedInk)
                    }
                }
                Figure(
                    text = listOfNotNull(row.value, row.unit).joinToString(" "),
                    style = type.figure,
                    color = colors.ink,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}
