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
import androidx.compose.ui.platform.LocalContext
import android.content.Context
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.stellar.musicplayer.data.CoverColor
import com.stellar.musicplayer.data.Settings
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.data.Song
import com.stellar.musicplayer.playback.AudioLevels
import com.stellar.musicplayer.ui.theme.LocalStellarPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Estado del brillo (0..1), actualizado en cada cuadro. Leerlo dentro de draw evita recomposiciones.
 * [intensity] ya combina los estilos elegidos y respeta el límite anti-parpadeo.
 * [low]/[mid]/[high] son los tonos suavizados para el modo "según tonos".
 */
@Stable
class AudioPulse {
    var low by mutableFloatStateOf(0f)
    var mid by mutableFloatStateOf(0f)
    var high by mutableFloatStateOf(0f)
    var intensity by mutableFloatStateOf(0f)
}

val LocalAudioPulse = staticCompositionLocalOf { AudioPulse() }

/** ¿El usuario activó "Quitar animaciones" en Accesibilidad de Android? */
private fun reducedMotion(context: Context): Boolean = runCatching {
    android.provider.Settings.Global.getFloat(
        context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f
    ) == 0f
}.getOrDefault(false)

/**
 * Un solo bucle por app que convierte el audio en brillo:
 * - Respiración: sigue el volumen promedio de ~1–3 s, sube y baja lento.
 * - Pulso suave en golpes: los golpes de bajo encienden un poco y se apagan en ~0.5–1.5 s.
 * - Ola de color: el brillo casi fijo; los tonos (color) fluyen lento.
 * Anti-parpadeo: máximo 3 golpes por segundo y el brillo no puede cambiar
 * más rápido que de 0 a 100 % en 1/3 s (guía WCAG de destellos).
 */
@Composable
fun rememberAudioPulse(enabled: Boolean): AudioPulse {
    val pulse = remember { AudioPulse() }
    val context = LocalContext.current
    LaunchedEffect(enabled) {
        if (!enabled) {
            pulse.low = 0f; pulse.mid = 0f; pulse.high = 0f; pulse.intensity = 0f
            return@LaunchedEffect
        }
        var breath = 0f
        var beatEnv = 0f
        var lastBeatNanos = 0L
        var lastFrame = 0L
        var lastMotionCheck = 0L
        var reduced = reducedMotion(context)

        while (true) {
            val now = withFrameNanos { it }
            val dt = if (lastFrame == 0L) 0.016f else ((now - lastFrame) / 1e9f).coerceIn(0.001f, 0.1f)
            lastFrame = now
            if (now - lastMotionCheck > 2_000_000_000L) {
                reduced = reducedMotion(context)
                lastMotionCheck = now
            }

            val s = SettingsStore.state.value
            val styles = if (reduced) setOf("breath") else s.glowStyles.ifEmpty { setOf("breath") }
            val smooth = if (reduced) 0f else s.glowSmoothness.coerceIn(0f, 1f)
            fun ema(old: Float, new: Float, tau: Float) = old + (new - old) * (1f - exp(-dt / tau))
            fun lerp(a: Float, b: Float) = a + (b - a) * smooth

            val f = AudioLevels.sample()
            val level = f?.level ?: 0f

            // Respiración: promedio lento del volumen
            breath = ema(breath, level, lerp(2.8f, 0.8f))

            // Pulso en golpes: máximo 3 por segundo, subida corta y bajada lenta
            val beat = f?.beat ?: 0f
            if (beat > 0.35f && now - lastBeatNanos > 333_000_000L) {
                beatEnv = maxOf(beatEnv, 0.55f + 0.45f * beat)
                lastBeatNanos = now
            }
            beatEnv = ema(beatEnv, 0f, lerp(1.4f, 0.45f))

            // Tonos (color): más lentos en "ola de color"
            val tauColor = if ("wave" in styles) lerp(3.0f, 1.0f) else lerp(1.2f, 0.35f)
            pulse.low = ema(pulse.low, f?.low ?: 0f, tauColor)
            pulse.mid = ema(pulse.mid, f?.mid ?: 0f, tauColor)
            pulse.high = ema(pulse.high, f?.high ?: 0f, tauColor)

            // Mezcla de estilos
            var target = 0.15f
            var weight = 0f
            if ("breath" in styles) { target += 0.55f * breath; weight += 1f }
            if ("beat" in styles) { target += 0.40f * beatEnv; weight += 1f }
            if ("wave" in styles) { target += 0.30f + 0.10f * breath; weight += 1f }
            if (weight > 1f) target = 0.15f + (target - 0.15f) / (0.6f + 0.4f * weight)
            target = target.coerceIn(0f, 1f)

            // Límite de velocidad: de 0 a 1 en no menos de 1/3 s (menos aún si es "muy suave")
            val maxStep = dt * lerp(1.2f, 3f)
            pulse.intensity += (target - pulse.intensity).coerceIn(-maxStep, maxStep)
        }
    }
    return pulse
}

