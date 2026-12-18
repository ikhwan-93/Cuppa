package com.cuppa.coffee.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cuppa.coffee.R
import com.cuppa.coffee.ui.theme.CuppaTheme

enum class StorageNoticeState { NONE, UNREADABLE }

/**
 * The persistent storage notice. It only warns; it never destroys unreadable
 * bytes on its own, because recovery belongs to Settings.
 */
@Composable
fun StorageNotice(state: StorageNoticeState, modifier: Modifier = Modifier, onSettings: (() -> Unit)? = null) {
    if (state == StorageNoticeState.NONE) return

    val colors = CuppaTheme.colors
    val type = CuppaTheme.type

    CuppaCard(modifier = modifier) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .semantics { liveRegion = LiveRegionMode.Assertive },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            CuppaIcon(icon = CuppaIcons.Alert, tint = colors.errorInk)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.storage_unreadable_title),
                    style = type.body,
                    color = colors.secondaryInk,
                )
                Text(
                    text = stringResource(R.string.storage_unreadable_body),
                    style = type.body,
                    color = colors.secondaryInk,
                )
                if (onSettings != null) CuppaButton(stringResource(R.string.storage_open_settings), onSettings, variant = CuppaButtonVariant.NEUTRAL)
            }
        }
    }
}
