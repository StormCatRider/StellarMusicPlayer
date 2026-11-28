package com.stellar.musicplayer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance

val LocalStellarPalette = staticCompositionLocalOf { Palettes.builtIn.first() }

fun contentColorFor(bg: Color): Color = if (bg.luminance() > 0.5f) Color(0xFF111111) else Color.White

@Composable
fun StellarTheme(palette: StellarPalette, content: @Composable () -> Unit) {
    val scheme = remember(palette) {
        val bg = Color(palette.background)
        val surface = Color(palette.surface)
        val sv = Color(palette.surfaceVariant)
        val primary = Color(palette.primary)
        val secondary = Color(palette.secondary)
        val onBg = Color(palette.onBackground)
        val onSv = Color(palette.onSurfaceVariant)
        val primaryContainer = primary.copy(alpha = 0.22f).compositeOver(surface)
        val secondaryContainer = secondary.copy(alpha = 0.22f).compositeOver(surface)
        if (palette.isDark) darkColorScheme(
            primary = primary, onPrimary = contentColorFor(primary),
            primaryContainer = primaryContainer, onPrimaryContainer = onBg,
            secondary = secondary, onSecondary = contentColorFor(secondary),
            secondaryContainer = secondaryContainer, onSecondaryContainer = onBg,
            tertiary = secondary, onTertiary = contentColorFor(secondary),
            background = bg, onBackground = onBg,
            surface = surface, onSurface = onBg,
            surfaceVariant = sv, onSurfaceVariant = onSv,
            surfaceContainerLowest = bg, surfaceContainerLow = surface, surfaceContainer = surface,
            surfaceContainerHigh = sv, surfaceContainerHighest = sv,
            outline = onSv.copy(alpha = 0.6f), outlineVariant = onSv.copy(alpha = 0.25f),
        ) else lightColorScheme(
            primary = primary, onPrimary = contentColorFor(primary),
            primaryContainer = primaryContainer, onPrimaryContainer = onBg,
            secondary = secondary, onSecondary = contentColorFor(secondary),
            secondaryContainer = secondaryContainer, onSecondaryContainer = onBg,
            tertiary = secondary, onTertiary = contentColorFor(secondary),
            background = bg, onBackground = onBg,
            surface = surface, onSurface = onBg,
            surfaceVariant = sv, onSurfaceVariant = onSv,
            surfaceContainerLowest = Color.White, surfaceContainerLow = surface, surfaceContainer = surface,
            surfaceContainerHigh = sv, surfaceContainerHighest = sv,
            outline = onSv.copy(alpha = 0.6f), outlineVariant = onSv.copy(alpha = 0.25f),
        )
    }
    CompositionLocalProvider(LocalStellarPalette provides palette) {
        MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
    }
}
