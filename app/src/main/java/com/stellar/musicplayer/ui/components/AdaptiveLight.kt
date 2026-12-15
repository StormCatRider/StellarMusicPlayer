package com.stellar.musicplayer.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.core.graphics.ColorUtils
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.stellar.musicplayer.data.AdaptiveColors
import com.stellar.musicplayer.data.AdaptiveData
import com.stellar.musicplayer.data.ArtworkLoader
import com.stellar.musicplayer.data.CoverColor
import com.stellar.musicplayer.data.Settings
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.data.Song
import com.stellar.musicplayer.ui.theme.LocalStellarPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Iluminación Adaptativa: cada lado de la luz toma el color del borde de la portada que le corresponde.
 *
 * Las zonas van en el orden de [AdaptiveColors]: del reloj desde la esquina superior izquierda.
 * Una posición del borde se expresa como u ∈ [0, 1): 0–0.25 arriba, 0.25–0.5 derecha,
 * 0.5–0.75 abajo y 0.75–1 izquierda.
 */
@Stable
class AdaptiveLight {
    // Estado observable: al llegar los colores de la portada se vuelve a dibujar
    private var data: Data? by androidx.compose.runtime.mutableStateOf(null)

    /** Colores ya preparados para dibujar (zonas con su intensidad, cuadrícula y manchas). */
    class Data(val zones: List<Color>, val grid: ImageBitmap?, val blobs: List<Blob>)
    class Blob(val color: Color, val x: Float, val y: Float, val weight: Float)

    val ready: Boolean get() = data != null

    /** Colores de cada zona alrededor. Al cambiar de canción cambian de inmediato (sin barrido). */
    fun zones(): List<Color> = data?.zones.orEmpty()
    fun grid(): ImageBitmap? = data?.grid
    fun blobs(): List<Blob> = data?.blobs.orEmpty()

    internal fun set(d: Data) { data = d }

    /** Un solo color (promedio) para lo que no dibuja por zonas. */
    fun average(): Color? {
        val z = zones()
        if (z.isEmpty()) return null
        var r = 0f; var g = 0f; var b = 0f
        z.forEach { r += it.red; g += it.green; b += it.blue }
        return Color(r / z.size, g / z.size, b / z.size)
    }
}

val LocalAdaptiveLight = staticCompositionLocalOf { AdaptiveLight() }

/** ¿Está activa la iluminación Adaptativa? */
fun Settings.adaptiveOn(): Boolean = animatedBg && !hifiMode && animatedColorMode == "adaptive"

/**
 * Analiza (o lee de caché) la portada de [song]: zonas, cuadrícula y manchas.
 * Sin portada usa los colores del tema.
 */
@Composable
fun rememberAdaptiveLight(song: Song?): AdaptiveLight {
    val light = remember { AdaptiveLight() }
    val settings by SettingsStore.state.collectAsState()
    val context = LocalContext.current
    val isDark = LocalStellarPalette.current.isDark
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.tertiary
    val bg = MaterialTheme.colorScheme.background
    val active = settings.adaptiveOn()
    val zones = settings.adaptiveZones.coerceIn(3, 16)
    val sampling = settings.adaptiveSampling
    val level = settings.colorVividness

    LaunchedEffect(active, song?.id, zones, sampling, isDark, level, primary, secondary, ArtworkLoader.version) {
        if (!active) return@LaunchedEffect
        val raw: AdaptiveData? = song?.let { s ->
            AdaptiveColors.cached(s, zones, sampling) ?: ArtworkLoader.load(context, s, 512)?.let { bmp ->
                withContext(Dispatchers.Default) { AdaptiveColors.get(s, bmp, zones, sampling) }
            }
        }
        val data = withContext(Dispatchers.Default) { buildAdaptiveData(raw, zones, isDark, level, primary, secondary, bg) }
        light.set(data)
    }
    return light
}

