package com.stellar.musicplayer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.view.KeyEvent
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import androidx.media3.session.MediaButtonReceiver
import com.stellar.musicplayer.MainActivity
import com.stellar.musicplayer.R
import com.stellar.musicplayer.data.ArtworkLoader
import com.stellar.musicplayer.data.CoverColor
import com.stellar.musicplayer.data.CoverKind
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.data.Song

/**
 * Actualiza los dos widgets:
 * - Grande (WALKMAN Home): portada grande arriba.
 * - Compacto: portada pequeña a la izquierda, título, controles y línea de tiempo.
 *
 * Los botones envían "botones multimedia" estándar de Android (como los de unos audífonos)
 * al MediaButtonReceiver de Media3: funciona aunque la app esté cerrada.
 */
object WidgetUpdater {

    private data class Last(
        val title: String?,
        val artist: String?,
        val playing: Boolean,
        val art: Bitmap?,
        val tint: Int?,
        val positionMs: Long,
        val durationMs: Long,
    )

    @Volatile private var last: Last? = null

    private fun ids(context: Context, cls: Class<*>): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, cls))

    fun hasAny(context: Context) =
        ids(context, StellarWidgetProvider::class.java).isNotEmpty() ||
            ids(context, StellarWidgetSmallProvider::class.java).isNotEmpty()

    fun hasSmall(context: Context) = ids(context, StellarWidgetSmallProvider::class.java).isNotEmpty()

    /** Llamado por el servicio cuando cambia la canción o el estado. */
    suspend fun update(context: Context, song: Song?, isPlaying: Boolean, positionMs: Long, durationMs: Long) {
        if (!hasAny(context)) return
        val art = song?.let { ArtworkLoader.load(context, it, 320) }
        val settings = SettingsStore.state.value
        val tint = art?.let { bmp ->
            // Portadas negras, grises o metálicas: su color real (o plata/oro), no un detalle suelto
            val neutral = if (settings.detectNeutralCovers) CoverColor.classify(bmp) else null
            if (neutral != null && neutral.kind != CoverKind.COLOR) {
                (neutral.base ?: CoverColor.lightFor(neutral))?.let { CoverColor.readable(it, isDark = true) }
            } else CoverColor.pick(bmp, isDark = true, mode = settings.coverColorMode)
        }
        last = Last(song?.title, song?.artist, isPlaying, art, tint, positionMs, durationMs)
        pushAll(context)
    }

    /** Solo mueve la línea de tiempo del widget compacto (cada pocos segundos mientras suena). */
    fun updateProgress(context: Context, positionMs: Long, durationMs: Long) {
        val l = last ?: return
        last = l.copy(positionMs = positionMs, durationMs = durationMs)
        val ids = ids(context, StellarWidgetSmallProvider::class.java)
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.widget_stellar_small)
        setProgress(views, positionMs, durationMs)
        AppWidgetManager.getInstance(context).partiallyUpdateAppWidget(ids, views)
    }

    /** Estado inicial (servicio apagado o widget recién agregado). */
    fun pushIdle(context: Context) {
        if (last == null) {
            val snap = SettingsStore.loadSnapshot()
            last = Last(snap?.title?.ifEmpty { null }, snap?.artist?.ifEmpty { null }, false, null, null, snap?.positionMs ?: 0, 0)
        }
        pushAll(context)
    }

    private fun pushAll(context: Context) {
        val l = last ?: return
        val mgr = AppWidgetManager.getInstance(context)
        ids(context, StellarWidgetProvider::class.java).takeIf { it.isNotEmpty() }?.let {
            mgr.updateAppWidget(it, build(context, R.layout.widget_stellar, l, small = false))
        }
        ids(context, StellarWidgetSmallProvider::class.java).takeIf { it.isNotEmpty() }?.let {
            mgr.updateAppWidget(it, build(context, R.layout.widget_stellar_small, l, small = true))
        }
    }

    private fun build(context: Context, layout: Int, l: Last, small: Boolean): RemoteViews =
        RemoteViews(context.packageName, layout).apply {
            // Fondo del color de la portada, oscurecido para que el texto blanco se lea
            val bg = l.tint?.let { ColorUtils.blendARGB(it, Color.BLACK, 0.45f) } ?: 0xFF141418.toInt()
            setInt(R.id.widget_bg_tint, "setColorFilter", bg)
            setInt(R.id.widget_bg_tint, "setImageAlpha", 235)
            setTextViewText(R.id.widget_title, l.title ?: context.getString(R.string.widget_empty))
            setTextViewText(R.id.widget_artist, l.artist ?: context.getString(R.string.widget_hint))
            if (l.art != null) setImageViewBitmap(R.id.widget_art, l.art)
            else setImageViewResource(R.id.widget_art, R.drawable.stellar_vinyl_cat)
            setImageViewResource(R.id.widget_play, if (l.playing) R.drawable.ic_w_pause else R.drawable.ic_w_play)
            setOnClickPendingIntent(R.id.widget_prev, mediaButton(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS))
            setOnClickPendingIntent(R.id.widget_play, mediaButton(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            setOnClickPendingIntent(R.id.widget_next, mediaButton(context, KeyEvent.KEYCODE_MEDIA_NEXT))
            setOnClickPendingIntent(R.id.widget_art, openApp(context))
            setOnClickPendingIntent(R.id.widget_title, openApp(context))
            if (small) setProgress(this, l.positionMs, l.durationMs)
        }

    private fun setProgress(views: RemoteViews, positionMs: Long, durationMs: Long) {
        val max = 1000
        val p = if (durationMs > 0) ((positionMs.toDouble() / durationMs) * max).toInt().coerceIn(0, max) else 0
        views.setProgressBar(R.id.widget_progress, max, p, false)
    }

    /** Botón multimedia estándar (igual que el de unos audífonos). */
    private fun mediaButton(context: Context, keyCode: Int): PendingIntent {
        val intent = Intent(Intent.ACTION_MEDIA_BUTTON)
            .setComponent(ComponentName(context, MediaButtonReceiver::class.java))
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        return PendingIntent.getBroadcast(
            context, keyCode, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun openApp(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}
