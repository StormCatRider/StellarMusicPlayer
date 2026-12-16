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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.stellar.musicplayer.data.CoverColor
import com.stellar.musicplayer.data.CoverKind
import android.graphics.Bitmap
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
    /**
     * Promedio lento (~5 s) de cada banda. Sirve para ver qué banda está "por encima de lo normal"
     * en esta canción: así los tonos se notan aunque la mezcla de graves/medios/agudos casi no cambie.
     */
    var lowAvg by mutableFloatStateOf(0f)
    var midAvg by mutableFloatStateOf(0f)
    var highAvg by mutableFloatStateOf(0f)
    var intensity by mutableFloatStateOf(0f)
    /** 1 = sonando, 0 = en pausa (con fundido). La Adaptativa se apaga en pausa. */
    var play by mutableFloatStateOf(1f)
    /** Carrera (Adaptativa): desplazamiento de los colores alrededor del borde, 0..1 = una vuelta. */
    var race by mutableFloatStateOf(0f)
    /** Reloj (s) que avanza mientras suena: para que las manchas floten. */
    var time by mutableFloatStateOf(0f)
}

val LocalAudioPulse = staticCompositionLocalOf { AudioPulse() }

/** ¿El usuario activó "Quitar animaciones" en Accesibilidad de Android? */
internal fun reducedMotion(context: Context): Boolean = runCatching {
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
fun rememberAudioPulse(enabled: Boolean, isPlaying: Boolean = true): AudioPulse {
    val pulse = remember { AudioPulse() }
    val context = LocalContext.current
    val playing by androidx.compose.runtime.rememberUpdatedState(isPlaying)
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

            // Pausa: la luz se apaga suave (~0.4 s); al reanudar vuelve igual
            pulse.play = ema(pulse.play, if (playing) 1f else 0f, 0.4f)
            if (playing) pulse.time += dt
            // Carrera: una vuelta cada ~4–30 s según la velocidad
            if ("race" in styles && playing) {
                val rps = 0.035f + 0.22f * s.adaptiveSpeed.coerceIn(0f, 1f)
                pulse.race = (pulse.race + dt * rps) % 1f
            }

            // Respiración: promedio lento del volumen
            breath = ema(breath, level, lerp(2.8f, 0.8f))

            // Pulso en golpes: máximo 3 por segundo, subida corta y bajada lenta
            val beat = f?.beat ?: 0f
            if (beat > 0.35f && now - lastBeatNanos > 333_000_000L) {
                beatEnv = maxOf(beatEnv, 0.55f + 0.45f * beat)
                lastBeatNanos = now
            }
            beatEnv = ema(beatEnv, 0f, lerp(1.4f, 0.45f))

            // Tonos (color): más lentos en "ola de color"; con "pulso en golpes" cambian al ritmo
            val tauColor = when {
                "wave" in styles -> lerp(3.0f, 1.0f)
                "beat" in styles -> lerp(0.5f, 0.18f)
                else -> lerp(1.2f, 0.35f)
            }
            pulse.low = ema(pulse.low, f?.low ?: 0f, tauColor)
            pulse.mid = ema(pulse.mid, f?.mid ?: 0f, tauColor)
            pulse.high = ema(pulse.high, f?.high ?: 0f, tauColor)
            if (playing) {
                pulse.lowAvg = ema(pulse.lowAvg, pulse.low, 5f)
                pulse.midAvg = ema(pulse.midAvg, pulse.mid, 5f)
                pulse.highAvg = ema(pulse.highAvg, pulse.high, 5f)
            }

            // Mezcla de estilos
            var target = 0.15f
            var weight = 0f
            if ("breath" in styles) { target += 0.55f * breath; weight += 1f }
            if ("beat" in styles) { target += 0.40f * beatEnv; weight += 1f }
            if ("wave" in styles) { target += 0.30f + 0.10f * breath; weight += 1f }
            if ("still" in styles) { target += 0.60f; weight += 1f }
            if ("race" in styles) { target += 0.55f + 0.10f * breath; weight += 1f }
            if (weight > 1f) target = 0.15f + (target - 0.15f) / (0.6f + 0.4f * weight)
            target = target.coerceIn(0f, 1f)

            // Límite de velocidad: de 0 a 1 en no menos de 1/3 s (menos aún si es "muy suave")
            val maxStep = dt * lerp(1.2f, 3f)
            pulse.intensity += (target - pulse.intensity).coerceIn(-maxStep, maxStep)
        }
    }
    return pulse
}

