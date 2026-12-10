package com.cuppa.coffee.ui.explorer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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

/** An option with its label already resolved from the string resources. */
private data class LabeledOption<T>(val value: T, val label: String)

/**
 * The sample's two controls: a full-width category segmented control, then a
 * compact, centred serving control, followed by the favourites toggle and the
 * reset action. There is no search: doc 03 gives the Explorer filters and
 * nothing else.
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
    // The labels are resolved here, in the composable scope, because
    // `Segmented` takes a plain `(T) -> String`.
    val categoryOptions = CategoryFilter.entries.map { LabeledOption(it, categoryFilterLabel(it)) }
    val temperatureOptions = TemperatureFilter.entries.map { LabeledOption(it, temperatureFilterLabel(it)) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(CuppaSpace.s12)) {
        Segmented(
            options = categoryOptions,
            selected = categoryOptions.first { it.value == filters.category },
            label = { it.label },
            onSelect = { onCategory(it.value) },
            modifier = Modifier.fillMaxWidth(),
            contentDescription = stringResource(R.string.explorer_filter_method),
        )

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Segmented(
                options = temperatureOptions,
                selected = temperatureOptions.first { it.value == filters.temperature },
                label = { it.label },
                onSelect = { onTemperature(it.value) },
                modifier = Modifier
                    .fillMaxWidth(0.62f)
                    .widthIn(max = 240.dp),
                contentDescription = stringResource(R.string.explorer_filter_serving),
            )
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