/** Convierte el análisis de la portada en colores listos para dibujar (o colores del tema si no hay). */
internal fun buildAdaptiveData(
    raw: AdaptiveData?, zones: Int, isDark: Boolean, level: String, primary: Color, secondary: Color, bg: Color,
): AdaptiveLight.Data {
    if (raw != null) {
        // Luz: más viva; fondo (lleva texto encima): con la luminancia limitada
        fun bgColor(c: Int) = if (level == "sober") CoverColor.readable(c, isDark)
        else CoverColor.background(c, isDark, level, strong = true)
        val gridBmp = android.graphics.Bitmap.createBitmap(
            raw.grid.map { bgColor(it) }.toIntArray(), AdaptiveColors.GRID, AdaptiveColors.GRID,
            android.graphics.Bitmap.Config.ARGB_8888,
        ).asImageBitmap()
        return AdaptiveLight.Data(
            zones = raw.zones.map { Color(CoverColor.glow(it, isDark, level)) },
            grid = gridBmp,
            blobs = raw.blobs.map { AdaptiveLight.Blob(Color(bgColor(it.color)), it.x, it.y, it.weight) },
        )
    }
    // Sin portada: degradado entre los colores del tema
    val z = List(zones * 4) { i ->
        val t = (sin(i / (zones * 4f) * 2 * PI).toFloat() + 1f) / 2f
        lerp(primary, secondary, t)
    }
    return AdaptiveLight.Data(
        z, null,
        listOf(
            AdaptiveLight.Blob(lerp(primary, bg, 0.35f), 0.25f, 0.25f, 0.4f),
            AdaptiveLight.Blob(lerp(secondary, bg, 0.35f), 0.75f, 0.75f, 0.4f),
        ),
    )
}

/** Luz Adaptativa de una imagen suelta (portada de ejemplo de la vista previa). */
@Composable
fun rememberAdaptiveLightFor(bitmap: android.graphics.Bitmap?): AdaptiveLight {
    val light = remember { AdaptiveLight() }
    val settings by SettingsStore.state.collectAsState()
    val isDark = LocalStellarPalette.current.isDark
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.tertiary
    val bg = MaterialTheme.colorScheme.background
    val zones = settings.adaptiveZones.coerceIn(3, 16)
    val sampling = settings.adaptiveSampling
    val level = settings.colorVividness
    LaunchedEffect(bitmap, zones, sampling, isDark, level, primary, secondary) {
        val data = withContext(Dispatchers.Default) {
            val raw = bitmap?.let { AdaptiveColors.analyze(it, zones, sampling) }
            buildAdaptiveData(raw, zones, isDark, level, primary, secondary, bg)
        }
        light.set(data)
    }
    return light
}

// ───────────────────────── Geometría de las zonas ─────────────────────────

/** Posición u del borde hacia la que apunta la dirección (nx, ny) ya normalizada al rectángulo. */
internal fun uFromDirection(nx: Float, ny: Float): Float = AdaptiveColors.uFromDirection(nx, ny)

/** Punto del borde de un rectángulo (centro [c], medio ancho/alto [hw]/[hh]) en la posición [u]. */
internal fun pointAt(u: Float, c: Offset, hw: Float, hh: Float): Offset {
    val uu = ((u % 1f) + 1f) % 1f
    val s = uu * 4f
    val k = floor(s).toInt()
    val v = -1f + 2f * (s - k)
    return when (k) {
        0 -> Offset(c.x + v * hw, c.y - hh)
        1 -> Offset(c.x + hw, c.y + v * hh)
        2 -> Offset(c.x - v * hw, c.y + hh)
        else -> Offset(c.x - hw, c.y - v * hh)
    }
}

/** Color en la posición [u]: [hard] = LEDs (cada zona un color fijo); si no, mezcla suave entre zonas. */
internal fun colorAt(zones: List<Color>, u: Float, hard: Boolean): Color {
    val n = zones.size
    if (n == 0) return Color.Transparent
    var f = (u * n) % n
    if (f < 0f) f += n
    if (hard) return zones[f.toInt().coerceIn(0, n - 1)]
    f = (f - 0.5f + n) % n
    val i = f.toInt().coerceIn(0, n - 1)
    return lerp(zones[i], zones[(i + 1) % n], f - i)
}

/**
 * Pincel de barrido (sweep) centrado en [center]: en cada ángulo usa el color de la zona hacia la
 * que apunta, sobre un rectángulo de medio ancho [hw] y medio alto [hh]. Así la luz sigue cualquier
 * forma (esquinas redondeadas, círculo del vinilo) sin dibujar cada zona por separado.
 */
