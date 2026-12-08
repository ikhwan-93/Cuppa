package com.cuppa.coffee.ui.recipe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cuppa.coffee.R
import com.cuppa.coffee.ui.components.Figure
import com.cuppa.coffee.ui.theme.CuppaSpace
import com.cuppa.coffee.ui.theme.CuppaTheme

/**
 * A numbered list — preparation and assembly both use it. The number is a
 * figure so the column of digits never shifts.
 */
@Composable
fun StepList(
    heading: String,
    items: List<String>,
    modifier: Modifier = Modifier,
) {
    val colors = CuppaTheme.colors
    val type = CuppaTheme.type

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CuppaSpace.s16),
    ) {
        Text(text = heading, style = type.section, color = colors.ink)

        items.forEachIndexed { index, item ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(CuppaSpace.s12),
            ) {
                Figure(
                    text = (index + 1).toString(),
                    style = type.meta.merge(type.numericInline),
                    color = colors.mutedInk,
                    modifier = Modifier.width(CuppaSpace.s24),
                )
                Text(text = item, style = type.body, color = colors.secondaryInk)
            }
        }
    }
}

/** The preparation list, with doc 03's heading. */
@Composable
fun PreparationList(items: List<String>, modifier: Modifier = Modifier) =
    StepList(stringResource(R.string.recipe_preparation_heading), items, modifier)

/** The assembly list, with doc 03's heading. */
@Composable
fun AssemblyList(items: List<String>, modifier: Modifier = Modifier) =
    StepList(stringResource(R.string.recipe_assembly_heading), items, modifier)
