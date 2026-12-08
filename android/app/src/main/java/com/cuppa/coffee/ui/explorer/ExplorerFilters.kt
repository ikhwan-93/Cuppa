package com.cuppa.coffee.ui.explorer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.cuppa.coffee.R
import com.cuppa.coffee.ui.components.CuppaButton
import com.cuppa.coffee.ui.components.CuppaButtonVariant
import com.cuppa.coffee.ui.components.CuppaIcon
import com.cuppa.coffee.ui.components.CuppaIcons
import com.cuppa.coffee.ui.components.Segmented
import com.cuppa.coffee.ui.theme.CuppaShape
import com.cuppa.coffee.ui.theme.CuppaSpace
import com.cuppa.coffee.ui.theme.CuppaTarget
import com.cuppa.coffee.ui.theme.CuppaTheme
import com.cuppa.coffee.ui.theme.CuppaWidth

/** An option with its label already resolved from the string resources. */
private data class LabeledOption<T>(val value: T, val label: String)

/**
 * The two segmented radio groups, the favourites toggle and the reset action.
 * There is no search: doc 03 gives the Explorer three filters and nothing else.
 */
@Composable
fun ExplorerFilterBar(
    filters: ExplorerFilters,
    onCategory: (CategoryFilter) -> Unit,
    onTemperature: (TemperatureFilter) -> Unit,
    onFavoritesOnly: (Boolean) -> Unit,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val wide = CuppaTheme.width != CuppaWidth.COMPACT
    // The labels are resolved here, in the composable scope, because
    // `Segmented` takes a plain `(T) -> String`.
    val categoryOptions = CategoryFilter.entries.map { LabeledOption(it, categoryFilterLabel(it)) }
    val temperatureOptions = TemperatureFilter.entries.map { LabeledOption(it, temperatureFilterLabel(it)) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(CuppaSpace.s16),
    ) {
        if (wide) {
            Row(horizontalArrangement = Arrangement.spacedBy(CuppaSpace.s16)) {
                FilterGroup(stringResource(R.string.explorer_filter_method), Modifier.weight(1f)) {
                    Segmented(
                        options = categoryOptions,
                        selected = categoryOptions.first { it.value == filters.category },
                        label = { it.label },
                        onSelect = { onCategory(it.value) },
                    )
                }
                FilterGroup(stringResource(R.string.explorer_filter_serving), Modifier.weight(1f)) {
                    Segmented(
                        options = temperatureOptions,
                        selected = temperatureOptions.first { it.value == filters.temperature },
                        label = { it.label },
                        onSelect = { onTemperature(it.value) },
                    )
                }
            }
        } else {
            FilterGroup(stringResource(R.string.explorer_filter_method)) {
                Segmented(
                    options = categoryOptions,
                    selected = categoryOptions.first { it.value == filters.category },
                    label = { it.label },
                    onSelect = { onCategory(it.value) },
                )
            }
            FilterGroup(stringResource(R.string.explorer_filter_serving)) {
                Segmented(
                    options = temperatureOptions,
                    selected = temperatureOptions.first { it.value == filters.temperature },
                    label = { it.label },
                    onSelect = { onTemperature(it.value) },
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(CuppaSpace.s16),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FavoritesToggle(filters.favoritesOnly, onFavoritesOnly)
            if (!filters.isDefault) {
                CuppaButton(
                    text = stringResource(R.string.explorer_reset_filters),
                    onClick = onClearFilters,
                    variant = CuppaButtonVariant.NEUTRAL,
                )
            }
        }
    }
}

@Composable
private fun FilterGroup(
    legend: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(CuppaSpace.s8),
    ) {
        Text(text = legend, style = CuppaTheme.type.meta, color = CuppaTheme.colors.mutedInk)
        content()
    }
}

/**
 * The favourites toggle. It is a real toggle, and the pressed state is carried
 * by the filled heart as well as the selected fill, never by colour alone.
 */
@Composable
private fun FavoritesToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = CuppaTheme.colors

    Row(
        modifier = Modifier
            .defaultMinSize(minWidth = CuppaTarget.min, minHeight = CuppaTarget.min)
            .clip(CuppaShape.control)
            .background(if (checked) colors.selected else colors.surface)
            .border(
                width = 1.dp,
                color = if (checked) colors.accentInk else colors.controlLine,
                shape = CuppaShape.control,
            )
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(CuppaTarget.iconToLabel),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CuppaIcon(
            icon = if (checked) CuppaIcons.HeartFilled else CuppaIcons.Heart,
            tint = if (checked) colors.accentInk else colors.secondaryInk,
        )
        Text(
            text = stringResource(R.string.explorer_favorites_only),
            style = CuppaTheme.type.control,
            color = CuppaTheme.colors.ink,
        )
    }
}