internal fun adaptiveBrush(
    zones: List<Color>, race: Float, hard: Boolean, center: Offset, hw: Float, hh: Float,
    map: (Color) -> Color = { it },
): Brush {
    val m = 144
    val stops = Array(m + 1) { j ->
        val a = j / m.toFloat() * 2f * PI.toFloat()
        val u = uFromDirection(cos(a) / hw, sin(a) / hh)
        j / m.toFloat() to map(colorAt(zones, u + race, hard))
    }
    return Brush.sweepGradient(*stops, center = center)
}

// ───────────────────────── Dibujo ─────────────────────────

/** Luz Adaptativa en los bordes de la pantalla (o de un área), con esquinas redondeadas reales. */
internal fun DrawScope.drawAdaptiveEdges(
    zones: List<Color>, race: Float, led: Boolean, inten: Float, widthPx: Float,
    corners: FloatArray, blend: BlendMode, dotPx: Float,
) {
    if (zones.isEmpty() || inten <= 0.003f) return
    val c = Offset(size.width / 2, size.height / 2)
    val w = widthPx * (0.45f + 0.55f * inten)
    if (led) {
        val hard = adaptiveBrush(zones, race, true, c, size.width / 2, size.height / 2)
        // Resplandor suave detrás de los LEDs
        glowRings(hard, 0.5f * inten, w * 0.8f, corners, blend, rings = 8)
        // Fila de LEDs que sigue la curva de las esquinas
        glowRings(
            hard, inten.coerceIn(0f, 1f), dotPx * 2.2f, corners, blend, rings = 1,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dotPx * 1.6f, dotPx * 1.4f)),
        )
    } else {
        val soft = adaptiveBrush(zones, race, false, c, size.width / 2, size.height / 2)
        glowRings(soft, (0.95f * inten).coerceIn(0f, 1f), w, corners, blend)
    }
}

/**
 * Fondo Adaptativo (formas combinables, como el fondo animado de antes pero por zonas de la portada):
 * - "blur": la portada difuminada en grande (arriba de la portada → arriba de la pantalla…).
 * - "blobs": manchas con los colores principales en su lugar de la portada; flotan lento y
 *   crecen un poco con los graves.
 * - "edges": el color de cada lado de la portada entra desde su lado de la pantalla.
 * El brillo sigue los estilos de siempre (respiración, pulso, ola, fijo) y el centro se oscurece
 * para que el texto se lea.
 */