/**
 * Pulso para la vista previa de Aspecto: si hay música sonando copia el pulso real; si no,
 * simula una respiración suave para que se vea el efecto mientras mueves los ajustes.
 */
@Composable
fun rememberPreviewPulse(real: AudioPulse): AudioPulse {
    val demo = remember { AudioPulse() }
    LaunchedEffect(real) {
        var last = 0L
        var t = 0f
        while (true) {
            val now = withFrameNanos { it }
            val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceIn(0.001f, 0.1f)
            last = now
            if (real.play > 0.5f && real.intensity > 0.02f) {
                demo.intensity = real.intensity; demo.low = real.low; demo.mid = real.mid; demo.high = real.high
                demo.play = 1f; demo.race = real.race; demo.time = real.time
            } else {
                t += dt
                val s = SettingsStore.state.value
                demo.intensity = 0.6f + 0.25f * sin(t * 1.5f)
                demo.low = 0.5f + 0.45f * sin(t * 2.2f)
                demo.mid = 0.5f + 0.45f * sin(t * 1.3f + 1f)
                demo.high = 0.5f + 0.45f * sin(t * 1.8f + 2f)
                demo.play = 1f
                demo.time += dt
                if ("race" in s.glowStyles) demo.race = (demo.race + dt * (0.035f + 0.22f * s.adaptiveSpeed)) % 1f
            }
        }
    }
    return demo
}

/**
 * Color de la portada y su tipo.
 * - [tint]: color para la luz y el fondo. En portadas negras, grises o metálicas es el acento
 *   (título, logo) o plata/oro: va al halo, los bordes y el vinilo.
 * - [kind]: con color, negra, neutra o metálica (ver [CoverColor.classify]).
 * - [base]: el negro o gris real de la portada (solo si no es de color).
 */
class CoverInfo(val tint: Color?, val kind: CoverKind = CoverKind.COLOR, val base: Color? = null) {
    val neutral: Boolean get() = kind != CoverKind.COLOR
}

/** Analiza una portada: color según el criterio elegido y, si está activo, si es negra, gris o metálica. */
fun coverInfoOf(bmp: Bitmap, isDark: Boolean, mode: String, detect: Boolean): CoverInfo {
    val pick = CoverColor.pick(bmp, isDark, mode)?.let { Color(it) }
    if (!detect) return CoverInfo(pick)
    val a = CoverColor.classify(bmp)
    if (a.kind == CoverKind.COLOR) return CoverInfo(pick)
    return CoverInfo(CoverColor.lightFor(a)?.let { Color(it) } ?: pick, a.kind, a.base?.let { Color(it) })
}

/** Color y tipo de la portada de [song] (más vivo / más presente / más suave, y detección de neutras). */
@Composable
fun rememberCoverInfo(song: Song?): CoverInfo? = rememberCoverInfoFor(rememberArtworkBitmap(song, 512))

/** Igual que [rememberCoverInfo], para una imagen suelta (portada de ejemplo de la vista previa). */
@Composable
fun rememberCoverInfoFor(art: Bitmap?): CoverInfo? {
    val isDark = LocalStellarPalette.current.isDark
    val settings = SettingsStore.state.collectAsState().value
    val mode = settings.coverColorMode
    val detect = settings.detectNeutralCovers
    val info by produceState<CoverInfo?>(null, art, isDark, mode, detect) {
        value = art?.let { bmp -> withContext(Dispatchers.Default) { coverInfoOf(bmp, isDark, mode, detect) } }
    }
    return info
}

/** Color de la portada (para quien solo necesita el color: mini reproductor, etc.). */
@Composable
fun rememberCoverTint(song: Song?): Color? = rememberCoverInfo(song)?.tint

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
/**
 * Peso de cada banda (graves, medios, agudos) para los tonos.
 * [contrast] = 0: como siempre (volumen de cada banda). Más alto: cuenta qué tan por encima de su
 * promedio va cada banda y exagera la diferencia, así la banda que "manda" se nota mucho más.
 */
