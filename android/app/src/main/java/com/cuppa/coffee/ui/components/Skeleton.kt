package com.cuppa.coffee.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cuppa.coffee.R
import com.cuppa.coffee.ui.theme.CuppaShape
import com.cuppa.coffee.ui.theme.CuppaTheme

/**
 * A reserved-size loading placeholder. Doc 01 forbids an indefinite spinner, so
 * this names what is loading and holds its space, which keeps the layout from
 * jumping when the content arrives.
 */
@Composable
fun Skeleton(
    modifier: Modifier = Modifier,
    text: String = stringResource(R.string.loading),
) {
    val colors = CuppaTheme.colors

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 24.dp)
            .clip(CuppaShape.control)
            .background(colors.recessed),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = text,
            style = CuppaTheme.type.meta,
            color = colors.mutedInk,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}
