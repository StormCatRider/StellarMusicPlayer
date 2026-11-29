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
}
