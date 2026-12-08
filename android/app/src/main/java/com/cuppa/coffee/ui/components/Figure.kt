package com.cuppa.coffee.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import com.cuppa.coffee.ui.theme.CuppaTheme

/**
 * A numeric value in IBM Plex Mono with tabular lining figures, so a digit
 * column never shifts. Doc 01 right-aligns numbers in stages and calculator
 * rows; pass `textAlign = TextAlign.End` for those.
 */
@Composable
fun Figure(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = CuppaTheme.type.figure,
    color: Color = CuppaTheme.colors.ink,
    textAlign: TextAlign? = null,
) {
    Text(
        text = text,
        modifier = modifier,
        style = style,
        color = color,
        textAlign = textAlign,
    )
}
