package com.stellar.musicplayer.playback

import com.stellar.musicplayer.data.t
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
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
import com.stellar.musicplayer.data.StatsDb
import com.stellar.musicplayer.data.TrackInfoReader
import com.stellar.musicplayer.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow

/**
 * Servicio de reproducción (Media3). Da:
 * notificación + pantalla de bloqueo, botones Bluetooth, Android Auto, ecualizador,
 * fundido, temporizador, reanudar con audífonos, widget, historial (stats/mixes),
 * análisis de audio (fondo animado), ReplayGain, modo Hi-Fi bit-perfect y modo coche.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private lateinit var player: ExoPlayer
    private var session: MediaLibrarySession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var audioManager: AudioManager
    private var audioSessionId = 0
    private var lastTransitionAuto = false
    private var deviceCallback: AudioDeviceCallback? = null

    // Historial de la canción actual
    private var curPath: String? = null
    private var curStart = 0L
    private var curDuration = 0L
    private var listenedMs = 0L

    // ReplayGain
    private var replayGain = ReplayGainInfo(null, null)
    private var rgVolume = 1f
    /** Volumen base (fundido × ReplayGain) antes del anti-chasquido. */
    private var baseVolume = 1f

    // Bit-perfect
    private var lastBitPerfectRate = 0

    private val platformMediaAttrs: android.media.AudioAttributes by lazy {
        android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(AudioManager::class.java)
        audioSessionId = Util.generateAudioSessionIdV21(this)
        AudioEffects.attach(audioSessionId)
        player = createPlayer(SettingsStore.state.value.hifiMode)
        // El modo de repetición elegido sigue igual aunque Android haya cerrado el servicio
        player.repeatMode = SettingsStore.loadRepeatMode()
        QueueOrder.player = player
        AudioEffects.volumeHook = { player.volume = baseVolume * AudioEffects.duck }

        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        session = MediaLibrarySession.Builder(this, player, LibraryCallback())
            .setSessionActivity(openApp)
            .setBitmapLoader(StellarBitmapLoader(this))
            .build()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(R.drawable.ic_stat_stellar)
            }
        )

        scope.launch { MusicRepository.ensureLoaded() }
        scope.launch {
            MusicRepository.library.first { it.songs.isNotEmpty() }
            if (player.mediaItemCount == 0) restoreSnapshot()
        }

        // Cambios de modo Hi-Fi o normalización
        scope.launch {
            SettingsStore.state.map { it.hifiMode }.distinctUntilChanged().drop(1).collect {
                rebuildPlayer(it)
                applyBitPerfect()
                applyGain()
            }
        }
        scope.launch {
            SettingsStore.state.map { it.normalization to it.normalizationAlbum }.distinctUntilChanged().collect { applyGain() }
        }

        startFadeLoop()
        startSleepTimerWatcher()
        startTicker()
        registerDeviceCallback()
        updateDeviceName()
        applyBitPerfect()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        finishPlay(autoEnded = false)
        saveSnapshot()
        scope.cancel()
        deviceCallback?.let { audioManager.unregisterAudioDeviceCallback(it) }
        AudioEffects.volumeHook = null
        QueueOrder.player = null
        AudioEffects.release()
        session?.release()
        session = null
        player.release()
        CarMode.exit()
        super.onDestroy()
    }

    // ---------------- Creación del reproductor ----------------

    /**
     * Normal: salida PCM 16 bit con análisis de audio (fondo animado).
     * Hi-Fi: salida en float (alta resolución), sin procesadores de audio.
     */
    private fun createPlayer(hifi: Boolean): ExoPlayer {
        val tap = TeeAudioProcessor(LevelTap())
        val renderers = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(hifi)
                .setAudioProcessors(arrayOf<AudioProcessor>(tap))
                .build()
        }
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        return ExoPlayer.Builder(this, renderers)
            .setAudioAttributes(attrs, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .also {
                it.audioSessionId = audioSessionId
                it.addListener(playerListener)
                it.addAnalyticsListener(analyticsListener)
            }
    }

    /** Al cambiar el modo Hi-Fi se cambia el reproductor sin perder la cola. */
    private fun rebuildPlayer(hifi: Boolean) {
        val old = player
        val items = (0 until old.mediaItemCount).map { old.getMediaItemAt(it) }
        val index = old.currentMediaItemIndex
        val position = old.currentPosition
        val playWhenReady = old.playWhenReady
        val shuffle = old.shuffleModeEnabled
        val repeat = old.repeatMode
        old.removeListener(playerListener)
        old.removeAnalyticsListener(analyticsListener)

        val fresh = createPlayer(hifi)
        if (items.isNotEmpty()) {
            fresh.setMediaItems(items, index, position)
            fresh.shuffleModeEnabled = shuffle
            QueueOrder.copyShuffle(old, fresh) // mismo orden aleatorio que antes
            fresh.repeatMode = repeat
            fresh.prepare()
            fresh.playWhenReady = playWhenReady
        }
        session?.player = fresh
        player = fresh
        QueueOrder.player = fresh
        old.release()
    }

    private val analyticsListener = object : AnalyticsListener {
        override fun onAudioTrackInitialized(
            eventTime: AnalyticsListener.EventTime,
            audioTrackConfig: AudioSink.AudioTrackConfig
        ) {
            val bits = when (audioTrackConfig.encoding) {
                C.ENCODING_PCM_8BIT -> 8
                C.ENCODING_PCM_16BIT -> 16
                C.ENCODING_PCM_24BIT -> 24
                C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 32
                else -> null
            }
            OutputInfo.setFormat(audioTrackConfig.sampleRate, bits, Integer.bitCount(audioTrackConfig.channelConfig))
            updateDeviceName()
        }
    }

    // ---------------- Eventos del reproductor ----------------

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val auto = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
            finishPlay(autoEnded = auto)
            startPlay(mediaItem)
            lastTransitionAuto = auto
            saveSnapshot()
            updateWidget()
            applyBitPerfect()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying && curPath == null) startPlay(player.currentMediaItem)
            if (!isPlaying) saveSnapshot()
            updateWidget()
        }

        override fun onRepeatModeChanged(repeatMode: Int) = SettingsStore.saveRepeatMode(repeatMode)

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) saveSnapshot()
        }

        // Al editar etiquetas cambian los datos de la canción sin cambiar de canción
        override fun onMediaMetadataChanged(mediaMetadata: androidx.media3.common.MediaMetadata) = updateWidget()

        override fun onTracksChanged(tracks: Tracks) {
            replayGain = ReplayGain.read(tracks)
            applyGain()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                lastTransitionAuto = false
                updateWidget()
            }
        }
    }

    // ---------------- Historial de reproducción ----------------

    private fun startPlay(item: MediaItem?) {
        curPath = MusicRepository.songById(item?.songId())?.path
        curStart = System.currentTimeMillis()
        curDuration = 0L
        listenedMs = 0L
    }

    private fun finishPlay(autoEnded: Boolean) {
        val path = curPath ?: return
        val listened = listenedMs
        val dur = curDuration
        if (listened >= 1000) {
            val completed = autoEnded || (dur > 0 && listened >= dur * 0.8)
            val skipped = !completed && listened < 30_000 && (dur <= 0 || listened < dur * 0.3)
            if (completed || skipped || listened >= 30_000) {
                StatsDb.record(path, curStart, listened, completed, skipped)
            }
        }
        curPath = null
        listenedMs = 0L
    }

    /** Cuenta el tiempo escuchado y guarda la posición de vez en cuando. */
    private fun startTicker() = scope.launch {
        var last = System.currentTimeMillis()
        var sinceSave = 0L
        var sinceWidget = 0L
        while (isActive) {
            delay(1000)
            val now = System.currentTimeMillis()
            val dt = now - last
            last = now
            if (player.isPlaying) {
                listenedMs += dt
                if (player.duration != C.TIME_UNSET) curDuration = player.duration
                sinceSave += dt
                if (sinceSave > 15_000) {
                    saveSnapshot()
                    sinceSave = 0
                }
                // Línea de tiempo del widget compacto (cada 2 s, solo si hay uno en pantalla)
                sinceWidget += dt
                if (sinceWidget >= 2000) {
                    sinceWidget = 0
                    if (WidgetUpdater.hasSmall(this@PlaybackService)) {
                        WidgetUpdater.updateProgress(this@PlaybackService, player.currentPosition, curDuration)
                    }
                }
            }
        }
    }

    // ---------------- Reanudar / widget ----------------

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
        val pos = player.currentPosition
        val dur = player.duration.takeIf { it != C.TIME_UNSET } ?: song?.durationMs ?: 0L
        scope.launch { WidgetUpdater.update(this@PlaybackService, song, playing, pos, dur) }
    }

    // ---------------- Volumen: fundido + ReplayGain ----------------

    private fun applyGain() {
        val s = SettingsStore.state.value
        val gain: Float? = when {
            !s.normalization || s.hifiMode -> null
            s.normalizationAlbum -> replayGain.albumGain ?: replayGain.trackGain
            else -> replayGain.trackGain ?: replayGain.albumGain
        }
        if (gain == null) {
            rgVolume = 1f
            AudioEffects.setLoudnessGain(0)
        } else if (gain <= 0f) {
            rgVolume = 10f.pow(gain / 20f)
            AudioEffects.setLoudnessGain(0)
        } else {
            rgVolume = 1f
            AudioEffects.setLoudnessGain((gain * 100).toInt())
        }
    }

    private fun startFadeLoop() = scope.launch {
        while (isActive) {
            val s = SettingsStore.state.value
            val cf = if (s.hifiMode) 0 else s.crossfadeMs
            var fade = 1f
            if (cf > 0 && player.mediaItemCount > 0) {
                val pos = player.currentPosition
                val dur = player.duration
                if (lastTransitionAuto && pos < cf) fade = min(fade, pos.toFloat() / cf)
                if (player.hasNextMediaItem() && dur != C.TIME_UNSET && dur > cf * 2L) {
                    val remaining = dur - pos
                    if (remaining < cf) fade = min(fade, remaining.toFloat() / cf)
                }
            }
            val base = if (s.hifiMode) 1f else (fade.coerceIn(0f, 1f) * rgVolume)
            baseVolume = base
            // AudioEffects.duck baja el volumen un instante al cambiar efectos (evita chasquidos)
            val target = base * AudioEffects.duck
            if (abs(player.volume - target) > 0.005f) player.volume = target
            delay(
                when {
                    AudioEffects.ducking -> 8
                    cf > 0 && player.isPlaying -> 50
                    else -> 300
                }
            )
        }
    }

    // ---------------- Temporizador ----------------

    private fun startSleepTimerWatcher() = scope.launch {
        SleepTimer.endAt.collectLatest { end ->
            if (end != null) {
                val wait = end - System.currentTimeMillis()
                if (wait > 0) delay(wait)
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

    // ---------------- Dispositivos: audífonos, coche, DAC ----------------

    private val headphoneTypes: Set<Int> by lazy {
        buildSet {
            add(AudioDeviceInfo.TYPE_WIRED_HEADSET)
            add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
            add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
            add(AudioDeviceInfo.TYPE_USB_HEADSET)
            add(AudioDeviceInfo.TYPE_USB_DEVICE)
            if (Build.VERSION.SDK_INT >= 31) add(AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
    }

    private fun isCar(d: AudioDeviceInfo): Boolean =
        d.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP &&
            d.productName?.toString() in SettingsStore.state.value.carDevices

    private fun registerDeviceCallback() {
        var initial = true
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                if (initial) {
                    // La primera llamada lista lo ya conectado: solo revisa si ya estamos en el coche
                    initial = false
                    if (addedDevices.any { it.isSink && isCar(it) }) CarMode.enter()
                    return
                }
                updateDeviceName()
                applyBitPerfect()
                val sinks = addedDevices.filter { it.isSink }
                if (sinks.any { isCar(it) }) {
                    CarMode.enter()
                    notifyCarMode()
                }
                if (!SettingsStore.state.value.resumeOnHeadphones) return
                if (sinks.any { it.type in headphoneTypes } && !player.isPlaying && player.mediaItemCount > 0) {
                    scope.launch {
                        delay(1200) // dar tiempo a que Android cambie la salida
                        if (player.playbackState == Player.STATE_IDLE) player.prepare()
                        player.play()
                    }
                }
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                updateDeviceName()
                applyBitPerfect()
                if (removedDevices.any { it.isSink && isCar(it) }) CarMode.exit()
            }
        }
        audioManager.registerAudioDeviceCallback(cb, Handler(Looper.getMainLooper()))
        deviceCallback = cb
    }

    private fun updateDeviceName() {
        val outs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        fun find(vararg types: Int) = outs.firstOrNull { it.type in types }
        val usb = find(AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET)
        val bt = find(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        val wired = find(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET)
        val name = when {
            usb != null -> (t("USB DAC", "DAC USB") + " ${usb.productName ?: ""}").trim()
            bt != null -> "Bluetooth ${bt.productName ?: ""}".trim()
            wired != null -> t("Wired headphones", "Audífonos con cable")
            else -> t("Phone speaker", "Bocina del teléfono")
        }
        OutputInfo.setDevice(name)
    }

    private fun notifyCarMode() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("car_mode", t("Car mode", "Modo coche"), NotificationManager.IMPORTANCE_HIGH)
        )
        val open = PendingIntent.getActivity(
            this, 2,
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_CAR_MODE, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(this, "car_mode")
            .setSmallIcon(R.drawable.ic_stat_stellar)
            .setContentTitle(t("Car mode ready", "Modo coche listo"))
            .setContentText(t("Tap to open Stellar in car mode", "Toca para abrir Stellar en modo coche"))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { NotificationManagerCompat.from(this).notify(7, n) }
    }

    // ---------------- Hi-Fi: bit-perfect por USB DAC ----------------

    private fun applyBitPerfect() {
        if (!SettingsStore.state.value.hifiMode) {
            if (Build.VERSION.SDK_INT >= 34) clearMixer()
            OutputInfo.setBitPerfect(null, false)
            lastBitPerfectRate = 0
            return
        }
        if (Build.VERSION.SDK_INT < 34) {
            OutputInfo.setBitPerfect(t("Bit-perfect needs Android 14 or newer", "Bit-perfect requiere Android 14 o más nuevo"), false)
            return
        }
        applyBitPerfect34()
    }

    @RequiresApi(34)
    private fun clearMixer() {
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
            .forEach { runCatching { audioManager.clearPreferredMixerAttributes(platformMediaAttrs, it) } }
    }

    @RequiresApi(34)
    private fun applyBitPerfect34() {
        val usb = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
        if (usb == null) {
            OutputInfo.setBitPerfect(t("Connect a USB DAC for bit-perfect", "Conecta un DAC USB para bit-perfect"), false)
            lastBitPerfectRate = 0
            return
        }
        val song = MusicRepository.songById(player.currentMediaItem?.songId())
        scope.launch {
            val rate = song?.let { TrackInfoReader.read(this@PlaybackService, it).sampleRateHz }
            val modes = runCatching { audioManager.getSupportedMixerAttributes(usb) }.getOrDefault(emptyList())
                .filter { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
            if (modes.isEmpty()) {
                OutputInfo.setBitPerfect(t("This DAC doesn't offer bit-perfect mode", "Este DAC no ofrece modo bit-perfect"), false)
                return@launch
            }
            val match = modes.firstOrNull { it.format.sampleRate == rate && it.format.encoding == AudioFormat.ENCODING_PCM_FLOAT }
                ?: modes.firstOrNull { it.format.sampleRate == rate }
                ?: modes.maxBy { it.format.sampleRate }
            val ok = runCatching { audioManager.setPreferredMixerAttributes(platformMediaAttrs, usb, match) }.getOrDefault(false)
            val khz = match.format.sampleRate / 1000f
            OutputInfo.setBitPerfect(
                if (ok) t("Bit-perfect on · ${if (khz % 1f == 0f) khz.toInt() else khz} kHz", "Bit-perfect activo · ${if (khz % 1f == 0f) khz.toInt() else khz} kHz") else t("Couldn't turn on bit-perfect", "No se pudo activar bit-perfect"),
                ok,
            )
            // Si cambió la frecuencia, reabrir la salida para que use el nuevo mezclador
            if (ok && match.format.sampleRate != lastBitPerfectRate && player.mediaItemCount > 0) {
                lastBitPerfectRate = match.format.sampleRate
                val pos = player.currentPosition
                val wasPlaying = player.playWhenReady
                player.stop()
                player.prepare()
                player.seekTo(pos)
                player.playWhenReady = wasPlaying
            }
        }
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