fun toneWeights(pulse: AudioPulse, contrast: Float = 0f): FloatArray {
    if (contrast <= 0f) return floatArrayOf(pulse.low + 0.05f, pulse.mid + 0.05f, pulse.high + 0.05f)
    val rel = floatArrayOf(
        pulse.low / (pulse.lowAvg + 0.03f),
        pulse.mid / (pulse.midAvg + 0.03f),
        pulse.high / (pulse.highAvg + 0.03f),
    )
    val k = contrast.coerceIn(0f, 1f)
    val exp = 1f + 4f * k
    val mx = maxOf(rel[0], rel[1], rel[2], 0.001f)
    return FloatArray(3) { i ->
        // Mezcla entre el peso de siempre y el relativo exagerado
        val plain = arrayOf(pulse.low, pulse.mid, pulse.high)[i] + 0.05f
        val boosted = (rel[i] / mx).coerceIn(0f, 1f).pow(exp) + 0.02f
        plain * (1f - k) + boosted * k
    }
}

fun glowColor(
    mode: String, pulse: AudioPulse, cover: Color, theme: Color, level: String = "sober", contrast: Float = 0f,
    /** Giro máximo del matiz en grados (vivo/neón). null = el de siempre según la intensidad. */
    spanDeg: Float? = null,
): Color = when (mode) {
    "cover", "adaptive" -> cover
    "theme" -> theme
    else -> if (level == "sober") {
        // Sobrio (como antes): graves = cálido, medios = portada, agudos = frío, mezclados en RGB
        val w = toneWeights(pulse, contrast)
        val wl = w[0]
        val wm = w[1]
        val wh = w[2]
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
        // Con más contraste, los tonos se alejan más del color de la portada (hasta ~2×)
        val span = spanDeg ?: ((if (level == "neon") 55f else 40f) * (1f + contrast.coerceIn(0f, 1f)))
        val hues = floatArrayOf(rotateToward(hsl[0], WarmHue, span), hsl[0], rotateToward(hsl[0], CoolHue, span))
        val ws = toneWeights(pulse, contrast)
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

/**
 * Luz en los bordes que sigue las esquinas redondeadas de la pantalla (o de la tarjeta):
 * anillos concéntricos que se desvanecen hacia adentro, en vez de cuatro rectángulos.
 * [corners] = radios en px (arriba-izq, arriba-der, abajo-der, abajo-izq).
 */
private fun DrawScope.drawEdges(
    color: Color, inten: Float, maxWidthPx: Float, corners: FloatArray, blend: BlendMode = BlendMode.SrcOver,
) {
    val w = maxWidthPx * (0.35f + 0.65f * inten)
    glowRings(SolidColor(color), (0.95f * inten).coerceIn(0f, 1f), w, corners, blend)
}

/** Dibuja anillos que se desvanecen: hacia adentro del área ([outward] = false) o hacia afuera de [rect]. */
internal fun DrawScope.glowRings(
    brush: Brush,
    alpha: Float,
    widthPx: Float,
    corners: FloatArray,
    blend: BlendMode = BlendMode.SrcOver,
    rect: Rect = Rect(Offset.Zero, size),
    outward: Boolean = false,
    rings: Int = 12,
    pathEffect: PathEffect? = null,
) {
    if (alpha <= 0.003f || widthPx <= 0.5f) return
    val step = widthPx / rings
    // Lo que queda entre la curva y la esquina también se ilumina: si la pantalla es más cuadrada
    // de lo que dice el teléfono no queda un hueco, y si es redondeada ese pedazo no se ve.
    if (!outward && pathEffect == null && corners.any { it > 0f }) {
        fun cr(i: Int) = CornerRadius(corners[i], corners[i])
        val outside = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(rect)
            addRoundRect(RoundRect(rect, cr(0), cr(1), cr(2), cr(3)))
        }
        drawPath(outside, brush, alpha = alpha.coerceIn(0f, 1f), blendMode = blend)
    }
    for (k in 0 until rings) {
        val d = (k + 0.5f) * step
        val r = if (outward) rect.inflate(d) else rect.deflate(d)
        if (r.width <= 0f || r.height <= 0f) break
        fun cr(i: Int) = (if (outward) corners[i] + d else corners[i] - d).coerceAtLeast(0f).let { CornerRadius(it, it) }
        val path = Path().apply { addRoundRect(RoundRect(r, cr(0), cr(1), cr(2), cr(3))) }
        val t = k / rings.toFloat()
        val a = alpha * (1f - t).pow(1.7f)
        drawPath(path, brush, alpha = a.coerceIn(0f, 1f), style = Stroke(width = step * 1.2f, pathEffect = pathEffect), blendMode = blend)
    }
}

/**
 * Radios de las esquinas de la pantalla, en px; 0 = pantalla cuadrada.
 * Android 12+: los que reporta la ventana. Android 10 y 11: los que el fabricante puso en el sistema.
 */
@Stable
class ScreenCorners(private val view: android.view.View) {
    private var cached: FloatArray? = null
    private var tries = 0
    fun get(): FloatArray {
        cached?.let { return it }
        val out = systemCorners()
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            val ins = view.rootWindowInsets
            if (ins == null) {
                if (++tries > 120) cached = out
                return out
            }
            val pos = intArrayOf(
                android.view.RoundedCorner.POSITION_TOP_LEFT, android.view.RoundedCorner.POSITION_TOP_RIGHT,
                android.view.RoundedCorner.POSITION_BOTTOM_RIGHT, android.view.RoundedCorner.POSITION_BOTTOM_LEFT,
            )
            for (i in 0..3) out[i] = ins.getRoundedCorner(pos[i])?.radius?.toFloat() ?: 0f
        }
        cached = out
        return out
    }

    /** Medidas internas de Android ("rounded_corner_radius…"). Si el fabricante no las puso, es cuadrada. */
    private fun systemCorners(): FloatArray {
        val res = android.content.res.Resources.getSystem()
        fun dimen(name: String): Float = runCatching {
            val id = res.getIdentifier(name, "dimen", "android")
            if (id != 0) res.getDimensionPixelSize(id).toFloat() else 0f
        }.getOrDefault(0f)
        val all = dimen("rounded_corner_radius")
        val top = dimen("rounded_corner_radius_top").takeIf { it > 0f } ?: all
        val bottom = dimen("rounded_corner_radius_bottom").takeIf { it > 0f } ?: all
        return floatArrayOf(top, top, bottom, bottom)
    }
}

