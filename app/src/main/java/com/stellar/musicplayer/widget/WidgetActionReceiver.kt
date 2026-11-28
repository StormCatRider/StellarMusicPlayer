package com.stellar.musicplayer.widget

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.stellar.musicplayer.playback.PlaybackService

/** Recibe los toques del widget y los manda al servicio mediante un MediaController. */
class WidgetActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pending = goAsync()
        val appContext = context.applicationContext
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        val handler = Handler(Looper.getMainLooper())

        future.addListener({
            val controller = runCatching { future.get() }.getOrNull()
            if (controller == null) {
                pending.finish()
                return@addListener
            }
            fun perform() {
                when (action) {
                    WidgetUpdater.ACTION_TOGGLE ->
                        if (controller.isPlaying) controller.pause() else {
                            if (controller.playbackState == Player.STATE_IDLE) controller.prepare()
                            controller.play()
                        }
                    WidgetUpdater.ACTION_NEXT -> controller.seekToNextMediaItem()
                    WidgetUpdater.ACTION_PREV -> controller.seekToPrevious()
                }
            }
            // Si el servicio acaba de arrancar, la cola aún se está restaurando
            val delayMs = if (controller.mediaItemCount == 0) 1500L else 0L
            handler.postDelayed({
                perform()
                handler.postDelayed({
                    controller.release()
                    pending.finish()
                }, 800)
            }, delayMs)
        }, ContextCompat.getMainExecutor(appContext))
    }
}
