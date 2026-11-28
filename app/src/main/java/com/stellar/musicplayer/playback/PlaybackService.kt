package com.stellar.musicplayer.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.stellar.musicplayer.MainActivity
import com.stellar.musicplayer.R
import com.stellar.musicplayer.data.MusicRepository
import com.stellar.musicplayer.data.PlaybackSnapshot
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

/**
 * Servicio de reproducción (Media3). Da:
 * notificación + pantalla de bloqueo, botones Bluetooth, Android Auto,
 * ecualizador, fundido entre canciones, temporizador, reanudar al conectar audífonos y widget.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private lateinit var player: ExoPlayer
    private var session: MediaLibrarySession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var lastTransitionAuto = false
    private var deviceCallback: AudioDeviceCallback? = null

    override fun onCreate() {
        super.onCreate()

        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        player = ExoPlayer.Builder(this)
            .setAudioAttributes(attrs, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true) // pausa al desconectar audífonos
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        val audioSessionId = Util.generateAudioSessionIdV21(this)
        player.audioSessionId = audioSessionId
        AudioEffects.attach(audioSessionId)
        player.addListener(playerListener)

        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        session = MediaLibrarySession.Builder(this, player, LibraryCallback())
            .setSessionActivity(openApp)
            .build()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(R.drawable.ic_stat_stellar)
            }
        )

        // Restaurar la última cola cuando la biblioteca esté lista
        scope.launch { MusicRepository.ensureLoaded() }
        scope.launch {
            MusicRepository.library.first { it.songs.isNotEmpty() }
            if (player.mediaItemCount == 0) restoreSnapshot()
        }

        startFadeLoop()
        startSleepTimerWatcher()
        startPositionSaver()
        registerHeadphoneCallback()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Si no está sonando nada al cerrar la app desde recientes, se detiene el servicio
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        saveSnapshot()
        scope.cancel()
        deviceCallback?.let { getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(it) }
        AudioEffects.release()
        session?.release()
        session = null
        player.release()
        super.onDestroy()
    }

    // ---------------- Estado / widget ----------------

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            lastTransitionAuto = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
            saveSnapshot()
            updateWidget()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) saveSnapshot()
            updateWidget()
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) saveSnapshot()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK) lastTransitionAuto = false
        }
    }

    private fun saveSnapshot() {
        if (player.mediaItemCount == 0) return
        val ids = (0 until player.mediaItemCount).mapNotNull { player.getMediaItemAt(it).songId() }
        val meta = player.currentMediaItem?.mediaMetadata
        SettingsStore.saveSnapshot(
            PlaybackSnapshot(
                ids = ids,
                index = player.currentMediaItemIndex,
                positionMs = player.currentPosition,
                title = meta?.title?.toString() ?: "",
                artist = meta?.artist?.toString() ?: "",
            )
        )
    }

    private fun restoreSnapshot(): Boolean {
        val snap = SettingsStore.loadSnapshot() ?: return false
        val items = snap.ids.mapNotNull { MusicRepository.songById(it)?.toMediaItem() }
        if (items.isEmpty()) return false
        player.setMediaItems(items, snap.index.coerceIn(0, items.lastIndex), snap.positionMs)
        player.prepare()
        updateWidget()
        return true
    }

    private fun updateWidget() {
        val song = MusicRepository.songById(player.currentMediaItem?.songId())
        val playing = player.isPlaying
        scope.launch { WidgetUpdater.update(this@PlaybackService, song, playing) }
    }

    private fun startPositionSaver() = scope.launch {
        while (isActive) {
            delay(15_000)
            if (player.isPlaying) saveSnapshot()
        }
    }

    // ---------------- Fundido entre canciones ----------------

    private fun startFadeLoop() = scope.launch {
        while (isActive) {
            val cf = SettingsStore.state.value.crossfadeMs
            val target = if (cf <= 0 || player.mediaItemCount == 0) 1f else {
                val pos = player.currentPosition
                val dur = player.duration
                var v = 1f
                if (lastTransitionAuto && pos < cf) v = min(v, pos.toFloat() / cf)
                val hasNext = player.hasNextMediaItem()
                if (hasNext && dur != C.TIME_UNSET && dur > cf * 2L) {
                    val remaining = dur - pos
                    if (remaining < cf) v = min(v, remaining.toFloat() / cf)
                }
                v.coerceIn(0f, 1f)
            }
            if (abs(player.volume - target) > 0.01f) player.volume = target
            delay(if (cf > 0 && player.isPlaying) 50 else 300)
        }
    }

    // ---------------- Temporizador ----------------

    private fun startSleepTimerWatcher() = scope.launch {
        SleepTimer.endAt.collectLatest { end ->
            if (end != null) {
                val wait = end - System.currentTimeMillis()
                if (wait > 0) delay(wait)
                // Bajar el volumen suavemente antes de pausar
                val start = player.volume
                for (i in 10 downTo 0) {
                    player.volume = start * i / 10f
                    delay(150)
                }
                player.pause()
                player.volume = 1f
                SleepTimer.cancel()
            }
        }
    }

    // ---------------- Reanudar al conectar audífonos ----------------

    private fun registerHeadphoneCallback() {
        val types = mutableSetOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_USB_HEADSET,
        )
        if (Build.VERSION.SDK_INT >= 31) types += AudioDeviceInfo.TYPE_BLE_HEADSET

        var initial = true
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                // La primera llamada lista los dispositivos ya conectados: se ignora
                if (initial) {
                    initial = false
                    return
                }
                if (!SettingsStore.state.value.resumeOnHeadphones) return
                val isHeadphone = addedDevices.any { it.isSink && it.type in types }
                if (isHeadphone && !player.isPlaying && player.mediaItemCount > 0) {
                    scope.launch {
                        delay(1200) // dar tiempo a que Android cambie la salida de audio
                        if (player.playbackState == Player.STATE_IDLE) player.prepare()
                        player.play()
                    }
                }
            }
        }
        getSystemService(AudioManager::class.java).registerAudioDeviceCallback(cb, Handler(Looper.getMainLooper()))
        deviceCallback = cb
    }

    // ---------------- Biblioteca para Android Auto / controladores ----------------

    private inner class LibraryCallback : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(BrowseTree.root(), params))

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            MusicRepository.ensureLoaded()
            val all = BrowseTree.children(parentId)
            val from = (page * pageSize).coerceAtMost(all.size)
            val to = (from + pageSize).coerceAtMost(all.size)
            LibraryResult.ofItemList(ImmutableList.copyOf(all.subList(from, to)), params)
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> = scope.future {
            MusicRepository.ensureLoaded()
            val item = BrowseTree.item(mediaId)
            if (item != null) LibraryResult.ofItem(item, null) else LibraryResult.ofError(ERROR_BAD_VALUE)
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> = scope.future {
            MusicRepository.ensureLoaded()
            mediaItems.flatMap { BrowseTree.resolve(it) }.toMutableList()
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            MusicRepository.ensureLoaded()
            val (items, index) = BrowseTree.expand(mediaItems, startIndex)
            MediaSession.MediaItemsWithStartPosition(
                items,
                index.coerceIn(0, (items.size - 1).coerceAtLeast(0)),
                startPositionMs
            )
        }

        /** Botón "play" de audífonos/sistema cuando la app estaba cerrada. */
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            MusicRepository.ensureLoaded()
            val snap = SettingsStore.loadSnapshot()
            val items = snap?.ids?.mapNotNull { MusicRepository.songById(it)?.toMediaItem() }.orEmpty()
            MediaSession.MediaItemsWithStartPosition(
                items,
                (snap?.index ?: 0).coerceIn(0, (items.size - 1).coerceAtLeast(0)),
                snap?.positionMs ?: 0L
            )
        }
    }

    private companion object {
        const val ERROR_BAD_VALUE = -3
    }
}
