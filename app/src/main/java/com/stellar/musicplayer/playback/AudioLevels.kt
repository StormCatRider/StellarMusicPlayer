package com.stellar.musicplayer.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/** Una "foto" del sonido: energía por banda, volumen y golpe (beat), todo de 0 a 1. */
data class AudioFrame(
    val timeNanos: Long,
    val low: Float,
    val mid: Float,
    val high: Float,
    val level: Float,
    val beat: Float,
)

/**
 * Niveles de audio para el fondo animado. Los produce [LevelTap] (hilo de audio)
 * y los lee la UI en cada cuadro. El audio se procesa un poco antes de sonar,
 * así que la UI pide el valor de hace [LATENCY_NANOS] para ir sincronizada.
 */
object AudioLevels {
    const val LATENCY_NANOS = 180_000_000L
    private const val SIZE = 128
    private val ring = arrayOfNulls<AudioFrame>(SIZE)
    private var head = 0

    @Synchronized
    fun push(frame: AudioFrame) {
        ring[head] = frame
        head = (head + 1) % SIZE
    }

    /** El cuadro más reciente que ya debería estar sonando. */
    @Synchronized
    fun sample(nowNanos: Long = System.nanoTime()): AudioFrame? {
        val target = nowNanos - LATENCY_NANOS
        var best: AudioFrame? = null
        for (f in ring) {
            if (f != null && f.timeNanos <= target && (best == null || f.timeNanos > best.timeNanos)) best = f
        }
        // Si el último dato es viejo (pausa), no hay señal
        return best?.takeIf { target - it.timeNanos < 400_000_000L }
    }
}

/**
 * Se conecta a ExoPlayer con un TeeAudioProcessor: recibe el PCM que va a sonar
 * y calcula graves / medios / agudos con filtros simples (sin permisos de micrófono).
 */
@OptIn(UnstableApi::class)
class LevelTap : TeeAudioProcessor.AudioBufferSink {
    private var sampleRate = 44_100
    private var channels = 2
    private var encoding = C.ENCODING_PCM_16BIT

    private var aLow = 0f
    private var aHigh = 0f
    private var lowState = 0f
    private var highLp = 0f

    private var sumLow = 0.0
    private var sumMid = 0.0
    private var sumHigh = 0.0
    private var sumAll = 0.0
    private var count = 0
    private var chunk = 1024
    private var chunkIndex = 0

    private var peakLow = 1e-4f
    private var peakMid = 1e-4f
    private var peakHigh = 1e-4f
    private var peakAll = 1e-4f
    private val history = FloatArray(43)
    private var histPos = 0

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        sampleRate = sampleRateHz.coerceAtLeast(8000)
        channels = channelCount.coerceAtLeast(1)
        this.encoding = encoding
        aLow = (1 - exp(-2.0 * Math.PI * 150.0 / sampleRate)).toFloat()
        aHigh = (1 - exp(-2.0 * Math.PI * 4000.0 / sampleRate)).toFloat()
        chunk = (sampleRate / 43).coerceAtLeast(256) // ~23 ms por cuadro
        lowState = 0f; highLp = 0f
        resetSums()
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        val buf = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val bytesPerSample = when (encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_FLOAT -> 4
            else -> return // otros formatos: sin análisis
        }
        val frameBytes = bytesPerSample * channels
        val frames = buf.remaining() / frameBytes
        val start = System.nanoTime()
        chunkIndex = 0
        for (i in 0 until frames) {
            var mono = 0f
            for (ch in 0 until channels) {
                mono += if (bytesPerSample == 2) buf.short / 32768f else buf.float
            }
            mono /= channels
            lowState += aLow * (mono - lowState)
            highLp += aHigh * (mono - highLp)
            val high = mono - highLp
            val mid = highLp - lowState
            sumLow += (lowState * lowState).toDouble()
            sumMid += (mid * mid).toDouble()
            sumHigh += (high * high).toDouble()
            sumAll += (mono * mono).toDouble()
            count++
            if (count >= chunk) emit(start)
        }
    }

    private fun emit(bufferStart: Long) {
        val low = sqrt(sumLow / count).toFloat()
        val mid = sqrt(sumMid / count).toFloat()
        val high = sqrt(sumHigh / count).toFloat()
        val all = sqrt(sumAll / count).toFloat()
        peakLow = max(peakLow * 0.997f, low)
        peakMid = max(peakMid * 0.997f, mid)
        peakHigh = max(peakHigh * 0.997f, high)
        peakAll = max(peakAll * 0.997f, all)

        // Beat: energía de graves claramente mayor que el promedio reciente
        val energy = low * low
        val avg = history.average().toFloat()
        history[histPos] = energy
        histPos = (histPos + 1) % history.size
        val beat = if (avg > 1e-7f && energy > avg * 1.45f) ((energy / avg - 1.45f) / 1.5f).coerceIn(0.3f, 1f) else 0f

        val offset = chunkIndex.toLong() * chunk * 1_000_000_000L / sampleRate
        AudioLevels.push(
            AudioFrame(
                timeNanos = bufferStart + offset,
                low = (low / peakLow).coerceIn(0f, 1f),
                mid = (mid / peakMid).coerceIn(0f, 1f),
                high = (high / peakHigh).coerceIn(0f, 1f),
                level = (all / peakAll).coerceIn(0f, 1f),
                beat = beat,
            )
        )
        chunkIndex++
        resetSums()
    }

    private fun resetSums() {
        sumLow = 0.0; sumMid = 0.0; sumHigh = 0.0; sumAll = 0.0; count = 0
    }
}