internal fun DrawScope.drawAdaptiveFill(
    light: AdaptiveLight, fills: Set<String>, race: Float, inten: Float, bass: Float, time: Float, speed: Float,
    bg: Color, isDark: Boolean, level: String, tones: ToneFx? = null,
) {
    val zones = light.zones()
    if (zones.isEmpty()) return
    val base = when (level) { "neon" -> 0.62f; "vivid" -> 0.52f; else -> 0.42f }
    val alpha = (base + 0.45f * inten).coerceIn(0f, 1f)
    val c = Offset(size.width / 2, size.height / 2)

    if ("blur" in fills) {
        light.grid()?.let { img ->
            drawImage(
                img,
                srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
                srcSize = androidx.compose.ui.unit.IntSize(img.width, img.height),
                dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
                dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt() + 1, size.height.toInt() + 1),
                alpha = alpha,
                colorFilter = tones?.imageFilter(light),
                filterQuality = androidx.compose.ui.graphics.FilterQuality.Low, // bilineal = difuminado suave
            )
            tones?.imageOverlay(light)?.let { drawRect(it, alpha = alpha * (0.1f + 0.75f * tones.span)) }
        }
    }
    if ("blobs" in fills) {
        val sp = 0.4f + 1.2f * speed
        light.blobs().forEachIndexed { i, blob ->
            val drift = size.width * 0.09f
            val x = blob.x * size.width + sin(time * 0.21f * sp + i * 1.7f) * drift
            val y = blob.y * size.height + cos(time * 0.17f * sp + i * 2.3f) * drift
            val rad = size.width * (0.35f + 0.75f * sqrt(blob.weight)) * (1f + 0.22f * bass * inten)
            val col = tones?.color(blob.color) ?: blob.color
            drawCircle(
                Brush.radialGradient(
                    listOf(col.copy(alpha = alpha), col.copy(alpha = 0f)),
                    center = Offset(x, y), radius = rad,
                ),
                radius = rad, center = Offset(x, y),
            )
        }
    }
    if ("edges" in fills) {
        val readable: (Color) -> Color = { raw ->
            val col = tones?.color(raw) ?: raw
            if (level == "sober") col else Color(CoverColor.background(col.toArgb(), isDark, level, strong = true))
        }
        drawRect(adaptiveBrush(zones, race, false, c, size.width / 2, size.height / 2, readable), alpha = alpha)
    }
    // Zonas por frecuencia: arriba brilla con agudos, en medio con medios, abajo con graves
    if (tones?.mode == "freq") {
        // La banda que va más por encima de su promedio queda encendida; las demás se oscurecen
        val w = toneWeights(tones.pulse, tones.mix)
        val mx = maxOf(w[0], w[1], w[2], 0.001f)
        fun dim(v: Float) = ((1f - (v / mx).coerceIn(0f, 1f)) * 0.9f * tones.mix).coerceIn(0f, 0.92f)
        drawRect(
            Brush.verticalGradient(
                0f to bg.copy(alpha = dim(w[2])),
                0.5f to bg.copy(alpha = dim(w[1])),
                1f to bg.copy(alpha = dim(w[0])),
            )
        )
    }
    // Centro más oscuro para que se lea el texto
    drawRect(
        Brush.radialGradient(
            0f to bg.copy(alpha = 0.78f),
            0.55f to bg.copy(alpha = 0.4f),
            1f to bg.copy(alpha = 0f),
            center = c,
            radius = maxOf(size.width, size.height) * 0.62f,
        )
    )
}

/**
 * Halo Adaptativo alrededor de la portada cuadrada: la luz sale de cada lado con el color de ese
 * borde. En LEDs, una tira de segmentos (uno por zona) rodea la portada.
 */
@Composable
fun Modifier.adaptiveHalo(corner: Dp, scale: Float = 1f): Modifier {
    val settings by SettingsStore.state.collectAsState()
    if (!settings.adaptiveOn() || !settings.glowHalo) return this
    val light = LocalAdaptiveLight.current
    val pulse = LocalAudioPulse.current
    val density = LocalDensity.current
    val cornerPx = with(density) { corner.toPx() }
    val maxPx = with(density) { (18.dp + 50.dp * settings.adaptiveSize).toPx() } * scale
    val gapPx = with(density) { 9.dp.toPx() } * scale
    val ledPx = with(density) { 3.5.dp.toPx() } * scale
    val isDark = LocalStellarPalette.current.isDark
    val blend = if (isDark && settings.colorVividness != "sober") BlendMode.Screen else BlendMode.SrcOver
    return this.drawBehind {
        val zones = light.zones()
        if (zones.isEmpty()) return@drawBehind
        val inten = (pulse.intensity * settings.glowIntensity * pulse.play).coerceIn(0f, 1f)
        if (inten <= 0.003f) return@drawBehind
        val led = settings.adaptiveLook == "led"
        val c = Offset(size.width / 2, size.height / 2)
        val rect = Rect(Offset.Zero, size)
        val corners = FloatArray(4) { cornerPx }
        val w = maxPx * (0.45f + 0.55f * inten)
        val brush = adaptiveBrush(zones, pulse.race, led, c, size.width / 2, size.height / 2)
        glowRings(brush, (if (led) 0.55f else 0.85f) * inten, w, corners, blend, rect, outward = true)
        if (led) {
            val n = zones.size
            val hw = size.width / 2 + gapPx
            val hh = size.height / 2 + gapPx
            val margin = 0.12f / n
            for (i in 0 until n) {
                val u0 = i / n.toFloat() + margin
                val u1 = (i + 1) / n.toFloat() - margin
                val col = colorAt(zones, (u0 + u1) / 2 + pulse.race, true)
                drawLine(
                    col.copy(alpha = inten), pointAt(u0, c, hw, hh), pointAt(u1, c, hw, hh),
                    strokeWidth = ledPx, cap = StrokeCap.Round, blendMode = blend,
                )
            }
        }
    }
}

