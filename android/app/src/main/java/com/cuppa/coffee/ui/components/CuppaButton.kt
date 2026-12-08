package com.cuppa.coffee.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.cuppa.coffee.ui.theme.CuppaMotion
import com.cuppa.coffee.ui.theme.CuppaShape
import com.cuppa.coffee.ui.theme.CuppaTarget
import com.cuppa.coffee.ui.theme.CuppaTheme
import com.cuppa.coffee.ui.theme.LocalCuppaIsDark

enum class CuppaButtonVariant { PRIMARY, NEUTRAL, DESTRUCTIVE }

/**
 * Doc 01's control: 48 × 48 minimum, 12/20 padding, the 8-unit control radius,
 * Manrope 600 at 14/20. A pressed button may scale to 0.98 with no reflow; a
 * disabled button loses its elevation and uses `recessed` plus `mutedInk`, and
 * the caller explains why in nearby text.
 *
 * Destructive is error text on a surface face, never permanent red chrome —
 * the confirmation dialog belongs to the caller.
 */
@Composable
fun CuppaButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: CuppaButtonVariant = CuppaButtonVariant.PRIMARY,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val colors = CuppaTheme.colors
    val type = CuppaTheme.type
    val isDark = LocalCuppaIsDark.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()

    val face = when {
        !enabled -> colors.recessed
        variant == CuppaButtonVariant.PRIMARY -> colors.accentFill
        else -> colors.surface
    }
    val contentColor = when {
        !enabled -> colors.mutedInk
        variant == CuppaButtonVariant.PRIMARY -> colors.onAccent
        variant == CuppaButtonVariant.NEUTRAL -> colors.ink
        else -> colors.errorInk
    }
    val lineColor = when {
        !enabled -> colors.hairline
        variant == CuppaButtonVariant.PRIMARY -> Color.Transparent
        variant == CuppaButtonVariant.NEUTRAL -> colors.controlLine
        else -> colors.errorInk
    }
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) CuppaMotion.PRESS_SCALE else 1f,
        animationSpec = androidx.compose.animation.core.tween(CuppaMotion.GESTURE_MS),
        label = "button-press-scale",
    )
    val overlayAlpha = when {
        !enabled || !pressed -> 0f
        isDark -> 0.14f
        else -> 0.12f
    }
    val leadShadow = CuppaTheme.elevations.e1.firstOrNull()

    Box(
        modifier = modifier.then(
            // Doc 01: a 2-unit accentInk focus ring outside the shape, with a
            // 2-unit surface-coloured gap, never clipped.
            if (focused) {
                Modifier
                    .background(colors.surface, CuppaShape.control)
                    .border(2.dp, colors.accentInk, CuppaShape.control)
                    .padding(2.dp)
            } else {
                Modifier
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .then(
                    if (enabled && variant == CuppaButtonVariant.PRIMARY && leadShadow != null) {
                        Modifier.shadow(
                            elevation = leadShadow.blur,
                            shape = CuppaShape.control,
                            clip = false,
                            ambientColor = colors.shadowInk,
                            spotColor = colors.shadowInk,
                        )
                    } else {
                        Modifier
                    },
                )
                .clip(CuppaShape.control)
                .background(face)
                .border(1.dp, lineColor, CuppaShape.control)
                .drawWithContent {
                    drawContent()
                    if (overlayAlpha > 0f) {
                        drawRect(color = colors.ink.copy(alpha = overlayAlpha))
                    }
                }
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .defaultMinSize(minWidth = CuppaTarget.min, minHeight = CuppaTarget.min)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(CuppaTarget.iconToLabel, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                CuppaIcon(icon = icon, tint = contentColor)
            }
            Text(text = text, style = type.control, color = contentColor)
        }
    }
}
