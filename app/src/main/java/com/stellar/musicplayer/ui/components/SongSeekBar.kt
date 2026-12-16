package com.stellar.musicplayer.ui.components

import com.stellar.musicplayer.data.t
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.stellar.musicplayer.data.Song
import com.stellar.musicplayer.data.WaveformStore
import com.stellar.musicplayer.data.formatDuration
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Barra de progreso de la pantalla de canción. Estilos ([style], Ajustes → Aspecto):
 * - "classic": la barra de siempre.
 * - "thin": línea fina con punto.
 * - "wave": onda que se mueve mientras suena y se aplana en pausa.
 * - "sound": forma del sonido, el volumen real de la canción ([WaveformStore]).
 * - "cat": un gatito camina sobre la línea y se sienta en pausa.
 * Todas permiten tocar o arrastrar para cambiar de posición.
 */
@Composable
fun SongSeekBar(
    style: String,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    waveform: FloatArray?,
    onSeek: (Long) -> Unit,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val shown = if (dragging) dragValue else progress
    Column {
        if (style == "classic") {
            Slider(
                value = shown,
                onValueChange = { dragging = true; dragValue = it },
                onValueChangeFinished = {
                    onSeek((dragValue * durationMs).toLong())
                    dragging = false
                },
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                ),
            )
        } else {
            DrawnSeekBar(
                style = style,
                progress = shown,
                dragging = dragging,
                isPlaying = isPlaying,
                waveform = waveform,
                timeLabel = formatDuration((shown * durationMs).toLong()) + " / " + formatDuration(durationMs),
                onDrag = { dragging = true; dragValue = it },
                onDragEnd = { onSeek((dragValue * durationMs).toLong()); dragging = false },
                onDragCancel = { dragging = false },
                onTap = { onSeek((it * durationMs).toLong()) },
            )
        }
        Row(Modifier.fillMaxWidth()) {
            Text(
                formatDuration(if (dragging) (dragValue * durationMs).toLong() else positionMs),
                style = MaterialTheme.typography.labelSmall,
            )
            Spacer(Modifier.weight(1f))
            Text(formatDuration(durationMs), style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** Forma del sonido de la canción; null mientras se analiza, si no se pudo o si [enabled] es false. */
@Composable
fun rememberWaveform(song: Song?, enabled: Boolean): FloatArray? {
    val context = LocalContext.current
    val wave by produceState(if (enabled) song?.let { WaveformStore.cached(it) } else null, song?.id, enabled) {
        value = if (enabled && song != null) WaveformStore.cached(song) else null
        if (enabled && song != null && value == null) value = WaveformStore.load(context, song)
    }
    return wave
}

@Composable
private fun DrawnSeekBar(
    style: String,
    progress: Float,
    dragging: Boolean,
    isPlaying: Boolean,
    waveform: FloatArray?,
    timeLabel: String,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    onTap: (Float) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val active = scheme.primary
    val track = scheme.onSurfaceVariant.copy(alpha = 0.32f)
    val eyes = scheme.background
    val drag by rememberUpdatedState(onDrag)
    val dragEnd by rememberUpdatedState(onDragEnd)
    val dragCancel by rememberUpdatedState(onDragCancel)
    val tap by rememberUpdatedState(onTap)
    val label = t("Song position", "Posición de la canción")

    // 1 = sonando, 0 = en pausa: la onda se aplana y el gatito se sienta
    val motion by animateFloatAsState(if (isPlaying) 1f else 0f, tween(450), label = "motion")
    val grow by animateFloatAsState(if (waveform != null) 1f else 0f, tween(500), label = "wave")
    // Reloj (s): solo corre en los estilos con movimiento y mientras suena, para no gastar batería en pausa
    var clock by remember { mutableFloatStateOf(0f) }
    val animated = isPlaying && (style == "wave" || style == "cat")
    LaunchedEffect(animated) {
        if (!animated || reducedMotion(context)) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            clock = (clock + ((now - last) / 1e9f).coerceIn(0f, 0.1f)) % CLOCK_LOOP
            last = now
        }
    }
    val path = remember { Path() }

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics {
                contentDescription = label
                stateDescription = timeLabel
                progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
                setProgress { target -> tap(target.coerceIn(0f, 1f)); true }
            }
            .pointerInput(Unit) {
                detectTapGestures { tap(fractionAt(it.x, size.width, SIDE.toPx())) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { drag(fractionAt(it.x, size.width, SIDE.toPx())) },
                    onDragEnd = { dragEnd() },
                    onDragCancel = { dragCancel() },
                ) { change, _ ->
                    change.consume()
                    drag(fractionAt(change.position.x, size.width, SIDE.toPx()))
                }
            }
    ) {
        val start = SIDE.toPx()
        val end = size.width - start
        val x = start + (end - start) * progress
        when (style) {
            "wave" -> drawWave(path, start, x, end, clock, motion, dragging, active, track)
            "sound" -> drawSound(start, x, end, waveform, grow, active, track)
            "cat" -> {
                val y = size.height - 5.dp.toPx()
                val w = 4.dp.toPx()
                drawLine(track, Offset(start, y), Offset(end, y), w, StrokeCap.Round)
                drawLine(active, Offset(start, y), Offset(x, y), w, StrokeCap.Round)
                // En las orillas el gatito se queda completo dentro de la pantalla
                val cx = x.coerceIn(start + 14.dp.toPx(), max(start + 14.dp.toPx(), end - 13.dp.toPx()))
                translate(cx, y - w / 2) { drawCat(path, clock * 8f, 1f - motion, active, eyes) }
            }
            else -> { // "thin"
                val y = center.y
                val w = 3.dp.toPx()
                drawLine(track, Offset(start, y), Offset(end, y), w, StrokeCap.Round)
                drawLine(active, Offset(start, y), Offset(x, y), w, StrokeCap.Round)
                drawCircle(active, (if (dragging) 9.dp else 6.dp).toPx(), Offset(x, y))
            }
        }
    }
}

private val SIDE = 8.dp

/** El reloj da la vuelta en un múltiplo de 2π de todas las animaciones, para que no se note el brinco. */
private const val CLOCK_LOOP = (40 * PI).toFloat()

private fun fractionAt(x: Float, width: Int, side: Float): Float =
    ((x - side) / (width - 2 * side).coerceAtLeast(1f)).coerceIn(0f, 1f)

private fun DrawScope.drawWave(
    path: Path, start: Float, x: Float, end: Float, clock: Float, motion: Float, dragging: Boolean, active: Color, track: Color,
) {
    val y = center.y
    val w = 4.dp.toPx()
    val amp = 5.dp.toPx() * motion
    val k = (2 * PI).toFloat() / 30.dp.toPx() // una onda cada 30 dp
    val fade = 14.dp.toPx() // se aplana al llegar a las puntas
    val step = 2.dp.toPx()
    drawLine(track, Offset(x, y), Offset(end, y), w, StrokeCap.Round)
    path.rewind()
    path.moveTo(start, y)
    var q = start + step
    while (q < x) {
        val edge = min(1f, min(q - start, x - q) / fade)
        path.lineTo(q, y + sin((q - start) * k - clock * 4f) * amp * edge)
        q += step
    }
    path.lineTo(x, y)
    drawPath(path, active, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawCircle(active, (if (dragging) 10.dp else 7.dp).toPx(), Offset(x, y))
}

private fun DrawScope.drawSound(
    start: Float, x: Float, end: Float, waveform: FloatArray?, grow: Float, active: Color, track: Color,
) {
    val bar = 2.5.dp.toPx()
    val step = bar + 1.5.dp.toPx()
    val n = ((end - start) / step).toInt().coerceAtLeast(1)
    val gap = (end - start) / n
    val low = 3.dp.toPx()
    val high = 40.dp.toPx()
    fun bars(color: Color) {
        for (i in 0 until n) {
            // Mientras se analiza la canción salen puntitos; luego crecen a su tamaño
            val level = waveform?.let { w -> levelOf(w, i, n) * grow } ?: 0f
            val h = low + (high - low) * level
            drawRoundRect(
                color,
                Offset(start + gap * i + (gap - bar) / 2, center.y - h / 2),
                Size(bar, h),
                CornerRadius(bar / 2),
            )
        }
    }
    clipRect(left = x) { bars(track) }
    clipRect(right = x) { bars(active) }
}

/** Promedio de los tramos que le tocan a la barrita [i] de [n]. */
private fun levelOf(w: FloatArray, i: Int, n: Int): Float {
    if (w.isEmpty()) return 0f
    val from = (i * w.size / n).coerceIn(0, w.lastIndex)
    val to = ((i + 1) * w.size / n).coerceIn(from + 1, w.size)
    var sum = 0f
    for (j in from until to) sum += w[j]
    return sum / (to - from)
}

/**
 * Gatito de perfil; (0, 0) es el suelo justo debajo de su cuerpo.
 * [phase] mueve las patas y [sit] va de 0 (caminando) a 1 (sentado).
 */
private fun DrawScope.drawCat(path: Path, phase: Float, sit: Float, color: Color, eyes: Color) {
    val u = 1.dp.toPx()
    val walk = 1f - sit
    val half = PI.toFloat()
    fun mix(a: Float, b: Float) = (a + (b - a) * sit) * u
    fun oval(x: Float, y: Float, rx: Float, ry: Float, c: Color = color) =
        drawOval(c, Offset(x - rx, y - ry), Size(rx * 2, ry * 2))
    fun leg(x1: Float, y1: Float, x2: Float, angle: Float) {
        val swing = sin(angle) * 3.4f * walk * u
        val lift = max(0f, cos(angle)) * 1.6f * walk * u
        drawLine(color, Offset(x1, y1), Offset(x2 + swing, -1.2f * u - lift), 2.6f * u, StrokeCap.Round)
    }

    // Cola: levantada al caminar, enroscada en el suelo al sentarse
    path.rewind()
    path.moveTo(mix(-9f, -5f), mix(-13f, -3f))
    path.cubicTo(
        mix(-15f, -13f), mix(-13f, -1f),
        mix(-14f, -19.5f), mix(-18.5f, -1f),
        mix(-18f, -17.5f) + sin(phase * 0.5f) * 1.5f * walk * u, mix(-24f, -7.5f),
    )
    drawPath(path, color, style = Stroke(2.6f * u, cap = StrokeCap.Round))

    // Patas: traseras y delanteras
    leg(mix(-8f, -3f), mix(-9f, -4f), mix(-8f, 2.2f), phase)
    leg(mix(-5.5f, -3f), mix(-9f, -4f), mix(-5.5f, 2.2f), phase + half)
    leg(mix(6f, 3.4f), mix(-9f, -11f), mix(6f, 4.2f), phase + half * 0.5f + 0.6f)
    leg(mix(8.5f, 5.4f), mix(-9f, -11f), mix(8.5f, 6.2f), phase + half * 1.5f + 0.6f)

    // Cuerpo, que se endereza al sentarse, y la cadera
    val body = Offset(mix(0f, -0.2f), mix(-11.5f, -10.5f))
    rotate(-58f * sit, body) { oval(body.x, body.y, mix(11f, 9.6f), mix(5.4f, 5.6f)) }
    if (sit > 0f) oval(-3.2f * u, -5.4f * u, 6.2f * sit * u, 5.2f * sit * u)

    // Cabeza, orejas y ojos
    val hx = mix(12.5f, 5.6f)
    val hy = mix(-17f, -21f)
    oval(hx, hy, 5.9f * u, 5.2f * u)
    for (side in intArrayOf(-1, 1)) {
        path.rewind()
        path.moveTo(hx + side * 5.3f * u, hy - 1.2f * u)
        path.lineTo(hx + side * 4.7f * u, hy - 8.4f * u)
        path.lineTo(hx + side * 0.9f * u, hy - 4.6f * u)
        path.close()
        drawPath(path, color)
    }
    oval(hx + 1.2f * u, hy - 0.4f * u, 0.75f * u, 1.15f * u, eyes)
    oval(hx + 4f * u, hy - 0.4f * u, 0.75f * u, 1.15f * u, eyes)
}