@Composable
fun rememberScreenCorners(): ScreenCorners {
    val view = LocalView.current
    // Se vuelve a medir si cambia la ventana (girar, plegar, pantalla dividida)
    val config = LocalConfiguration.current
    return remember(view, config) { ScreenCorners(view) }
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
fun Modifier.musicBackground(
    tint: Color?,
    allowFill: Boolean = true,
    /** Vista previa: escala de los grosores de luz y esquinas propias (px). */
    scale: Float = 1f,
    cornersPx: FloatArray? = null,
    /** Tipo de portada: las negras, grises y metálicas llevan su propio fondo. */
    info: CoverInfo? = null,
): Modifier {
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
    val density = androidx.compose.ui.platform.LocalDensity.current
    val edgePx = with(density) { 34.dp.toPx() } * scale
    val adaptive = settings.adaptiveOn()
    val light = LocalAdaptiveLight.current
    val corners = rememberScreenCorners()
    val adaptiveEdgePx = with(density) { (18.dp + 40.dp * settings.adaptiveSize).toPx() } * scale
    val ledDotPx = with(density) { 3.dp.toPx() } * scale
    // En tema oscuro la luz se suma como luz real (Screen); en tema claro se pinta normal.
    val edgeBlend = if (!sober && isDark) BlendMode.Screen else BlendMode.SrcOver
    val neutralKind = if (info != null && info.neutral) info.kind else null
    val neutralBase = info?.base
    val neutralFx = remember(neutralKind, neutralBase, isDark, level, bg) {
        neutralKind?.let { NeutralFill.of(it, neutralBase, isDark, level, bg) }
    }

    return this.drawWithContent {
        // Adaptativa: brillo × pausa (en pausa la luz se apaga)
        val adaptiveInten = if (adaptive) lightCurve(intensity(pulse, settings), level) * pulse.play else 0f
        if (allowFill) {
            drawRect(bg)
            if (neutralFx != null) {
                // Portada negra, gris o metálica: su propio fondo (el acento queda en halo y bordes)
                val moving = (animated || adaptive) && settings.glowFill
                val inten = if (moving) lightCurve(intensity(pulse, settings), level) * (if (adaptive) pulse.play else 1f) else 0f
                drawNeutralFill(neutralFx, moving, inten, pulse, cover, staticStop, isDark)
            } else if (adaptive && settings.glowFill && light.ready) {
                drawAdaptiveFill(
                    light, settings.adaptiveFills, pulse.race, adaptiveInten, pulse.low, pulse.time,
                    settings.adaptiveSpeed, bg, isDark, level,
                    tones = if (settings.adaptiveTones) {
                        ToneFx(
                            settings.adaptiveTonesMode, settings.adaptiveTonesMix, pulse, level, primary,
                            vivid = settings.adaptiveTonesVivid, span = settings.adaptiveTonesSpan, isDark = isDark,
                        )
                    } else null,
                )
            } else if (animated && settings.glowFill) {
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
        if (adaptive && settings.glowEdges && (settings.adaptiveEdgeColor != "zones" || neutralKind != null)) {
            // Adaptativa con bordes de un solo color (portada / tema) o según tonos.
            // En portadas neutras las zonas serían grises: los bordes toman el acento.
            val edgeMode = if (settings.adaptiveEdgeColor == "zones") "cover" else settings.adaptiveEdgeColor
            drawEdges(
                glowColor(edgeMode, pulse, cover, primary, level),
                adaptiveInten,
                edgePx,
                cornersPx ?: corners.get(),
                edgeBlend,
            )
        } else if (adaptive && settings.glowEdges && light.ready) {
            drawAdaptiveEdges(
                light.zones(), pulse.race, settings.adaptiveLook == "led", adaptiveInten,
                adaptiveEdgePx, cornersPx ?: corners.get(), edgeBlend, ledDotPx,
            )
        } else if (animated && settings.glowEdges) {
            drawEdges(
                glowColor(settings.animatedColorMode, pulse, cover, primary, level),
                lightCurve(intensity(pulse, settings), level),
                edgePx,
                cornersPx ?: corners.get(),
                edgeBlend,
            )
        }
    }
}

/**
 * Colores ya calculados del fondo de una portada neutra (se calculan una vez, no en cada cuadro).
 * - Negra: su negro real en todo el fondo (en tema claro, un gris oscuro legible).
 * - Gris: degradado de su gris real.
 * - Metal: bandas de sombra, medio tono y brillo (plata fría u oro cálido), con la
 *   luminancia limitada para que el texto se siga leyendo.
 */
class NeutralFill(
    val kind: CoverKind,
    val top: Color,
    val bottom: Color,
    val shadow: Color = top,
    val mid: Color = top,
    val highlight: Color = top,
) {
    companion object {
        fun of(kind: CoverKind, base: Color?, isDark: Boolean, level: String, bg: Color): NeutralFill {
            val b = (base ?: Color(0xFF808080)).toArgb()
            return when (kind) {
                CoverKind.DARK -> if (isDark) NeutralFill(
                    kind,
                    top = Color(CoverColor.capLuminance(b, 0.012)),
                    bottom = Color(CoverColor.capLuminance(b, 0.002)),
                ) else NeutralFill(kind, top = Color(CoverColor.floorLuminance(CoverColor.capLuminance(b, 0.45), 0.45)), bottom = bg)
                CoverKind.METAL_SILVER, CoverKind.METAL_GOLD -> {
                    val gold = kind == CoverKind.METAL_GOLD
                    val hue = if (gold) 43f else 215f
                    val sat = if (gold) 0.50f else 0.08f
                    // Luminancias (WCAG): en oscuro el brillo no pasa de ~0.22 (texto blanco legible)
                    val (sh, md, hi) = if (isDark) {
                        when (level) { "sober" -> Triple(0.010, 0.040, 0.13); "neon" -> Triple(0.012, 0.060, 0.24); else -> Triple(0.012, 0.055, 0.21) }
                    } else Triple(0.42, 0.58, 0.88)
                    NeutralFill(
                        kind,
                        top = Color(CoverColor.withLuminance(hue, sat, md)),
                        bottom = Color(CoverColor.withLuminance(hue, sat, sh)),
                        shadow = Color(CoverColor.withLuminance(hue, sat, sh)),
                        mid = Color(CoverColor.withLuminance(hue, sat, md)),
                        highlight = Color(CoverColor.withLuminance(hue, sat * 0.6f, hi)),
                    )
                }
                else -> NeutralFill(
                    kind,
                    top = Color(if (level == "sober") CoverColor.readable(b, isDark) else CoverColor.background(b, isDark, level)),
                    bottom = bg,
                )
            }
        }
    }
}

/** Dibuja el fondo de una portada neutra. [moving] = fondo animado activo; [inten] = brillo de la música. */
private fun DrawScope.drawNeutralFill(
    fx: NeutralFill, moving: Boolean, inten: Float, pulse: AudioPulse, light: Color, stop: Float, isDark: Boolean,
) {
    when (fx.kind) {
        CoverKind.METAL_SILVER, CoverKind.METAL_GOLD -> {
            // Metal cepillado: un reflejo diagonal que se desliza lento y se aviva con los graves
            val s = if (moving) {
                (0.475f + 0.15f * sin(pulse.time * 0.35f) + 0.03f * pulse.low).coerceIn(0.30f, 0.65f)
            } else 0.42f
            val hi = if (moving) androidx.compose.ui.graphics.lerp(fx.mid, fx.highlight, 0.65f + 0.35f * inten) else fx.highlight
            drawRect(
                Brush.linearGradient(
                    0f to fx.shadow,
                    (s - 0.25f) to fx.mid,
                    (s - 0.07f) to androidx.compose.ui.graphics.lerp(fx.mid, hi, 0.45f),
                    s to hi,
                    (s + 0.06f) to fx.mid,
                    (s + 0.30f) to fx.shadow,
                    1f to fx.mid,
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                )
            )
            // Segundo reflejo, más tenue, para que se lea como metal y no como un degradado
            drawRect(
                Brush.linearGradient(
                    0f to Color.Transparent,
                    0.78f to Color.Transparent,
                    0.84f to fx.highlight.copy(alpha = 0.35f),
                    0.90f to Color.Transparent,
                    1f to Color.Transparent,
                    start = Offset(size.width, 0f),
                    end = Offset(0f, size.height),
                )
            )
        }
        CoverKind.DARK -> {
            if (isDark) {
                drawRect(Brush.verticalGradient(0f to fx.top, 1f to fx.bottom))
                if (moving) {
                    // Luz tenue del acento que sube desde abajo con la música
                    drawRect(
                        Brush.radialGradient(
                            listOf(light.copy(alpha = (0.22f * inten).coerceAtMost(1f)), Color.Transparent),
                            center = Offset(size.width / 2, size.height),
                            radius = size.width * 1.1f,
                        )
                    )
                }
            } else {
                drawRect(Brush.verticalGradient(0f to fx.top, stop to fx.bottom))
            }
        }
        else -> {
            val a = if (moving) (0.55f + 0.45f * inten).coerceAtMost(1f) else 1f
            drawRect(Brush.verticalGradient(0f to fx.top.copy(alpha = a), stop to fx.bottom))
        }
    }
}

/** Solo bordes brillantes (para el mini reproductor). [corner] = esquina de la tarjeta. */
@Composable
fun Modifier.musicEdgeGlow(tint: Color?, corner: androidx.compose.ui.unit.Dp = 14.dp): Modifier {
    val settings by SettingsStore.state.collectAsState()
    val pulse = LocalAudioPulse.current
    val primary = MaterialTheme.colorScheme.primary
    val animated = settings.animatedBg && !settings.hifiMode && settings.glowEdges
    val density = androidx.compose.ui.platform.LocalDensity.current
    val edgePx = with(density) { 10.dp.toPx() }
    val cornerPx = with(density) { corner.toPx() }
    val adaptive = settings.adaptiveOn()
    val light = LocalAdaptiveLight.current
    if (!animated) return this
    return this.drawWithContent {
        drawContent()
        val corners = FloatArray(4) { cornerPx }
        if (adaptive && light.ready && settings.adaptiveEdgeColor == "zones") {
            drawAdaptiveEdges(
                light.zones(), pulse.race, false, intensity(pulse, settings) * pulse.play,
                edgePx, corners, BlendMode.SrcOver, edgePx / 3,
            )
        } else {
            val mode = if (adaptive) settings.adaptiveEdgeColor else settings.animatedColorMode
            drawEdges(glowColor(mode, pulse, tint ?: primary, primary), intensity(pulse, settings), edgePx, corners)
        }
    }
}