/** Color de la portada según el criterio elegido en Ajustes (más vivo / más presente / más suave). */
@Composable
fun rememberCoverTint(song: Song?): Color? {
    val isDark = LocalStellarPalette.current.isDark
    val mode = SettingsStore.state.collectAsState().value.coverColorMode
    val art = rememberArtworkBitmap(song, 512)
    val tint by produceState<Color?>(null, art, isDark, mode) {
        value = art?.let { bmp ->
            withContext(Dispatchers.Default) { CoverColor.pick(bmp, isDark, mode)?.let { Color(it) } }
        }
    }
    return tint
}

private val Warm = Color(0xFFFF4D2E)
private val Cool = Color(0xFF2EC8FF)

/** Matiz que buscan los graves (rojo-naranja) y los agudos (azul cian), en grados. */
private const val WarmHue = 15f
private const val CoolHue = 200f

/** Gira [hue] hacia [target] por el camino corto, como máximo [maxDeg] grados. */
private fun rotateToward(hue: Float, target: Float, maxDeg: Float): Float {
    val d = ((target - hue + 540f) % 360f) - 180f
    return (hue + d.coerceIn(-maxDeg, maxDeg) + 360f) % 360f
}

/** Color del brillo según el modo elegido. [level] = intensidad del color ("sober", "vivid", "neon"). */
fun glowColor(mode: String, pulse: AudioPulse, cover: Color, theme: Color, level: String = "sober"): Color = when (mode) {
    "cover" -> cover
    "theme" -> theme
    else -> if (level == "sober") {
        // Sobrio (como antes): graves = cálido, medios = portada, agudos = frío, mezclados en RGB
        val wl = pulse.low + 0.05f
        val wm = pulse.mid + 0.05f
        val wh = pulse.high + 0.05f
        val t = wl + wm + wh
        Color(
            red = (Warm.red * wl + cover.red * wm + Cool.red * wh) / t,
            green = (Warm.green * wl + cover.green * wm + Cool.green * wh) / t,
            blue = (Warm.blue * wl + cover.blue * wm + Cool.blue * wh) / t,
        )
    } else {
        // Vivo / neón: los tonos son vecinos de la portada (graves = más cálido, agudos = más frío)
        // y se mezclan por matiz, así nunca se vuelven grises.
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(cover.toArgb(), hsl)
        val span = if (level == "neon") 55f else 40f
        val hues = floatArrayOf(rotateToward(hsl[0], WarmHue, span), hsl[0], rotateToward(hsl[0], CoolHue, span))
        val ws = floatArrayOf(pulse.low + 0.05f, pulse.mid + 0.05f, pulse.high + 0.05f)
        var x = 0f; var y = 0f
        for (i in 0..2) {
            val r = Math.toRadians(hues[i].toDouble())
            x += ws[i] * cos(r).toFloat(); y += ws[i] * sin(r).toFloat()
        }
        hsl[0] = ((Math.toDegrees(atan2(y, x).toDouble()).toFloat()) + 360f) % 360f
        Color(ColorUtils.HSLToColor(hsl))
    }
}

private fun intensity(pulse: AudioPulse, settings: Settings): Float =
    (pulse.intensity * settings.glowIntensity).coerceIn(0f, 1f)

/** Curva de la luz: en vivo/neón los valores medios brillan más, pero apagado sigue siendo 0. */
private fun lightCurve(inten: Float, level: String): Float = when (level) {
    "neon" -> inten.pow(0.55f)
    "vivid" -> inten.pow(0.75f)
    else -> inten
}

