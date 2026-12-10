package com.cuppa.coffee.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cuppa.coffee.ui.theme.CuppaShape
import com.cuppa.coffee.ui.theme.CuppaTarget
import com.cuppa.coffee.ui.theme.CuppaTheme

/**
 * Doc 01's segmented control. It is a real radio group, and the selected state
 * is carried by the `selected` fill and an `accentInk` outline, as the sample
 * draws it; the group's name is exposed through [contentDescription] instead of
 * a visible legend.
 *
 * Options keep at least 4 units of gap between distinct tap targets.
 */
@Composable
fun <T> Segmented(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val colors = CuppaTheme.colors
    val type = CuppaTheme.type

    Row(
        modifier = modifier
            .selectableGroup()
            .then(
                if (contentDescription == null) {
                    Modifier
                } else {
                    Modifier.semantics { this.contentDescription = contentDescription }
                },
            ),
        horizontalArrangement = Arrangement.spacedBy(CuppaTarget.gap),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Row(
                modifier = Modifier
                    .defaultMinSize(minWidth = CuppaTarget.min, minHeight = CuppaTarget.min)
                    .clip(CuppaShape.control)
                    .background(if (isSelected) colors.selected else colors.recessed)
                    .border(
                        width = 1.dp,
                        color = if (isSelected) colors.accentInk else colors.controlLine,
                        shape = CuppaShape.control,
                    )
                    .selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                        onClick = { onSelect(option) },
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(CuppaTarget.iconToLabel),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = label(option), style = type.control, color = colors.ink)
            }
        }
    }
}
