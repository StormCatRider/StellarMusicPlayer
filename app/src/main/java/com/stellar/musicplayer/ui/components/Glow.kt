package com.stellar.musicplayer.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import com.stellar.musicplayer.data.Settings
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.data.Song
import com.stellar.musicplayer.playback.AudioLevels
import com.stellar.musicplayer.ui.theme.LocalStellarPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

/** Estado del pulso de audio (0..1), actualizado en cada cuadro. Leerlo en draw evita recomposiciones. */
@Stable
class AudioPulse {
    var low by mutableFloatStateOf(0f)
    var mid by mutableFloatStateOf(0f)
    var high by mutableFloatStateOf(0f)
    var level by mutableFloatStateOf(0f)
    var beat by mutableFloatStateOf(0f)
}

val LocalAudioPulse = staticCompositionLocalOf { AudioPulse() }

/** Un solo bucle por app: lee los niveles de audio y los suaviza. */
@Composable
fun rememberAudioPulse(enabled: Boolean): AudioPulse {
    val pulse = remember { AudioPulse() }
    LaunchedEffect(enabled) {
        if (!enabled) {
            pulse.low = 0f; pulse.mid = 0f; pulse.high = 0f; pulse.level = 0f; pulse.beat = 0f
            return@LaunchedEffect
        }
        fun smooth(old: Float, new: Float) = if (new > old) old + (new - old) * 0.55f else old + (new - old) * 0.12f
        while (true) {
            withFrameNanos { }
            val f = AudioLevels.sample()
            pulse.low = smooth(pulse.low, f?.low ?: 0f)
            pulse.mid = smooth(pulse.mid, f?.mid ?: 0f)
            pulse.high = smooth(pulse.high, f?.high ?: 0f)
            pulse.level = smooth(pulse.level, f?.level ?: 0f)
            pulse.beat = max(f?.beat ?: 0f, pulse.beat * 0.86f)
        }
    }
    return pulse
}

/** Color dominante de la portada (oscuro o claro según el tema). */
@Composable
fun rememberCoverTint(song: Song?): Color? {
    val isDark = LocalStellarPalette.current.isDark
    val art = rememberArtworkBitmap(song, 512)
    val tint by produceState<Color?>(null, art, isDark) {
        value = art?.let { bmp ->
            withContext(Dispatchers.Default) {
                val p = Palette.from(bmp).maximumColorCount(16).generate()
                val sw = if (isDark) p.darkVibrantSwatch ?: p.vibrantSwatch ?: p.dominantSwatch
                else p.lightVibrantSwatch ?: p.lightMutedSwatch ?: p.dominantSwatch
                sw?.rgb?.let { Color(it) }
            }
        }
    }
    return tint
}

private val Warm = Color(0xFFFF4D2E)
private val Cool = Color(0xFF2EC8FF)

/** Color del brillo según el modo elegido. */
fun glowColor(mode: String, pulse: AudioPulse, cover: Color, theme: Color): Color = when (mode) {
    "cover" -> cover
    "theme" -> theme
    else -> {
        // Graves = cálido, medios = portada, agudos = frío
        val wl = pulse.low + 0.05f
        val wm = pulse.mid + 0.05f
        val wh = pulse.high + 0.05f
        val t = wl + wm + wh
        Color(
            red = (Warm.red * wl + cover.red * wm + Cool.red * wh) / t,
            green = (Warm.green * wl + cover.green * wm + Cool.green * wh) / t,
            blue = (Warm.blue * wl + cover.blue * wm + Cool.blue * wh) / t,
        )
    }
}

private fun intensity(pulse: AudioPulse, settings: Settings): Float =
    ((0.12f + 0.88f * (0.55f * pulse.level + 0.45f * pulse.beat)) * settings.glowIntensity).coerceIn(0f, 1f)

private fun DrawScope.drawEdges(color: Color, inten: Float, maxWidthPx: Float) {
    val w = maxWidthPx * (0.35f + 0.65f * inten)
    val c = color.copy(alpha = (0.95f * inten).coerceIn(0f, 1f))
    val t = Color.Transparent
    drawRect(Brush.verticalGradient(listOf(c, t), startY = 0f, endY = w), size = Size(size.width, w))
    drawRect(
        Brush.verticalGradient(listOf(t, c), startY = size.height - w, endY = size.height),
        topLeft = Offset(0f, size.height - w), size = Size(size.width, w),
    )
    drawRect(Brush.horizontalGradient(listOf(c, t), startX = 0f, endX = w), size = Size(w, size.height))
    drawRect(
        Brush.horizontalGradient(listOf(t, c), startX = size.width - w, endX = size.width),
        topLeft = Offset(size.width - w, 0f), size = Size(w, size.height),
    )
}

/**
 * Fondo de Stellar: degradado del color de la portada y, si el fondo animado está activo,
 * brillo que pulsa con la música (todo el fondo y/o bordes).
 */
@Composable
fun Modifier.musicBackground(tint: Color?, allowFill: Boolean = true): Modifier {
    val settings by SettingsStore.state.collectAsState()
    val pulse = LocalAudioPulse.current
    val bg = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val animated = settings.animatedBg && !settings.hifiMode
    val cover = tint ?: primary
    val staticTop = if (settings.coverTint && tint != null) tint else bg
    val edgePx = with(androidx.compose.ui.platform.LocalDensity.current) { 34.dp.toPx() }

    return this.drawWithContent {
        if (allowFill) {
            drawRect(bg)
            if (animated && settings.glowFill) {
                val inten = intensity(pulse, settings)
                val c = glowColor(settings.animatedColorMode, pulse, cover, primary)
                drawRect(Brush.verticalGradient(0f to c.copy(alpha = (0.35f + 0.55f * inten).coerceAtMost(1f)), 0.85f to bg))
                drawRect(
                    Brush.radialGradient(
                        listOf(c.copy(alpha = 0.5f * inten), Color.Transparent),
                        center = Offset(size.width / 2, size.height),
                        radius = size.width * 1.1f,
                    )
                )
            } else {
                drawRect(Brush.verticalGradient(0f to staticTop, 0.8f to bg))
            }
        }
        drawContent()
        if (animated && settings.glowEdges) {
            drawEdges(glowColor(settings.animatedColorMode, pulse, cover, primary), intensity(pulse, settings), edgePx)
        }
    }
}

/** Solo bordes brillantes (para el mini reproductor). */
@Composable
fun Modifier.musicEdgeGlow(tint: Color?): Modifier {
    val settings by SettingsStore.state.collectAsState()
    val pulse = LocalAudioPulse.current
    val primary = MaterialTheme.colorScheme.primary
    val animated = settings.animatedBg && !settings.hifiMode && settings.glowEdges
    val edgePx = with(androidx.compose.ui.platform.LocalDensity.current) { 10.dp.toPx() }
    if (!animated) return this
    return this.drawWithContent {
        drawContent()
        drawEdges(glowColor(settings.animatedColorMode, pulse, tint ?: primary, primary), intensity(pulse, settings), edgePx)
    }
}