/** Halo Adaptativo alrededor del vinilo: fijo (no gira con el disco); cada ángulo toma su lado de la portada. */
internal fun DrawScope.drawAdaptiveVinylHalo(
    zones: List<Color>, race: Float, led: Boolean, inten: Float, discRadius: Float, maxPx: Float, ledPx: Float, blend: BlendMode,
) {
    if (zones.isEmpty() || inten <= 0.003f) return
    val c = Offset(size.width / 2, size.height / 2)
    val brush = adaptiveBrush(zones, race, led, c, 1f, 1f)
    val rings = 12
    val w = maxPx * (0.45f + 0.55f * inten)
    val step = w / rings
    for (k in 0 until rings) {
        val a = (if (led) 0.55f else 0.85f) * inten * (1f - k / rings.toFloat()).let { it * it }
        drawCircle(brush, discRadius + (k + 0.5f) * step, c, alpha = a, style = Stroke(step * 1.2f), blendMode = blend)
    }
    if (led) {
        // Un segmento de arco por zona, alineado con el lado de la portada al que corresponde
        val n = zones.size
        val r = discRadius + ledPx * 2.5f
        val margin = 0.12f / n
        for (i in 0 until n) {
            val u0 = i / n.toFloat() + margin
            val u1 = (i + 1) / n.toFloat() - margin
            val p0 = pointAt(u0, Offset.Zero, 1f, 1f)
            val p1 = pointAt(u1, Offset.Zero, 1f, 1f)
            val a0 = Math.toDegrees(atan2(p0.y, p0.x).toDouble()).toFloat()
            var sweepDeg = Math.toDegrees(atan2(p1.y, p1.x).toDouble()).toFloat() - a0
            if (sweepDeg < 0f) sweepDeg += 360f
            drawArc(
                colorAt(zones, (u0 + u1) / 2 + race, true).copy(alpha = inten),
                startAngle = a0, sweepAngle = sweepDeg, useCenter = false,
                topLeft = Offset(c.x - r, c.y - r), size = Size(2 * r, 2 * r),
                style = Stroke(ledPx, cap = StrokeCap.Round), blendMode = blend,
            )
        }
    }
}

/** ¿El teléfono está cargando? (para "solo mientras carga" y ahorrar batería). */
@Composable
fun rememberCharging(): Boolean {
    val context = LocalContext.current
    var charging by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.DisposableEffect(context) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, i: android.content.Intent?) {
                val status = i?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1) ?: -1
                charging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == android.os.BatteryManager.BATTERY_STATUS_FULL
            }
        }
        val filter = android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED)
        // Broadcast "sticky" del sistema: devuelve el estado actual al registrarse
        androidx.core.content.ContextCompat.registerReceiver(
            context, receiver, filter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )?.let { receiver.onReceive(context, it) }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return charging
}


/**
 * Adaptativa + Tonos (solo en el fondo). Tres formas de juntarlas:
 * - "freq": los colores siguen siendo de la portada; arriba brilla con agudos, en medio con medios
 *   y abajo con graves (como una luz que sigue la música).
 * - "mix": cada color de la portada se mezcla con el color de los tonos (graves cálido, agudos frío).
 * - "hue": los tonos giran el matiz de los colores de la portada (más cálidos con graves, más fríos con agudos).
 * [mix] = qué tanto sigue a la música (contraste): con más, cuenta qué banda va por encima de su
 *   promedio en la canción, así el cambio se nota aunque la música sea pareja.
 * [span] = cuánto gira el matiz ("hue": de 15° a 120°) o cuánto se mezcla el color de los tonos ("mix").
 * [vivid] = qué tan vivo sale el color: 0 apagado, 0.5 normal, 1 muy vivo. Se limita la luminancia
 *   para que el texto se siga leyendo.
 */
