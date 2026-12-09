package com.cuppa.coffee.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.cuppa.coffee.ui.theme.CuppaElevationLevel
import com.cuppa.coffee.ui.theme.CuppaShape
import com.cuppa.coffee.ui.theme.CuppaTheme

/**
 * A glass face: the translucent doc 01 fill, the blurred canvas behind it, a
 * 1-unit `glassLine` rim, a 1-unit top specular and the downward shadow from
 * the single elevation table. There is no paper texture and no saturation
 * boost. Shadows always fall downward and never use a tonal overlay;
 * `surfaceTint` is transparent for exactly this reason.
 *
 * Doc 01's shadow layers are approximated with the platform shadow at the
 * layer's blur radius, which is within the "diffuse radius ±2" allowance.
 */
@Composable
fun CuppaCard(
    modifier: Modifier = Modifier,
    elevation: CuppaElevationLevel = CuppaElevationLevel.E1,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CuppaTheme.colors

    val shape = if (elevation == CuppaElevationLevel.E3) CuppaShape.overlay else CuppaShape.card
    val face = when (elevation) {
        CuppaElevationLevel.E0 -> colors.canvas
        CuppaElevationLevel.E1 -> colors.surface
        CuppaElevationLevel.E2 -> colors.raised
        CuppaElevationLevel.E3 -> colors.overlay
    }
    val layers = when (elevation) {
        CuppaElevationLevel.E0 -> emptyList()
        CuppaElevationLevel.E1 -> CuppaTheme.elevations.e1
        CuppaElevationLevel.E2 -> CuppaTheme.elevations.e2
        CuppaElevationLevel.E3 -> CuppaTheme.elevations.e3
    }
    val radius = if (elevation == CuppaElevationLevel.E3) 28.dp else 16.dp

    Box(
        modifier = modifier.then(
            layers.firstOrNull()?.let { lead ->
                Modifier.shadow(
                    elevation = lead.blur,
                    shape = shape,
                    clip = false,
                    ambientColor = colors.shadowInk,
                    spotColor = colors.shadowInk,
                )
            } ?: Modifier,
        ),
    ) {
        if (elevation != CuppaElevationLevel.E0) {
            GlassBackdropLayer(Modifier.matchParentSize().clip(shape))
        }

        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(shape)
                .background(face)
                .then(
                    if (elevation == CuppaElevationLevel.E0) Modifier
                    else Modifier.border(1.dp, colors.glassLine, shape),
                )
                .drawWithContent {
                    drawContent()
                    if (elevation != CuppaElevationLevel.E0) {
                        // The specular sits inset so it stays inside the corners.
                        val inset = radius.toPx()
                        val y = 0.5.dp.toPx()
                        drawLine(
                            color = colors.glassSpecTop,
                            start = Offset(inset, y),
                            end = Offset(size.width - inset, y),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                },
        )

        Column(content = content)
    }
}
