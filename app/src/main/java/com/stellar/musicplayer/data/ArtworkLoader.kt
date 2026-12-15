package com.stellar.musicplayer.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Carga portadas incrustadas en los archivos (sin internet) con caché en memoria. */
object ArtworkLoader {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 1024 / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }
    /** Sube al vaciar la caché, para que las portadas en pantalla se vuelvan a cargar. */
    var version by mutableIntStateOf(0)
        private set

    private val missing: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private fun key(song: Song, size: Int) = "${song.albumId}:${song.id}:$size"

    fun cached(song: Song, size: Int): Bitmap? = cache.get(key(song, size))

    suspend fun load(context: Context, song: Song, size: Int = 512): Bitmap? = withContext(Dispatchers.IO) {
        val k = key(song, size)
        cache.get(k)?.let { return@withContext it }
        if (k in missing) return@withContext null
        val bmp = runCatching {
            context.contentResolver.loadThumbnail(song.uri, Size(size, size), null)
        }.getOrNull() ?: embedded(context, song, size)
        if (bmp != null) cache.put(k, bmp) else missing += k
        bmp
    }

    private fun embedded(context: Context, song: Song, size: Int): Bitmap? {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(context, song.uri)
            val bytes = mmr.embeddedPicture ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= size && bounds.outHeight / (sample * 2) >= size) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (e: Exception) {
            null
        } finally {
            runCatching { mmr.release() }
        }
    }

    fun clear() {
        cache.evictAll()
        missing.clear()
        version++
    }
}