internal class ToneFx(
    val mode: String, val mix: Float, val pulse: AudioPulse, val level: String, val theme: Color,
    val vivid: Float = 0.5f, val span: Float = 0.5f, val isDark: Boolean = true,
) {
    private val spanDeg get() = 15f + 105f * span.coerceIn(0f, 1f)

    fun color(c: Color): Color = when (mode) {
        "mix" -> vividize(lerp(c, glowColor("tones", pulse, c, theme, "sober", contrast = mix), 0.1f + 0.85f * span), c)
        "hue" -> vividize(
            glowColor("tones", pulse, c, theme, if (level == "neon") "neon" else "vivid", contrast = mix, spanDeg = spanDeg), c,
        )
        else -> c
    }

    /** Aplica "Qué tan vivo" a [c], sin pasar mucho del brillo de [ref] (para que el texto se lea). */
    private fun vividize(c: Color, ref: Color): Color {
        val v = vivid.coerceIn(0f, 1f)
        if (abs(v - 0.5f) < 0.01f) return c
        val hsl = FloatArray(3); ColorUtils.colorToHSL(c.toArgb(), hsl)
        if (v < 0.5f) {
            hsl[1] *= 0.15f + 1.7f * v // 0 → casi gris, 0.5 → igual
        } else {
            // Los grises no se avivan (no inventan color)
            val k = (v - 0.5f) * 2f * ((hsl[1] - 0.04f) / 0.10f).coerceIn(0f, 1f)
            hsl[1] += (1f - hsl[1]) * 0.85f * k
            hsl[2] += (0.5f - hsl[2]).coerceAtLeast(0f) * 0.35f * k
        }
        val out = ColorUtils.HSLToColor(hsl)
        val refL = ColorUtils.calculateLuminance(ref.toArgb())
        return Color(
            if (isDark) CoverColor.capLuminance(out, maxOf(refL * (1.0 + 0.6 * v), 0.02))
            else CoverColor.floorLuminance(out, refL * 0.85)
        )
    }

    /** Saturación de la portada difuminada según "Qué tan vivo" (1 = igual). */
    private fun saturationFactor(): Float {
        val v = vivid.coerceIn(0f, 1f)
        return if (v < 0.5f) 0.15f + 1.7f * v else 1f + 1.6f * (v - 0.5f)
    }

    /** Portada difuminada (imagen): el giro de matiz se hace con una matriz de color. */
    fun imageFilter(light: AdaptiveLight): ColorFilter? {
        if (mode != "hue" && mode != "mix") return null
        val sat = saturationFactor()
        val satMatrix = ColorMatrix().apply { setToSaturation(sat) }
        if (mode == "mix") return if (abs(sat - 1f) < 0.01f) null else ColorFilter.colorMatrix(satMatrix)
        val avg = light.average() ?: return null
        val target = glowColor("tones", pulse, avg, theme, if (level == "neon") "neon" else "vivid", contrast = mix, spanDeg = spanDeg)
        val h0 = FloatArray(3).also { ColorUtils.colorToHSL(avg.toArgb(), it) }[0]
        val h1 = FloatArray(3).also { ColorUtils.colorToHSL(target.toArgb(), it) }[0]
        var d = h1 - h0
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        val m = hueRotation(d)
        m.timesAssign(satMatrix)
        return ColorFilter.colorMatrix(m)
    }

    /** Portada difuminada (imagen) en modo mezcla: capa del color de los tonos encima. */
    fun imageOverlay(light: AdaptiveLight): Color? {
        if (mode != "mix") return null
        val avg = light.average() ?: return null
        return vividize(glowColor("tones", pulse, avg, theme, "sober", contrast = mix), avg)
    }
}

/** Matriz de giro de matiz (la misma que usa CSS hue-rotate). */
private fun hueRotation(deg: Float): ColorMatrix {
    val a = Math.toRadians(deg.toDouble())
    val c = cos(a).toFloat(); val s = sin(a).toFloat()
    return ColorMatrix(
        floatArrayOf(
            0.213f + c * 0.787f - s * 0.213f, 0.715f - c * 0.715f - s * 0.715f, 0.072f - c * 0.072f + s * 0.928f, 0f, 0f,
            0.213f - c * 0.213f + s * 0.143f, 0.715f + c * 0.285f + s * 0.140f, 0.072f - c * 0.072f - s * 0.283f, 0f, 0f,
            0.213f - c * 0.213f - s * 0.787f, 0.715f - c * 0.715f + s * 0.715f, 0.072f + c * 0.928f + s * 0.072f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    )
}
