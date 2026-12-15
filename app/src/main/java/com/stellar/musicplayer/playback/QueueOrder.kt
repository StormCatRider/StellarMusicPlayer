package com.stellar.musicplayer.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import com.stellar.musicplayer.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Orden REAL de reproducción de la cola.
 *
 * Con aleatorio activado, ExoPlayer toca las canciones en un "orden aleatorio" distinto al de la
 * lista (índices de MediaItem). Antes la pantalla de Cola mostraba el orden de la lista, por eso
 * no coincidía con lo que sonaba. Aquí todo se expresa en orden de reproducción.
 *
 * Para reordenar con aleatorio activado se reemplaza el orden aleatorio por uno propio
 * ([ShuffleOrder.DefaultShuffleOrder] con los índices elegidos), sin cortar la canción actual.
 * La app y el servicio comparten proceso, así que se trabaja directo sobre el ExoPlayer
 * (siempre en el hilo principal).
 */
@OptIn(UnstableApi::class)
object QueueOrder {
    @Volatile var player: ExoPlayer? = null

    /** Índices de MediaItem en el orden en que van a sonar. */
    fun playOrder(timeline: Timeline, shuffle: Boolean): List<Int> {
        if (timeline.isEmpty) return emptyList()
        val out = ArrayList<Int>(timeline.windowCount)
        var i = timeline.getFirstWindowIndex(shuffle)
        while (i != C.INDEX_UNSET && out.size < timeline.windowCount) {
            out += i
            i = timeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, shuffle)
        }
        return out
    }

    private fun order(p: ExoPlayer) = playOrder(p.currentTimeline, p.shuffleModeEnabled)

    private fun setShuffle(p: ExoPlayer, order: List<Int>) {
        p.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(order.toIntArray(), System.nanoTime()))
    }

    /** Mueve la canción de la posición [from] a la posición [to] (posiciones en orden de reproducción). */
    fun move(from: Int, to: Int): Boolean {
        val p = player ?: return false
        val n = p.mediaItemCount
        if (from !in 0 until n || to !in 0 until n || from == to) return true
        if (!p.shuffleModeEnabled) {
            p.moveMediaItem(from, to)
        } else {
            val o = order(p).toMutableList()
            o.add(to, o.removeAt(from))
            setShuffle(p, o)
        }
        return true
    }

    /** "Reproducir siguiente": justo después de la actual, también con aleatorio. */
    fun playNext(items: List<MediaItem>): Boolean {
        val p = player ?: return false
        if (p.mediaItemCount == 0 || items.isEmpty()) return false
        val ins = p.currentMediaItemIndex + 1
        if (!p.shuffleModeEnabled) {
            p.addMediaItems(ins, items)
            return true
        }
        val before = order(p)
        val cur = p.currentMediaItemIndex
        p.addMediaItems(ins, items)
        val k = items.size
        val shifted = before.map { if (it >= ins) it + k else it }.toMutableList()
        val at = shifted.indexOf(cur) + 1
        shifted.addAll(at, (ins until ins + k).toList())
        setShuffle(p, shifted)
        return true
    }

    /** "Añadir al final": al final del orden real, también con aleatorio. */
    fun addToEnd(items: List<MediaItem>): Boolean {
        val p = player ?: return false
        if (p.mediaItemCount == 0 || items.isEmpty()) return false
        if (!p.shuffleModeEnabled) {
            p.addMediaItems(items)
            return true
        }
        val before = order(p)
        val start = p.mediaItemCount
        p.addMediaItems(items)
        setShuffle(p, before + (start until start + items.size))
        return true
    }

    /** Lo necesario para deshacer un "Quitar". */
    data class Removed(val item: MediaItem, val mediaIndex: Int, val position: Int)

    /** Quita la canción en la posición [position] (orden de reproducción). */
    fun remove(position: Int): Removed? {
        val p = player ?: return null
        val o = order(p)
        val mediaIndex = o.getOrNull(position) ?: return null
        val item = p.getMediaItemAt(mediaIndex)
        p.removeMediaItem(mediaIndex)
        return Removed(item, mediaIndex, position)
    }

    /** Deshace un [remove]: la canción regresa al mismo lugar. */
    fun undo(r: Removed) {
        val p = player ?: return
        val idx = r.mediaIndex.coerceIn(0, p.mediaItemCount)
        if (!p.shuffleModeEnabled) {
            p.addMediaItem(idx, r.item)
            return
        }
        val before = order(p)
        p.addMediaItem(idx, r.item)
        val o = before.map { if (it >= idx) it + 1 else it }.toMutableList()
        o.add(r.position.coerceIn(0, o.size), idx)
        setShuffle(p, o)
    }

    /**
     * Ejecuta [block] (que reescribe el archivo de la canción) sin que el reproductor lo tenga abierto.
     * Si es la actual o la siguiente (ya precargada), se detiene y después sigue en el mismo segundo.
     */
    suspend fun <T> withSongReleased(songId: Long, block: suspend () -> T): T = withContext(Dispatchers.Main.immediate) {
        val p = player
        val inUse = p != null && p.playbackState != Player.STATE_IDLE &&
            listOf(p.currentMediaItemIndex, p.nextMediaItemIndex).any {
                it in 0 until p.mediaItemCount && p.getMediaItemAt(it).songId() == songId
            }
        if (inUse) p?.stop()
        try {
            block()
        } finally {
            if (inUse) player?.let { if (it.playbackState == Player.STATE_IDLE) it.prepare() }
        }
    }

    /** Actualiza título, artista, etc. de una canción en la cola (notificación, bloqueo) sin cortarla. */
    fun refresh(song: Song) {
        val p = player ?: return
        for (i in 0 until p.mediaItemCount) {
            val old = p.getMediaItemAt(i)
            if (old.songId() == song.id) p.replaceMediaItem(i, song.toMediaItem(old.mediaId))
        }
    }

    /** Al reconstruir el reproductor (Hi-Fi) se conserva el orden aleatorio. */
    fun copyShuffle(from: ExoPlayer, to: ExoPlayer) {
        if (!from.shuffleModeEnabled || from.mediaItemCount == 0) return
        val o = order(from)
        if (o.size == to.mediaItemCount) setShuffle(to, o)
    }
}
