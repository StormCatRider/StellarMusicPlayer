package com.stellar.musicplayer.ui

import android.app.Application
import android.content.ComponentName
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.stellar.musicplayer.data.MusicRepository
import com.stellar.musicplayer.data.Song
import com.stellar.musicplayer.playback.PlaybackService
import com.stellar.musicplayer.playback.QueueOrder
import com.stellar.musicplayer.playback.songId
import com.stellar.musicplayer.playback.toMediaItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** [index] = índice del MediaItem en la lista; [position] = lugar en el orden REAL de reproducción. */
data class QueueEntry(val index: Int, val song: Song, val position: Int = index)

data class PlayerUiState(
    val connected: Boolean = false,
    val song: Song? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    /** La cola en el orden en que va a sonar (respeta el aleatorio). */
    val queue: List<QueueEntry> = emptyList(),
    /** Índice del MediaItem actual. */
    val queueIndex: Int = 0,
    val queueSize: Int = 0,
    /** Lugar de la canción actual en el orden de reproducción. */
    val queuePosition: Int = 0,
)

/** Puente entre la UI y el servicio, a través de un MediaController. */
class PlayerViewModel(app: Application) : AndroidViewModel(app) {

    private var controller: MediaController? = null
    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            refresh(
                rebuildQueue = events.containsAny(
                    Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                )
            )
        }
    }

    init {
        viewModelScope.launch {
            val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
            val c = runCatching { MediaController.Builder(app, token).buildAsync().await() }.getOrNull()
                ?: return@launch
            controller = c
            c.addListener(listener)
            refresh(rebuildQueue = true)
        }
        // Si la biblioteca se recarga, se vuelven a mapear las canciones de la cola
        viewModelScope.launch {
            MusicRepository.library.collect { refresh(rebuildQueue = true) }
        }
        // Posición de reproducción
        viewModelScope.launch {
            while (isActive) {
                controller?.let { c ->
                    if (c.isPlaying) _state.update {
                        it.copy(positionMs = c.currentPosition, durationMs = c.duration.coerceAtLeast(0))
                    }
                }
                delay(250)
            }
        }
    }

    private fun refresh(rebuildQueue: Boolean) {
        val c = controller ?: return
        val queue = if (rebuildQueue) {
            // Orden real: con aleatorio, el que dicta el timeline (no el de la lista)
            QueueOrder.playOrder(c.currentTimeline, c.shuffleModeEnabled).mapIndexedNotNull { pos, i ->
                MusicRepository.songById(c.getMediaItemAt(i).songId())?.let { QueueEntry(i, it, pos) }
            }
        } else _state.value.queue
        _state.value = PlayerUiState(
            connected = true,
            song = MusicRepository.songById(c.currentMediaItem?.songId()),
            isPlaying = c.isPlaying,
            positionMs = c.currentPosition,
            durationMs = c.duration.coerceAtLeast(0),
            shuffle = c.shuffleModeEnabled,
            repeatMode = c.repeatMode,
            queue = queue,
            queueIndex = c.currentMediaItemIndex,
            queueSize = c.mediaItemCount,
            queuePosition = queue.firstOrNull { it.index == c.currentMediaItemIndex }?.position ?: c.currentMediaItemIndex,
        )
    }

    // ---------------- Acciones ----------------

    fun playPause() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition()
            c.play()
        }
    }

    /** Posición exacta (para sincronizar letras). */
    fun currentPositionMs(): Long = controller?.currentPosition ?: _state.value.positionMs

    fun next() { controller?.seekToNextMediaItem() }
    fun previous() { controller?.seekToPrevious() }

    fun seekTo(ms: Long) {
        controller?.seekTo(ms)
        _state.update { it.copy(positionMs = ms) }
    }

    fun toggleShuffle() {
        controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    }

    /** No → toda la cola → esta canción → no. Devuelve el modo nuevo (null si no hay conexión). */
    fun cycleRepeat(): Int? {
        val c = controller ?: return null
        val next = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        c.repeatMode = next
        _state.update { it.copy(repeatMode = next) }
        return next
    }

    fun playSongs(songs: List<Song>, startIndex: Int = 0, shuffle: Boolean = false) {
        val c = controller ?: return
        if (songs.isEmpty()) return
        val start = if (shuffle) songs.indices.random() else startIndex.coerceIn(0, songs.lastIndex)
        c.shuffleModeEnabled = shuffle
        c.setMediaItems(songs.map { it.toMediaItem() }, start, 0)
        c.prepare()
        c.play()
    }

    /** Justo después de la canción actual (también con aleatorio activado). */
    fun playNext(songs: List<Song>) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return playSongs(songs)
        val items = songs.map { it.toMediaItem() }
        if (!QueueOrder.playNext(items)) c.addMediaItems(c.currentMediaItemIndex + 1, items)
    }

    /** Al final de la cola real (también con aleatorio activado). */
    fun addToQueue(songs: List<Song>) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return playSongs(songs)
        val items = songs.map { it.toMediaItem() }
        if (!QueueOrder.addToEnd(items)) c.addMediaItems(items)
    }

    fun jumpTo(index: Int) {
        val c = controller ?: return
        c.seekToDefaultPosition(index)
        if (!c.isPlaying) {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    /** Quita la canción en la [position] del orden real. Devuelve lo necesario para deshacer. */
    fun removeFromQueue(position: Int): QueueOrder.Removed? {
        QueueOrder.remove(position)?.let { return it }
        // Respaldo si no hay acceso directo al reproductor (sin aleatorio el orden = la lista)
        _state.value.queue.getOrNull(position)?.let { controller?.removeMediaItem(it.index) }
        return null
    }

    fun undoRemove(r: QueueOrder.Removed) = QueueOrder.undo(r)

    /** Mueve de la posición [from] a [to] en el orden real de reproducción. */
    fun moveInQueue(from: Int, to: Int) {
        val c = controller ?: return
        if (to !in 0 until c.mediaItemCount) return
        if (!QueueOrder.move(from, to) && !c.shuffleModeEnabled) c.moveMediaItem(from, to)
    }

    fun clearQueue() { controller?.clearMediaItems() }

    override fun onCleared() {
        controller?.removeListener(listener)
        controller?.release()
        controller = null
    }
}
