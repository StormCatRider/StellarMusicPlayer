package com.stellar.musicplayer.data

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.util.LruCache

/**
 * Iluminación Adaptativa (tipo Govee): el borde de la portada se divide en zonas y se guarda
 * el color promedio de cada una, en orden del reloj desde la esquina superior izquierda:
 * arriba (izq → der), derecha (arriba → abajo), abajo (der → izq), izquierda (abajo → arriba).
 *
 * Los colores se calculan una sola vez por portada y se guardan en disco (≈128 bytes por álbum
 * con 8 zonas por lado), así reproducir no vuelve a analizar imágenes.
 */
object AdaptiveColors {
    private lateinit var prefs: SharedPreferences
    private val memory = LruCache<String, IntArray>(256)

    fun init(context: Context) {
        prefs = context.getSharedPreferences("stellar_adaptive_colors", Context.MODE_PRIVATE)
    }

    /** Clave por portada: las canciones de un álbum comparten portada; con portada propia se usa la canción. */
    private fun key(song: Song, zones: Int) = "${song.albumId}:${song.id}:$zones"

    fun cached(song: Song, zones: Int): IntArray? {
        val k = key(song, zones)
        memory.get(k)?.let { return it }
        if (!::prefs.isInitialized) return null
        val raw = prefs.getString(k, null) ?: return null
        val arr = runCatching { raw.split(',').map { it.toLong(16).toInt() }.toIntArray() }.getOrNull()
        if (arr == null || arr.size != zones * 4) return null
        memory.put(k, arr)
        return arr
    }

    /** Devuelve las zonas de la portada (de caché o calculándolas). Llamar fuera del hilo principal. */
    fun get(song: Song, bitmap: Bitmap, zones: Int): IntArray {
        cached(song, zones)?.let { return it }
        val arr = extract(bitmap, zones)
        val k = key(song, zones)
        memory.put(k, arr)
        if (::prefs.isInitialized) {
            prefs.edit().putString(k, arr.joinToString(",") { Integer.toHexString(it) }).apply()
        }
        return arr
    }

    /** Promedio de color de cada zona del borde (franja del 9 % del lado). */
    fun extract(src: Bitmap, zones: Int): IntArray {
        val size = 96
        val bmp = if (src.width == size && src.height == size) src
        else Bitmap.createScaledBitmap(src, size, size, true)
        val px = IntArray(size * size)
        bmp.getPixels(px, 0, size, 0, 0, size, size)
        val depth = (size * 0.09f).toInt().coerceAtLeast(3)
        val step = size / zones.toFloat()

        fun avg(x0: Int, y0: Int, x1: Int, y1: Int): Int {
            var r = 0L; var g = 0L; var b = 0L; var n = 0L
            for (y in y0 until y1.coerceAtMost(size)) for (x in x0 until x1.coerceAtMost(size)) {
                val c = px[y * size + x]
                r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF; n++
            }
            if (n == 0L) return 0xFF000000.toInt()
            return (0xFF shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
        }
        fun lo(i: Int) = (i * step).toInt()
        fun hi(i: Int) = ((i + 1) * step).toInt().coerceAtLeast(lo(i) + 1)

        val out = IntArray(zones * 4)
        var o = 0
        for (i in 0 until zones) out[o++] = avg(lo(i), 0, hi(i), depth)                       // arriba
        for (i in 0 until zones) out[o++] = avg(size - depth, lo(i), size, hi(i))             // derecha
        for (i in zones - 1 downTo 0) out[o++] = avg(lo(i), size - depth, hi(i), size)        // abajo
        for (i in zones - 1 downTo 0) out[o++] = avg(0, lo(i), depth, hi(i))                  // izquierda
        if (bmp !== src) bmp.recycle()
        return out
    }
}
