package com.stellar.musicplayer.data

import android.graphics.Bitmap
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette

/**
 * Elige el color de una portada.
 * - "vivid" (más vivo): el color más saturado con el brillo adecuado al tema.
 * - "dominant" (más presente): el color que ocupa más área de la portada.
 * - "soft" (más suave): tonos apagados (Muted), más elegantes.
 * Al final se ajusta el brillo para que el texto siempre se lea.
 */
object CoverColor {

    fun pick(bitmap: Bitmap, isDark: Boolean, mode: String): Int? {
        val p = Palette.from(bitmap).maximumColorCount(16).generate()
        val swatch = when (mode) {
            "dominant" -> p.dominantSwatch
            "soft" -> if (isDark) p.darkMutedSwatch ?: p.mutedSwatch ?: p.dominantSwatch
            else p.lightMutedSwatch ?: p.mutedSwatch ?: p.dominantSwatch
            else -> if (isDark) p.darkVibrantSwatch ?: p.vibrantSwatch ?: p.dominantSwatch
            else p.lightVibrantSwatch ?: p.lightMutedSwatch ?: p.dominantSwatch
        } ?: return null
        return readable(swatch.rgb, isDark)
    }

    /** Limita el brillo: en temas oscuros no más de 40 %, en claros no menos de 72 %. */
    fun readable(color: Int, isDark: Boolean): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color, hsl)
        hsl[2] = if (isDark) hsl[2].coerceAtMost(0.40f) else hsl[2].coerceAtLeast(0.72f)
        return ColorUtils.HSLToColor(hsl)
    }

    // ───────────── Intensidad del color: "sober" (como antes), "vivid", "neon" ─────────────

    /** 0..1: qué tanto se aviva un color según su saturación (los grises se quedan grises). */
    private fun boostWeight(sat: Float): Float {
        val t = ((sat - 0.06f) / 0.14f).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun saturate(hsl: FloatArray, k: Float) {
        hsl[1] = hsl[1] + (1f - hsl[1]) * k * boostWeight(hsl[1])
    }

    /** Baja la luminosidad (WCAG) hasta [max] sin cambiar matiz ni saturación. */
    fun capLuminance(color: Int, max: Double): Int {
        if (ColorUtils.calculateLuminance(color) <= max) return color
        val hsl = FloatArray(3); ColorUtils.colorToHSL(color, hsl)
        var lo = 0f; var hi = hsl[2]
        repeat(10) {
            val mid = (lo + hi) / 2
            hsl[2] = mid
            if (ColorUtils.calculateLuminance(ColorUtils.HSLToColor(hsl)) > max) hi = mid else lo = mid
        }
        hsl[2] = lo
        return ColorUtils.HSLToColor(hsl)
    }

    /** Sube la luminosidad (WCAG) hasta [min] sin cambiar matiz ni saturación. */
    fun floorLuminance(color: Int, min: Double): Int {
        if (ColorUtils.calculateLuminance(color) >= min) return color
        val hsl = FloatArray(3); ColorUtils.colorToHSL(color, hsl)
        var lo = hsl[2]; var hi = 1f
        repeat(10) {
            val mid = (lo + hi) / 2
            hsl[2] = mid
            if (ColorUtils.calculateLuminance(ColorUtils.HSLToColor(hsl)) < min) lo = mid else hi = mid
        }
        hsl[2] = hi
        return ColorUtils.HSLToColor(hsl)
    }

    /**
     * Color para la LUZ (bordes, halo de la portada, vinilo): más saturado y más brillante.
     * No lleva texto encima, así que no necesita el límite de legibilidad.
     */
    fun glow(color: Int, isDark: Boolean, level: String): Int {
        if (level == "sober") return color
        val hsl = FloatArray(3); ColorUtils.colorToHSL(color, hsl)
        saturate(hsl, if (level == "neon") 0.8f else 0.45f)
        val w = boostWeight(hsl[1])
        val targetL = if (isDark) (if (level == "neon") 0.60f else 0.54f) else 0.50f
        hsl[2] = hsl[2] + (targetL - hsl[2]) * w
        return ColorUtils.HSLToColor(hsl)
    }

    /**
     * Color para el FONDO que sí lleva texto encima: más saturado, pero con la luminancia
     * limitada para que el texto blanco (tema oscuro) u oscuro (tema claro) se siga leyendo.
     * [strong] = brillo animado de todo el fondo (puede ir un poco más arriba).
     */
    fun background(color: Int, isDark: Boolean, level: String, strong: Boolean = false): Int {
        if (level == "sober") return color
        val neon = level == "neon"
        val hsl = FloatArray(3); ColorUtils.colorToHSL(color, hsl)
        saturate(hsl, if (neon) 0.8f else 0.45f)
        if (isDark) hsl[2] = hsl[2].coerceAtLeast(0.30f * boostWeight(hsl[1]))
        val c = ColorUtils.HSLToColor(hsl)
        return if (isDark) {
            val max = when { neon && strong -> 0.26; neon -> 0.20; strong -> 0.20; else -> 0.16 }
            capLuminance(c, max)
        } else floorLuminance(c, 0.45)
    }
}
