package com.stellar.musicplayer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.stellar.musicplayer.MainActivity
import com.stellar.musicplayer.R
import com.stellar.musicplayer.data.ArtworkLoader
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.data.Song

object WidgetUpdater {
    const val ACTION_PREV = "com.stellar.musicplayer.widget.PREV"
    const val ACTION_TOGGLE = "com.stellar.musicplayer.widget.TOGGLE"
    const val ACTION_NEXT = "com.stellar.musicplayer.widget.NEXT"

    private fun ids(context: Context): IntArray =
        AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, StellarWidgetProvider::class.java))

    /** Llamado por el servicio cuando cambia la canción o el estado. */
    suspend fun update(context: Context, song: Song?, isPlaying: Boolean) {
        if (ids(context).isEmpty()) return
        val art = song?.let { ArtworkLoader.load(context, it, 320) }
        push(context, song?.title, song?.artist, isPlaying, art)
    }

    /** Estado inicial (servicio apagado): muestra la última canción guardada. */
    fun pushIdle(context: Context) {
        val snap = SettingsStore.loadSnapshot()
        push(context, snap?.title?.ifEmpty { null }, snap?.artist?.ifEmpty { null }, false, null)
    }

    private fun push(context: Context, title: String?, artist: String?, isPlaying: Boolean, art: android.graphics.Bitmap?) {
        val widgetIds = ids(context)
        if (widgetIds.isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.widget_stellar).apply {
            setTextViewText(R.id.widget_title, title ?: context.getString(R.string.widget_empty))
            setTextViewText(R.id.widget_artist, artist ?: context.getString(R.string.widget_hint))
            if (art != null) setImageViewBitmap(R.id.widget_art, art)
            else setImageViewResource(R.id.widget_art, R.drawable.stellar_vinyl_cat)
            setImageViewResource(R.id.widget_play, if (isPlaying) R.drawable.ic_w_pause else R.drawable.ic_w_play)
            setOnClickPendingIntent(R.id.widget_prev, action(context, ACTION_PREV))
            setOnClickPendingIntent(R.id.widget_play, action(context, ACTION_TOGGLE))
            setOnClickPendingIntent(R.id.widget_next, action(context, ACTION_NEXT))
            setOnClickPendingIntent(R.id.widget_art, openApp(context))
        }
        AppWidgetManager.getInstance(context).updateAppWidget(widgetIds, views)
    }

    private fun action(context: Context, action: String): PendingIntent =
        PendingIntent.getBroadcast(
            context, action.hashCode(),
            Intent(context, WidgetActionReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun openApp(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
}
