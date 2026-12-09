package com.cuppa.coffee.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.cuppa.coffee.ui.theme.CuppaColors
import com.cuppa.coffee.ui.theme.CuppaTheme

/**
 * Doc 01's canvas: a vertical gradient from `canvasTop` to `canvas` with the
 * two fitted glow pools (and the tight peak) over it. The reference's upper
 * half is a horizontal ramp to a bright upper-right peak; its lower half is
 * almost bare, so no pool reaches the bottom.
 *
 * Decorative only: it exposes nothing to assistive technology.
 */
@Composable
fun CanvasBackdrop(modifier: Modifier = Modifier) {
    val colors = CuppaTheme.colors

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clearAndSetSemantics {},
    ) {
        drawCanvasBackdrop(size = size, colors = colors)
    }
}

/**
 * Draws the whole backdrop in window coordinates, translated by `-origin`.
 * `origin` lets a glass face sample the canvas underneath it so the face blurs
 * the real backdrop rather than a copy of its own content.
 */
fun DrawScope.drawCanvasBackdrop(
    size: Size,
    colors: CuppaColors,
    origin: Offset = Offset.Zero,
) {
    if (size.width <= 0f || size.height <= 0f) return

    withTransform({ translate(-origin.x, -origin.y) }) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(colors.canvasTop, colors.canvas),
                startY = 0f,
                endY = size.height,
            ),
            topLeft = Offset.Zero,
            size = size,
        )

        // The CSS sizes are horizontal and vertical radii, so each pool is an
        // ellipse. Scaling a unit circle draws the ellipse and its gradient.
        drawPool(
            center = Offset(0.98f * size.width, 0.21f * size.height),
            radiusX = 1.00f * size.width,
            radiusY = 0.77f * size.height,
            color = colors.ambientPoolA,
            fadeStop = 0.72f,
        )
        drawPool(
            center = Offset(1.00f * size.width, 0.375f * size.height),
            radiusX = 1.40f * size.width,
            radiusY = 0.45f * size.height,
            color = colors.ambientPoolB,
            fadeStop = 0.84f,
        )
        drawPool(
            center = Offset(1.30f * size.width, 0.19f * size.height),
            radiusX = 0.48f * size.width,
            radiusY = 0.34f * size.height,
            color = colors.ambientPeak,
            fadeStop = 0.70f,
        )
    }
}

private fun DrawScope.drawPool(
    center: Offset,
    radiusX: Float,
    radiusY: Float,
    color: Color,
    fadeStop: Float,
) {
    if (radiusX <= 0f || radiusY <= 0f) return

    withTransform({
        translate(center.x, center.y)
        scale(radiusX, radiusY, pivot = Offset.Zero)
    }) {
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(0f to color, fadeStop to Color.Transparent),
                center = Offset.Zero,
                radius = 1f,
            ),
            radius = 1f,
            center = Offset.Zero,
        )
    }
}

/**
 * The blurred backdrop behind a glass face, card-sized and clipped by the
 * caller's shape. It samples the window canvas at this node's window position
 * and applies the doc 01 `blur(24px)`; Compose's [blur] is a no-op below API 31,
 * which is the documented path for API 24–30 (translucent fill, no blur).
 */
@Composable
fun GlassBackdropLayer(modifier: Modifier = Modifier) {
    val colors = CuppaTheme.colors
    val window = LocalWindowInfo.current.containerSize
    var origin by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .onGloballyPositioned { origin = it.positionInWindow() }
            .blur(24.dp)
            .drawBehind {
                drawCanvasBackdrop(
                    size = Size(window.width.toFloat(), window.height.toFloat()),
                    colors = colors,
                    origin = origin,
                )
            },
    )
}
