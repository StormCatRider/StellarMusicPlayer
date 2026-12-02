package com.stellar.musicplayer.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.session.CacheBitmapLoader
import com.google.common.util.concurrent.ListenableFuture
import com.stellar.musicplayer.R
import com.stellar.musicplayer.data.ArtworkLoader
import com.stellar.musicplayer.data.MusicRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.guava.future

/**
 * Imágenes de la notificación, la pantalla de bloqueo y Android Auto (reproduciendo ahora).
 * - Si el archivo trae portada, se usa esa (lo de siempre).
 * - Si no, se busca como en la app (miniatura de MediaStore, p. ej. cover.jpg de la carpeta).
 * - Si tampoco hay, el gato en el vinilo.
 */
@OptIn(UnstableApi::class)
class StellarBitmapLoader(private val context: Context) : BitmapLoader {
    // Con caché: la notificación se redibuja en cada play/pausa y no hay que decodificar otra vez
    private val base = CacheBitmapLoader(DataSourceBitmapLoader(context))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var cat: Bitmap? = null

    override fun supportsMimeType(mimeType: String): Boolean = base.supportsMimeType(mimeType)
    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = base.decodeBitmap(data)
    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = base.loadBitmap(uri)

    override fun loadBitmapFromMetadata(metadata: MediaMetadata): ListenableFuture<Bitmap>? {
        if (metadata.artworkData != null || metadata.artworkUri != null) return base.loadBitmapFromMetadata(metadata)
        val songId = metadata.extras?.getLong(EXTRA_SONG_ID, -1L)?.takeIf { it >= 0 }
        return scope.future {
            MusicRepository.songById(songId)?.let { ArtworkLoader.load(context, it, 512) } ?: catBitmap()
        }
    }

    private fun catBitmap(): Bitmap =
        cat ?: BitmapFactory.decodeResource(context.resources, R.drawable.stellar_vinyl_cat).also { cat = it }

    companion object {
        /** Id de la canción dentro de los metadatos (para buscar su portada). */
        const val EXTRA_SONG_ID = "stellar.songId"
    }
}
