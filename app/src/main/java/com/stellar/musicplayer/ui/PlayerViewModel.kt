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
import com.stellar.musicplayer.playback.songId
import com.stellar.musicplayer.playback.toMediaItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class QueueEntry(val index: Int, val song: Song)

data class PlayerUiState(
    val connected: Boolean = false,
    val song: Song? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val queue: List<QueueEntry> = emptyList(),
    val queueIndex: Int = 0,
    val queueSize: Int = 0,
)

/** Puente entre la UI y el servicio, a través de un MediaController. */
class PlayerViewModel(app: Application) : AndroidViewModel(app) {

    private var controller: MediaController? = null
    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            refresh(rebuildQueue = events.contains(Player.EVENT_TIMELINE_CHANGED))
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
            (0 until c.mediaItemCount).mapNotNull { i ->
                MusicRepository.songById(c.getMediaItemAt(i).songId())?.let { QueueEntry(i, it) }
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

    fun cycleRepeat() {
        controller?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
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

    fun playNext(songs: List<Song>) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return playSongs(songs)
        c.addMediaItems(c.currentMediaItemIndex + 1, songs.map { it.toMediaItem() })
    }

    fun addToQueue(songs: List<Song>) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return playSongs(songs)
        c.addMediaItems(songs.map { it.toMediaItem() })
    }

    fun jumpTo(index: Int) {
        val c = controller ?: return
        c.seekToDefaultPosition(index)
        if (!c.isPlaying) {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    fun removeFromQueue(index: Int) { controller?.removeMediaItem(index) }

    fun moveInQueue(from: Int, to: Int) {
        val c = controller ?: return
        if (to !in 0 until c.mediaItemCount) return
        c.moveMediaItem(from, to)
    }

    fun clearQueue() { controller?.clearMediaItems() }

    override fun onCleared() {
        controller?.removeListener(listener)
        controller?.release()
        controller = null
    }
}
