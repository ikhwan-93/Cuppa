package com.cuppa.coffee.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cuppa.coffee.R
import com.cuppa.coffee.ui.theme.CuppaTheme

/** "Cuppa" in Playfair Display 600 at the width-appropriate wordmark size. */
@Composable
fun Wordmark(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.wordmark),
        modifier = modifier,
        style = CuppaTheme.type.wordmark,
        color = CuppaTheme.colors.ink,
    )
}