private fun DrawScope.drawEdges(color: Color, inten: Float, maxWidthPx: Float, blend: BlendMode = BlendMode.SrcOver) {
    val w = maxWidthPx * (0.35f + 0.65f * inten)
    val c = color.copy(alpha = (0.95f * inten).coerceIn(0f, 1f))
    val t = Color.Transparent
    drawRect(Brush.verticalGradient(listOf(c, t), startY = 0f, endY = w), size = Size(size.width, w), blendMode = blend)
    drawRect(
        Brush.verticalGradient(listOf(t, c), startY = size.height - w, endY = size.height),
        topLeft = Offset(0f, size.height - w), size = Size(size.width, w), blendMode = blend,
    )
    drawRect(Brush.horizontalGradient(listOf(c, t), startX = 0f, endX = w), size = Size(w, size.height), blendMode = blend)
    drawRect(
        Brush.horizontalGradient(listOf(t, c), startX = size.width - w, endX = size.width),
        topLeft = Offset(size.width - w, 0f), size = Size(w, size.height), blendMode = blend,
    )
}

/** Color de luz (bordes, halo de la portada, vinilo) según la intensidad del color elegida. */
@Composable
fun rememberGlowTint(tint: Color?): Color? {
    val isDark = LocalStellarPalette.current.isDark
    val level = SettingsStore.state.collectAsState().value.colorVividness
    return remember(tint, isDark, level) {
        tint?.let { Color(CoverColor.glow(it.toArgb(), isDark, level)) }
    }
}

/**
 * Fondo de Stellar: degradado del color de la portada y, si el fondo animado está activo,
 * brillo que pulsa con la música (todo el fondo y/o bordes).
 */
@Composable
fun Modifier.musicBackground(tint: Color?, allowFill: Boolean = true): Modifier {
    val settings by SettingsStore.state.collectAsState()
    val pulse = LocalAudioPulse.current
    val isDark = LocalStellarPalette.current.isDark
    val bg = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val animated = settings.animatedBg && !settings.hifiMode
    val level = settings.colorVividness
    val sober = level == "sober"
    val neon = level == "neon"
    val cover = rememberGlowTint(tint) ?: primary
    val staticTint = remember(tint, isDark, level) {
        tint?.let { Color(CoverColor.background(it.toArgb(), isDark, level)) }
    }
    val staticTop = if (settings.coverTint && staticTint != null) staticTint else bg
    val staticStop = when (level) { "neon" -> 0.95f; "vivid" -> 0.88f; else -> 0.8f }
    val edgePx = with(androidx.compose.ui.platform.LocalDensity.current) { 34.dp.toPx() }
    // En tema oscuro la luz se suma como luz real (Screen); en tema claro se pinta normal.
    val edgeBlend = if (!sober && isDark) BlendMode.Screen else BlendMode.SrcOver

    return this.drawWithContent {
        if (allowFill) {
            drawRect(bg)
            if (animated && settings.glowFill) {
                val inten = lightCurve(intensity(pulse, settings), level)
                val raw = glowColor(settings.animatedColorMode, pulse, cover, primary, level)
                // Lleva texto encima: se aviva, pero con la luminancia limitada para que se lea
                val c = if (sober) raw else Color(CoverColor.background(raw.toArgb(), isDark, level, strong = true))
                val (base, gain, stop, radial) = when (level) {
                    "neon" -> floatArrayOf(0.55f, 0.45f, 1.0f, 0.8f)
                    "vivid" -> floatArrayOf(0.45f, 0.50f, 0.92f, 0.65f)
                    else -> floatArrayOf(0.35f, 0.55f, 0.85f, 0.5f)
                }
                drawRect(Brush.verticalGradient(0f to c.copy(alpha = (base + gain * inten).coerceAtMost(1f)), stop to bg))
                drawRect(
                    Brush.radialGradient(
                        listOf(c.copy(alpha = (radial * inten).coerceAtMost(1f)), Color.Transparent),
                        center = Offset(size.width / 2, size.height),
                        radius = size.width * (if (neon) 1.3f else 1.1f),
                    )
                )
            } else {
                drawRect(Brush.verticalGradient(0f to staticTop, staticStop to bg))
            }
        }
        drawContent()
        if (animated && settings.glowEdges) {
            drawEdges(
                glowColor(settings.animatedColorMode, pulse, cover, primary, level),
                lightCurve(intensity(pulse, settings), level),
                edgePx,
                edgeBlend,
            )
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
