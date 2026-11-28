package com.stellar.musicplayer.data

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Info técnica estilo Walkman: códec, frecuencia de muestreo, bits y bitrate. */
data class TrackTechInfo(
    val codec: String,
    val sampleRateHz: Int?,
    val bitsPerSample: Int?,
    val bitrateKbps: Int?,
    val channels: Int?,
    val lossless: Boolean,
) {
    /** Criterio Hi-Res: mejor que calidad CD (más de 48 kHz o más de 16 bits) y sin pérdida. */
    val isHiRes: Boolean
        get() = lossless && ((sampleRateHz ?: 0) > 48_000 || (bitsPerSample ?: 0) > 16)

    fun label(): String = buildList {
        add(codec)
        sampleRateHz?.let { add(formatKhz(it)) }
        if (lossless) bitsPerSample?.let { add("$it bit") }
        bitrateKbps?.let { add("$it kbps") }
    }.joinToString("  ·  ")

    private fun formatKhz(hz: Int): String {
        val khz = hz / 1000.0
        return if (khz % 1.0 == 0.0) "${khz.toInt()} kHz" else "%.1f kHz".format(khz)
    }
}

object TrackInfoReader {
    private val cache = ConcurrentHashMap<Long, TrackTechInfo>()

    suspend fun read(context: Context, song: Song): TrackTechInfo = withContext(Dispatchers.IO) {
        cache[song.id]?.let { return@withContext it }
        var mime: String? = null
        var sampleRate: Int? = null
        var bits: Int? = null
        var channels: Int? = null
        var bitrate: Int? = null

        runCatching {
            val ex = MediaExtractor()
            try {
                ex.setDataSource(context, song.uri, null)
                for (i in 0 until ex.trackCount) {
                    val f = ex.getTrackFormat(i)
                    val m = f.getString(MediaFormat.KEY_MIME) ?: continue
                    if (!m.startsWith("audio/")) continue
                    mime = m
                    if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (f.containsKey(MediaFormat.KEY_BIT_RATE)) bitrate = f.getInteger(MediaFormat.KEY_BIT_RATE) / 1000
                    if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        bits = when (f.getInteger(MediaFormat.KEY_PCM_ENCODING)) {
                            3 -> 8      // ENCODING_PCM_8BIT
                            2 -> 16     // ENCODING_PCM_16BIT
                            21 -> 24    // ENCODING_PCM_24BIT_PACKED
                            22 -> 32    // ENCODING_PCM_32BIT
                            4 -> 32     // ENCODING_PCM_FLOAT
                            else -> null
                        }
                    }
                    if (f.containsKey("bits-per-sample")) bits = f.getInteger("bits-per-sample")
                    break
                }
            } finally {
                ex.release()
            }
        }

        runCatching {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(context, song.uri)
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()?.let {
                    bitrate = it / 1000
                }
                if (Build.VERSION.SDK_INT >= 31) {
                    mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull()?.let { sampleRate = it }
                    mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)?.toIntOrNull()?.let {
                        if (it > 0) bits = it
                    }
                }
            } finally {
                mmr.release()
            }
        }

        if (bitrate == null && song.durationMs > 0) {
            bitrate = ((song.sizeBytes * 8) / song.durationMs).toInt() // bits/ms = kbps
        }

        val codec = when (mime) {
            "audio/flac" -> "FLAC"
            "audio/alac" -> "ALAC"
            "audio/mp4a-latm" -> "AAC"
            "audio/mpeg" -> "MP3"
            "audio/opus" -> "Opus"
            "audio/vorbis" -> "Vorbis"
            "audio/raw" -> song.extension.ifEmpty { "PCM" }
            "audio/x-ms-wma" -> "WMA"
            else -> song.extension.ifEmpty { "Audio" }
        }
        val lossless = codec in setOf("FLAC", "ALAC", "WAV", "AIFF", "AIF", "PCM", "DSF", "DFF")

        TrackTechInfo(codec, sampleRate, bits, bitrate, channels, lossless).also { cache[song.id] = it }
    }
}
