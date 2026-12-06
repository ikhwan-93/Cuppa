package com.cuppa.coffee.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.cuppa.coffee.ui.theme.CuppaTheme

private const val STROKE = 1.5f

/**
 * The featured plate's original monochrome brewer profile: a cone dripper over
 * a server, with a paper contour and hand-set scale ticks. Decorative, 3:2, and
 * clipped so nothing overflows the plate.
 *
 * The path data is the same string the web app ships in `BrewerIllustration.tsx`,
 * so the two platforms draw the same object.
 */
@Composable
fun BrewerIllustration(modifier: Modifier = Modifier) {
    val ink = CuppaTheme.colors.ink
    val hairline = CuppaTheme.colors.hairline

    val vector = remember(ink, hairline) {
        fun ImageVector.Builder.stroke(
            data: String,
            color: androidx.compose.ui.graphics.Color,
            roundCap: Boolean = false,
        ) {
            addPath(
                pathData = addPathNodes(data),
                stroke = SolidColor(color),
                strokeLineWidth = STROKE,
                strokeLineCap = if (roundCap) StrokeCap.Round else StrokeCap.Butt,
                strokeLineJoin = StrokeJoin.Round,
            )
        }

        ImageVector.Builder(
            name = "brewer-illustration",
            defaultWidth = 300.dp,
            defaultHeight = 200.dp,
            viewportWidth = 300f,
            viewportHeight = 200f,
        ).apply {
            // Paper contour.
            stroke("M82 34h136l-34 76h-68L82 34Z M104 122h92l10 54H94l10-54Z", hairline)
            // Cone.
            stroke("M90 40h120l-33 70h-54L90 40Z", ink)
            stroke("M108 58h84", ink)
            // Collar.
            stroke("M124 110h52v10h-52z", ink)
            // Server.
            stroke("M112 124h76l10 52H102l10-52Z", ink)
            stroke("M196 134h14a8 8 0 0 1 8 8v10a8 8 0 0 1-8 8h-10", ink)
            // Hand-set scale ticks.
            stroke("M70 186h160", ink, roundCap = true)
            stroke(
                "M80 181v5M100 181v5M120 181v5M140 181v5M160 181v5M180 181v5M200 181v5M220 181v5",
                ink,
                roundCap = true,
            )
            stroke("M90 178v8M130 178v8M170 178v8M210 178v8", ink, roundCap = true)
        }.build()
    }

    Image(
        imageVector = vector,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier
            .aspectRatio(3f / 2f)
            .clipToBounds()
            .clearAndSetSemantics {},
    )
}
