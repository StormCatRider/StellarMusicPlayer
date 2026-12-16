package com.stellar.musicplayer.data

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * "Forma del sonido" para la barra de progreso: el volumen real de la canción en [BUCKETS] tramos (0..1).
 * Se decodifica una sola vez por canción y se guarda en la caché (200 bytes), así la siguiente vez es inmediata.
 * No toca la reproducción: usa su propio decodificador.
 */
object WaveformStore {
    const val BUCKETS = 200

    /** Más largas que esto se analizan por muestras (un pedacito de cada tramo) para no tardar ni gastar batería. */
    private const val FULL_DECODE_MAX_US = 12 * 60 * 1_000_000L
    private const val TIMEOUT_US = 5_000L
    private const val STALL_NANOS = 5_000_000_000L

    private lateinit var dir: File
    private val memory = LruCache<String, FloatArray>(64)
    /** Archivos que el teléfono no pudo decodificar: no se vuelven a intentar hasta reabrir la app. */
    private val failed: MutableSet<String> = ConcurrentHashMap.newKeySet()
    /** Una canción a la vez, aunque se cambie rápido. */
    private val mutex = Mutex()

    fun init(context: Context) {
        dir = File(context.cacheDir, "waveforms")
    }

    private fun key(song: Song) = "${song.id}_${song.durationMs}_${song.path.hashCode().toUInt()}"

    fun cached(song: Song): FloatArray? = memory.get(key(song))

    /** null si no se pudo analizar. Se cancela sola si la canción cambia antes de terminar. */
    suspend fun load(context: Context, song: Song): FloatArray? = withContext(Dispatchers.Default) {
        val k = key(song)
        memory.get(k)?.let { return@withContext it }
        if (k in failed) return@withContext null
        mutex.withLock {
            val file = File(dir, k)
            val saved = runCatching { file.readBytes() }.getOrNull()?.takeIf { it.size == BUCKETS }
            val wave = if (saved != null) {
                FloatArray(BUCKETS) { (saved[it].toInt() and 0xFF) / 255f }
            } else {
                val fresh = try {
                    analyze(context, song) { ensureActive() }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                if (fresh != null) runCatching {
                    dir.mkdirs()
                    file.writeBytes(ByteArray(BUCKETS) { (fresh[it] * 255f).toInt().toByte() })
                }
                fresh
            }
            if (wave != null) memory.put(k, wave) else failed += k
            wave
        }
    }

    private fun analyze(context: Context, song: Song, checkCancelled: () -> Unit): FloatArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, song.uri, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(track)
            val input = extractor.getTrackFormat(track)
            val durationUs = (if (input.containsKey(MediaFormat.KEY_DURATION)) input.getLong(MediaFormat.KEY_DURATION) else 0L)
                .takeIf { it > 0 } ?: (song.durationMs * 1000)
            if (durationUs <= 0) return null

            val decoder = MediaCodec.createDecoderByType(input.getString(MediaFormat.KEY_MIME)!!)
            codec = decoder
            decoder.configure(input, null, null, 0)
            decoder.start()

            val meter = Meter(durationUs, input)
            val bucketUs = durationUs / BUCKETS
            val sampled = durationUs > FULL_DECODE_MAX_US
            val pieceUs = minOf(bucketUs / 4, 1_000_000L)
            var lastBucket = -1
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var finished = false
            var lastProgress = System.nanoTime()

            while (!finished) {
                checkCancelled()
                if (!inputDone) {
                    val i = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (i >= 0) {
                        lastProgress = System.nanoTime()
                        if (sampled) {
                            // Ya se leyó suficiente de este tramo: brinca al siguiente
                            val at = extractor.sampleTime
                            val bucket = if (at >= 0) (at / bucketUs).toInt() else -1
                            if (bucket >= 0 && at - bucket * bucketUs > pieceUs && bucket > lastBucket) {
                                lastBucket = bucket
                                extractor.seekTo((bucket + 1) * bucketUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                            }
                        }
                        val size = extractor.readSampleData(decoder.getInputBuffer(i)!!, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(i, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                // Saca todo lo que ya esté decodificado
                while (!finished) {
                    val o = decoder.dequeueOutputBuffer(info, if (inputDone) TIMEOUT_US else 0L)
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        meter.setOutput(decoder.outputFormat)
                    } else if (o >= 0) {
                        lastProgress = System.nanoTime()
                        if (info.size > 0) decoder.getOutputBuffer(o)?.let { meter.add(it, info) }
                        decoder.releaseOutputBuffer(o, false)
                        finished = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    } else {
                        break
                    }
                }
                if (System.nanoTime() - lastProgress > STALL_NANOS) return null // decodificador atorado: no guardar una forma a medias
            }
            return meter.result()
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /** Junta la energía (RMS) de cada tramo. */
    private class Meter(private val durationUs: Long, input: MediaFormat) {
        private val sum = DoubleArray(BUCKETS)
        private val count = LongArray(BUCKETS)
        private var rate = 44_100
        private var channels = 2
        private val raw = input.getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_RAW
        private var encoding = AudioFormat.ENCODING_PCM_16BIT

        init {
            setOutput(input)
            // En FLAC y demás, los bits del archivo no son los que entrega el decodificador
            if (!raw) encoding = AudioFormat.ENCODING_PCM_16BIT
        }

        fun setOutput(f: MediaFormat) {
            if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(1)
            if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) encoding = f.getInteger(MediaFormat.KEY_PCM_ENCODING)
        }

        fun add(buffer: ByteBuffer, info: MediaCodec.BufferInfo) {
            val bytes = when (encoding) {
                AudioFormat.ENCODING_PCM_16BIT -> 2
                AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
                AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT -> 4
                else -> return
            }
            buffer.order(ByteOrder.LITTLE_ENDIAN)
            val frameBytes = bytes * channels
            val frames = info.size / frameBytes
            // Con 1 de cada 4 cuadros basta para medir el volumen
            var frame = 0
            while (frame < frames) {
                val us = info.presentationTimeUs + frame * 1_000_000L / rate
                val bucket = (us * BUCKETS / durationUs).toInt().coerceIn(0, BUCKETS - 1)
                val at = info.offset + frame * frameBytes
                val v = when (encoding) {
                    AudioFormat.ENCODING_PCM_16BIT -> buffer.getShort(at) / 32_768f
                    AudioFormat.ENCODING_PCM_24BIT_PACKED ->
                        ((buffer.get(at + 2).toInt() shl 8) or (buffer.get(at + 1).toInt() and 0xFF)) / 32_768f
                    AudioFormat.ENCODING_PCM_32BIT -> buffer.getInt(at) / 2_147_483_648f
                    else -> buffer.getFloat(at)
                }
                sum[bucket] += (v * v).toDouble()
                count[bucket]++
                frame += 4
            }
        }

        fun result(): FloatArray? {
            val rms = FloatArray(BUCKETS) { if (count[it] > 0) sqrt(sum[it] / count[it]).toFloat() else -1f }
            if (rms.all { it < 0f }) return null
            // Tramos sin datos (p. ej. tras un brinco): copian al anterior
            var last = rms.first { it >= 0f }
            for (i in rms.indices) if (rms[i] < 0f) rms[i] = last else last = rms[i]
            val max = rms.max()
            if (max <= 0f) return FloatArray(BUCKETS) // silencio
            // El exponente separa más las partes suaves de las fuertes (la música actual suena casi pareja)
            return FloatArray(BUCKETS) { (rms[it] / max).pow(1.4f).coerceIn(0f, 1f) }
        }
    }
}
