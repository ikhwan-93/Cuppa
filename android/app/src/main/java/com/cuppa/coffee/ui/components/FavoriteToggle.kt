package com.cuppa.coffee.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cuppa.coffee.R
import com.cuppa.coffee.ui.theme.CuppaShape
import com.cuppa.coffee.ui.theme.CuppaTarget
import com.cuppa.coffee.ui.theme.CuppaTheme

/**
 * The favourite control, shared by the Explorer card and the recipe header so
 * the two can never disagree about what a favourite looks like.
 *
 * The state is announced through the label and shown by the filled heart as
 * well as the selected fill, never by colour alone. A disabled control is
 * muted; the storage notice explains why.
 *
 * [plain] drops the glass face for a card's corner, where the sample shows no
 * button at all; the 48-unit hit area is unchanged.
 */
@Composable
fun FavoriteToggle(
    title: String,
    isFavorite: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    plain: Boolean = false,
) {
    val colors = CuppaTheme.colors
    val label = if (isFavorite) {
        stringResource(R.string.favorite_remove_named, title)
    } else {
        stringResource(R.string.favorite_add_named, title)
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = CuppaTarget.min, minHeight = CuppaTarget.min)
            .clip(CuppaShape.control)
            .then(
                if (plain) {
                    Modifier
                } else {
                    Modifier
                        .background(
                            when {
                                !enabled -> colors.recessed
                                isFavorite -> colors.selected
                                else -> colors.surface
                            },
                        )
                        .border(
                            width = 1.dp,
                            color = when {
                                !enabled -> colors.hairline
                                isFavorite -> colors.accentInk
                                else -> colors.controlLine
                            },
                            shape = CuppaShape.control,
                        )
                },
            )
            .toggleable(
                value = isFavorite,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = { onToggle() },
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        CuppaIcon(
            icon = if (isFavorite) CuppaIcons.HeartFilled else CuppaIcons.Heart,
            tint = when {
                !enabled -> colors.mutedInk
                isFavorite -> colors.accentInk
                else -> colors.secondaryInk
            },
        )
    }
}
