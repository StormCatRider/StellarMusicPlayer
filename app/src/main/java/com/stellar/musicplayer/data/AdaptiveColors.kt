package com.stellar.musicplayer.data

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.util.LruCache
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import kotlin.math.abs
import kotlin.math.sqrt

/** Mancha de color para el fondo: color, centro (0..1 de la portada) y peso (proporción del área). */
data class ColorBlob(val color: Int, val x: Float, val y: Float, val weight: Float)

/**
 * Lo que la iluminación Adaptativa sabe de una portada:
 * - [zones]: color de cada zona alrededor (orden del reloj desde arriba-izquierda), 4 × N.
 * - [grid]: portada reducida a [GRID]×[GRID] colores (para la "portada difuminada gigante").
 * - [blobs]: colores principales con su posición en la portada (para las "manchas").
 */
class AdaptiveData(val zones: IntArray, val grid: IntArray, val blobs: List<ColorBlob>)

/**
 * Analiza la portada una sola vez y guarda el resultado en disco (≈0.8 KB por portada),
 * así reproducir no vuelve a analizar imágenes.
 *
 * Muestreo de las zonas:
 * - "wedge" (por zonas): cada zona mira una cuña desde el centro hacia su lado y toma el color
 *   MÁS REPRESENTATIVO de esa cuña (el matiz con más presencia, pesando los colores vivos),
 *   ignorando marcos blancos/negros. Ya no solo la orilla de la portada.
 * - "palette" (paleta): lo mismo, pero cada zona se ajusta al color más cercano de la paleta
 *   principal de la portada: menos colores, más limpios.
 */
object AdaptiveColors {
    const val GRID = 8
    private const val SIZE = 64
    private const val VERSION = 2

    private lateinit var prefs: SharedPreferences
    private val memory = LruCache<String, AdaptiveData>(128)

    fun init(context: Context) {
        prefs = context.getSharedPreferences("stellar_adaptive_colors", Context.MODE_PRIVATE)
        // La versión 1 solo guardaba la orilla: se descarta
        if (prefs.getInt("_version", 1) != VERSION) prefs.edit().clear().putInt("_version", VERSION).apply()
    }

    private fun key(song: Song, zones: Int, sampling: String) = "${song.albumId}:${song.id}:$zones:$sampling"

    fun cached(song: Song, zones: Int, sampling: String): AdaptiveData? {
        val k = key(song, zones, sampling)
        memory.get(k)?.let { return it }
        if (!::prefs.isInitialized) return null
        val raw = prefs.getString(k, null) ?: return null
        val data = runCatching { decode(raw) }.getOrNull() ?: return null
        if (data.zones.size != zones * 4 || data.grid.size != GRID * GRID) return null
        memory.put(k, data)
        return data
    }

    /** Devuelve el análisis de la portada (de caché o calculándolo). Llamar fuera del hilo principal. */
    fun get(song: Song, bitmap: Bitmap, zones: Int, sampling: String): AdaptiveData {
        cached(song, zones, sampling)?.let { return it }
        val data = analyze(bitmap, zones, sampling)
        val k = key(song, zones, sampling)
        memory.put(k, data)
        if (::prefs.isInitialized) prefs.edit().putString(k, encode(data)).apply()
        return data
    }

    /** Olvida los colores guardados de una canción (cuando cambia su portada). */
    fun forget(song: Song) {
        memory.evictAll()
        if (!::prefs.isInitialized) return
        val edit = prefs.edit()
        prefs.all.keys.filter { it.split(':').getOrNull(1) == song.id.toString() }.forEach { edit.remove(it) }
        edit.apply()
    }

    // ───────────────────────── Análisis ─────────────────────────

