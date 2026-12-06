package com.cuppa.coffee.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.cuppa.coffee.ui.theme.CuppaTheme
import kotlin.math.roundToInt

private const val TILE = 64f

/**
 * Doc 01's static, seamless 64 × 64 linen crossing, drawn once into a bitmap and
 * repeated. The mask is `shadowInk` at the theme's capped opacity — never more
 * than .035 light / .022 dark — and the sparse paper fibre variant is used on
 * the featured plate only.
 *
 * The tile is rasterised at the device density so a 1-unit line stays 1 unit
 * wide instead of being upscaled into a blur. Nothing here animates, so there
 * is no per-frame noise.
 *
 * The caller sizes this; it is a decorative overlay with no intrinsic size.
 */
@Composable
fun LinenTexture(modifier: Modifier = Modifier, fiber: Boolean = false) {
    val colors = CuppaTheme.colors
    val scale = LocalDensity.current.density
    val alpha = if (fiber) colors.fiberOpacity else colors.linenOpacity
    val shadow = colors.shadowInk

    val shader = remember(shadow, alpha, fiber, scale) {
        val size = (TILE * scale).roundToInt().coerceAtLeast(TILE.toInt())
        val bitmap = android.graphics.Bitmap.createBitmap(
            size,
            size,
            android.graphics.Bitmap.Config.ARGB_8888,
        )
        val canvas = android.graphics.Canvas(bitmap)
        canvas.scale(scale, scale)

        val stroke = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 1f
            color = android.graphics.Color.argb(
                (alpha * 255f).roundToInt(),
                (shadow.red * 255f).roundToInt(),
                (shadow.green * 255f).roundToInt(),
                (shadow.blue * 255f).roundToInt(),
            )
        }

        if (fiber) {
            stroke.strokeCap = android.graphics.Paint.Cap.ROUND
            FIBER_CURVES.forEach { (start, control1, control2, end) ->
                val path = android.graphics.Path().apply {
                    moveTo(start.first, start.second)
                    cubicTo(
                        control1.first,
                        control1.second,
                        control2.first,
                        control2.second,
                        end.first,
                        end.second,
                    )
                }
                canvas.drawPath(path, stroke)
            }
        } else {
            val horizontal = android.graphics.Paint(stroke).apply {
                pathEffect = android.graphics.DashPathEffect(floatArrayOf(7f, 1f, 5f, 2f), 0f)
            }
            val vertical = android.graphics.Paint(stroke).apply {
                pathEffect = android.graphics.DashPathEffect(floatArrayOf(6f, 2f, 8f, 1f), 0f)
            }
            listOf(8f, 24f, 40f, 56f).forEach { y ->
                canvas.drawLine(0f, y, TILE, y, horizontal)
            }
            listOf(8f, 24f, 40f, 56f).forEach { x ->
                canvas.drawLine(x, 0f, x, TILE, vertical)
            }
        }

        ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated)
    }

    Spacer(
        modifier = modifier
            .clearAndSetSemantics {}
            .drawBehind { drawRect(brush = ShaderBrush(shader)) },
    )
}

/**
 * The six sparse paper-fibre curves from the web app's `--texture-fiber` tile,
 * expanded from their relative cubic SVG form:
 * `M6 12c5-3 9-2 13 1` and its five siblings.
 */
private val FIBER_CURVES = listOf(
    Quad(6f to 12f, 11f to 9f, 15f to 10f, 19f to 13f),
    Quad(38f to 9f, 42f to 11f, 44f to 14f, 45f to 18f),
    Quad(20f to 34f, 26f to 33f, 30f to 35f, 33f to 39f),
    Quad(49f to 40f, 46f to 44f, 42f to 45f, 38f to 44f),
    Quad(9f to 55f, 13f to 53f, 17f to 53f, 21f to 55f),
    Quad(44f to 58f, 47f to 55f, 51f to 55f, 54f to 57f),
)

private data class Quad(
    val start: Pair<Float, Float>,
    val control1: Pair<Float, Float>,
    val control2: Pair<Float, Float>,
    val end: Pair<Float, Float>,
)

