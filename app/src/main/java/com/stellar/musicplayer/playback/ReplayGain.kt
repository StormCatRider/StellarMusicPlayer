package com.stellar.musicplayer.playback

import androidx.annotation.OptIn
import androidx.media3.common.Metadata
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.id3.InternalFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment

/** Ganancias ReplayGain leídas de las etiquetas del archivo (en dB). */
data class ReplayGainInfo(val trackGain: Float?, val albumGain: Float?)

@OptIn(UnstableApi::class)
object ReplayGain {

    fun read(tracks: Tracks): ReplayGainInfo {
        var track: Float? = null
        var album: Float? = null
        for (group in tracks.groups) {
            for (i in 0 until group.length) {
                val md: Metadata = group.getTrackFormat(i).metadata ?: continue
                for (j in 0 until md.length()) {
                    val (key, value) = when (val e = md.get(j)) {
                        is VorbisComment -> e.key to e.value
                        is TextInformationFrame -> (e.description ?: "") to (e.values.firstOrNull() ?: "")
                        is InternalFrame -> e.description to e.text
                        else -> continue
                    }
                    when (key.lowercase()) {
                        "replaygain_track_gain" -> track = parse(value)
                        "replaygain_album_gain" -> album = parse(value)
                    }
                }
            }
        }
        return ReplayGainInfo(track, album)
    }

    private fun parse(value: String): Float? =
        value.lowercase().replace("db", "").trim().replace(',', '.').toFloatOrNull()
}
