package com.cuppa.coffee.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/**
 * Doc 01 is the design authority, so the tokens live in `CuppaColors` rather
 * than in Material's generated palette. The `MaterialTheme` below exists only
 * so stock Material components stay legible; it is derived from the tokens and
 * never the other way round. No dynamic wallpaper colour, no tonal elevation.
 */
@Composable
fun CuppaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkCuppaColors else LightCuppaColors
    val elevations = if (darkTheme) DarkElevations else LightElevations

    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = colors.accentFill,
            onPrimary = colors.onAccent,
            secondary = colors.accentInk,
            onSecondary = colors.onAccent,
            background = colors.canvas,
            onBackground = colors.ink,
            surface = colors.surface,
            onSurface = colors.ink,
            surfaceVariant = colors.recessed,
            onSurfaceVariant = colors.secondaryInk,
            surfaceContainer = colors.surface,
            surfaceContainerHigh = colors.raised,
            surfaceContainerHighest = colors.raised,
            surfaceContainerLow = colors.canvas,
            surfaceContainerLowest = colors.canvas,
            outline = colors.controlLine,
            outlineVariant = colors.hairline,
            error = colors.errorInk,
            onError = colors.canvas,
            scrim = colors.modalWash,
            // Doc 01 forbids Material tonal elevation: no tint on any surface.
            surfaceTint = Color.Transparent,
        )
    } else {
        lightColorScheme(
            primary = colors.accentFill,
            onPrimary = colors.onAccent,
            secondary = colors.accentInk,
            onSecondary = colors.onAccent,
            background = colors.canvas,
            onBackground = colors.ink,
            surface = colors.surface,
            onSurface = colors.ink,
            surfaceVariant = colors.recessed,
            onSurfaceVariant = colors.secondaryInk,
            surfaceContainer = colors.surface,
            surfaceContainerHigh = colors.raised,
            surfaceContainerHighest = colors.raised,
            surfaceContainerLow = colors.canvas,
            surfaceContainerLowest = colors.canvas,
            outline = colors.controlLine,
            outlineVariant = colors.hairline,
            error = colors.errorInk,
            onError = colors.canvas,
            scrim = colors.modalWash,
            surfaceTint = Color.Transparent,
        )
    }

    val type = cuppaType(LocalCuppaWidth.current)

    CompositionLocalProvider(
        LocalCuppaColors provides colors,
        LocalCuppaElevations provides elevations,
        LocalCuppaIsDark provides darkTheme,
        LocalCuppaType provides type,
        LocalCuppaSpacing provides cuppaSpacing(LocalCuppaWidth.current),
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography(
                bodyLarge = type.body,
                labelLarge = type.control,
                labelSmall = type.meta,
                titleLarge = type.cardTitle,
            ),
            shapes = androidx.compose.material3.Shapes(
                extraSmall = CuppaShape.control,
                small = CuppaShape.control,
                medium = CuppaShape.card,
                large = CuppaShape.featured,
                extraLarge = CuppaShape.overlay,
            ),
            content = content,
        )
    }
}

/**
 * Supplies the width-derived metrics together, so type and spacing can never
 * disagree with the layout. The shell calls this from `BoxWithConstraints`;
 * a composable previewed outside the shell keeps the compact defaults.
 */
@Composable
fun ProvideCuppaMetrics(width: CuppaWidth, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalCuppaWidth provides width,
        LocalCuppaType provides cuppaType(width),
        LocalCuppaSpacing provides cuppaSpacing(width),
        content = content,
    )
}

object CuppaTheme {
    val colors: CuppaColors
        @Composable @ReadOnlyComposable get() = LocalCuppaColors.current

    val elevations: CuppaElevation
        @Composable @ReadOnlyComposable get() = LocalCuppaElevations.current

    val type: CuppaType
        @Composable @ReadOnlyComposable get() = LocalCuppaType.current

    val spacing: CuppaSpacing
        @Composable @ReadOnlyComposable get() = LocalCuppaSpacing.current

    val width: CuppaWidth
        @Composable @ReadOnlyComposable get() = LocalCuppaWidth.current
}