    fun analyze(src: Bitmap, zones: Int, sampling: String): AdaptiveData {
        val bmp = Bitmap.createScaledBitmap(src, SIZE, SIZE, true)
        val px = IntArray(SIZE * SIZE)
        bmp.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        val palette = runCatching { Palette.from(bmp).maximumColorCount(10).generate() }.getOrNull()
        if (bmp !== src) bmp.recycle()

        val l = zones * 4
        val bins = 13 // 12 matices + 1 neutro (grises)
        val w = Array(l) { DoubleArray(bins) }
        val r = Array(l) { DoubleArray(bins) }
        val g = Array(l) { DoubleArray(bins) }
        val b = Array(l) { DoubleArray(bins) }
        val hsl = FloatArray(3)
        val half = SIZE / 2f
        val frame = 2 // los marcos de 2 px (bordes blancos/negros de muchas portadas) no cuentan

        for (y in frame until SIZE - frame) for (x in frame until SIZE - frame) {
            val c = px[y * SIZE + x]
            ColorUtils.colorToHSL(c, hsl)
            val dx = (x + 0.5f - half) / half
            val dy = (y + 0.5f - half) / half
            val dist = sqrt(dx * dx + dy * dy).coerceAtMost(1.4f)
            val u = uFromDirection(dx, dy)
            val zone = (u * l).toInt().coerceIn(0, l - 1)
            val neutral = hsl[1] < 0.14f || hsl[2] < 0.08f || hsl[2] > 0.94f
            val bin = if (neutral) 12 else ((hsl[0] / 30f).toInt() % 12)
            // Pesan más los colores vivos, los de luminosidad media y los más cercanos a ese lado
            val vivid = (0.12f + hsl[1]) * (0.12f + hsl[1])
            val mid = 1f - abs(hsl[2] - 0.5f) * 1.2f
            val wt = (vivid * mid.coerceAtLeast(0.05f) * (0.35f + 0.65f * dist)).toDouble()
            w[zone][bin] += wt
            r[zone][bin] += wt * ((c shr 16) and 0xFF)
            g[zone][bin] += wt * ((c shr 8) and 0xFF)
            b[zone][bin] += wt * (c and 0xFF)
        }

        val swatches = palette?.swatches.orEmpty().sortedByDescending { it.population }.take(6)
        val out = IntArray(l) { z ->
            var best = -1
            for (k in 0 until bins) if (w[z][k] > 0 && (best < 0 || w[z][k] > w[z][best])) best = k
            val color = if (best < 0) average(px) else rgb(r[z][best] / w[z][best], g[z][best] / w[z][best], b[z][best] / w[z][best])
            if (sampling == "palette" && swatches.isNotEmpty()) swatches.minBy { dist2(it.rgb, color) }.rgb else color
        }

        // Cuadrícula (portada difuminada): promedio de bloques
        val cell = SIZE / GRID
        val grid = IntArray(GRID * GRID) { i ->
            val gx = i % GRID; val gy = i / GRID
            var rr = 0L; var gg = 0L; var bb = 0L
            for (y in gy * cell until (gy + 1) * cell) for (x in gx * cell until (gx + 1) * cell) {
                val c = px[y * SIZE + x]
                rr += (c shr 16) and 0xFF; gg += (c shr 8) and 0xFF; bb += c and 0xFF
            }
            val n = (cell * cell).toDouble()
            rgb(rr / n, gg / n, bb / n)
        }

        // Manchas: colores principales con el centro de los pixeles que se les parecen
        val blobs = if (swatches.isEmpty()) emptyList() else {
            val sx = DoubleArray(swatches.size); val sy = DoubleArray(swatches.size); val sn = IntArray(swatches.size)
            for (y in 0 until SIZE) for (x in 0 until SIZE) {
                val c = px[y * SIZE + x]
                var bi = 0; var bd = Int.MAX_VALUE
                swatches.forEachIndexed { i, s -> val d = dist2(s.rgb, c); if (d < bd) { bd = d; bi = i } }
                sx[bi] += x + 0.5; sy[bi] += y + 0.5; sn[bi]++
            }
            swatches.indices.filter { sn[it] > SIZE * SIZE * 0.03 }.map { i ->
                ColorBlob(
                    swatches[i].rgb,
                    (sx[i] / sn[i] / SIZE).toFloat(), (sy[i] / sn[i] / SIZE).toFloat(),
                    sn[i] / (SIZE * SIZE).toFloat(),
                )
            }
        }
        return AdaptiveData(out, grid, blobs)
    }

    /** Posición u del borde (0..1, del reloj desde arriba-izquierda) hacia la que apunta (nx, ny). */
    fun uFromDirection(nx: Float, ny: Float): Float {
        return if (abs(ny) >= abs(nx)) {
            val sx = nx / abs(ny).coerceAtLeast(1e-6f)
            if (ny < 0f) (sx + 1f) / 8f else 0.5f + (1f - sx) / 8f
        } else {
            val sy = ny / abs(nx)
            if (nx > 0f) 0.25f + (sy + 1f) / 8f else 0.75f + (1f - sy) / 8f
        }
    }

    private fun rgb(r: Double, g: Double, b: Double): Int =
        (0xFF shl 24) or (r.toInt().coerceIn(0, 255) shl 16) or (g.toInt().coerceIn(0, 255) shl 8) or b.toInt().coerceIn(0, 255)

    private fun dist2(a: Int, b: Int): Int {
        val dr = ((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)
        val dg = ((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)
        val db = (a and 0xFF) - (b and 0xFF)
        return 2 * dr * dr + 4 * dg * dg + 3 * db * db
    }

    private fun average(px: IntArray): Int {
        var r = 0L; var g = 0L; var b = 0L
        px.forEach { r += (it shr 16) and 0xFF; g += (it shr 8) and 0xFF; b += it and 0xFF }
        val n = px.size.toDouble()
        return rgb(r / n, g / n, b / n)
    }

    // ───────────────────────── Caché en texto ─────────────────────────

    private fun hex(a: IntArray) = a.joinToString(",") { Integer.toHexString(it) }
    private fun unhex(s: String) = if (s.isEmpty()) IntArray(0) else s.split(',').map { it.toLong(16).toInt() }.toIntArray()

    private fun encode(d: AdaptiveData): String =
        hex(d.zones) + ";" + hex(d.grid) + ";" +
            d.blobs.joinToString("|") { "${Integer.toHexString(it.color)}:${it.x}:${it.y}:${it.weight}" }

    private fun decode(raw: String): AdaptiveData {
        val parts = raw.split(';')
        val blobs = parts.getOrNull(2).orEmpty().split('|').filter { it.isNotEmpty() }.map {
            val f = it.split(':')
            ColorBlob(f[0].toLong(16).toInt(), f[1].toFloat(), f[2].toFloat(), f[3].toFloat())
        }
        return AdaptiveData(unhex(parts[0]), unhex(parts.getOrElse(1) { "" }), blobs)
    }
}
