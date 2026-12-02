package com.stellar.musicplayer.data

import android.graphics.Bitmap
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Qué tipo de portada es, para elegir cómo pintar el fondo. */
enum class CoverKind {
    /** Portada con color: se usa el camino de siempre (más vivo / más presente / más suave). */
    COLOR,
    /** Casi toda negra u oscura: fondo en su negro real, el acento va al halo y los bordes. */
    DARK,
    /** Gris, blanca o foto en blanco y negro: fondo en su gris real, el acento va al halo y los bordes. */
    NEUTRAL,
    /** Plateada o cromada: fondo de metal cepillado frío. */
    METAL_SILVER,
    /** Dorada o bronce: fondo de metal cepillado cálido. */
    METAL_GOLD,
}

/**
 * Resultado de analizar una portada.
 * - [kind]: tipo de portada.
 * - [base]: su color neutro real (promedio de los pixeles neutros); null si es [CoverKind.COLOR].
 * - [accent]: el detalle de color más presente (título, logo), si lo hay.
 */
data class CoverAnalysis(val kind: CoverKind, val base: Int?, val accent: Int?)

/**
 * Elige el color de una portada.
 * - "vivid" (más vivo): el color más saturado con el brillo adecuado al tema.
 * - "dominant" (más presente): el color que ocupa más área de la portada.
 * - "soft" (más suave): tonos apagados (Muted), más elegantes.
 * Al final se ajusta el brillo para que el texto siempre se lea.
 */
object CoverColor {

    private const val SIZE = 64

    /** Color de la luz para portadas metálicas (halo, bordes, vinilo). */
    const val SILVER = 0xFFC3C9D2.toInt()
    const val GOLD = 0xFFD9B04A.toInt()

    /**
     * Clasifica la portada (negra, neutra, plateada, dorada o con color).
     * Es barato: trabaja sobre una copia de 64×64. Llamar fuera del hilo principal.
     *
     * 1. ¿Es neutra? Al menos 75 % del área sin color (croma < 10 %).
     *    El oro cuenta aparte: tonos 28°–60° con croma moderado.
     * 2. Oscura: luminosidad promedio < 18 % y 70 % del área oscura.
     * 3. Metálica: rango amplio de luz (sombras y brillos), con transiciones suaves
     *    (degradados) en lugar de textura; así una foto en blanco y negro no cuenta como metal.
     */
    fun classify(src: Bitmap): CoverAnalysis {
        val bmp = Bitmap.createScaledBitmap(src, SIZE, SIZE, true)
        val px = IntArray(SIZE * SIZE)
        bmp.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        if (bmp !== src) bmp.recycle()

        val frame = 2 // los marcos delgados de muchas portadas no cuentan
        val lum = FloatArray(SIZE * SIZE)
        var n = 0; var neutral = 0; var gold = 0; var dark = 0; var bright = 0
        var sumL = 0.0; var sumL2 = 0.0
        var nr = 0L; var ng = 0L; var nb = 0L
        var warmChroma = 0.0; var coolChroma = 0.0
        val hueCount = IntArray(12)
        val hr = LongArray(12); val hg = LongArray(12); val hb = LongArray(12)
        val hist = IntArray(21)
        val hsl = FloatArray(3)

        for (y in frame until SIZE - frame) for (x in frame until SIZE - frame) {
            val c = px[y * SIZE + x]
            val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
            val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
            val chroma = (mx - mn) / 255f
            val l = (mx + mn) / 510f
            lum[y * SIZE + x] = l
            ColorUtils.colorToHSL(c, hsl)
            val hue = hsl[0]
            n++
            sumL += l; sumL2 += l * l
            hist[(l * 20).toInt().coerceIn(0, 20)]++
            if (l < 0.20f) dark++
            if (l > 0.75f) bright++
            when {
                chroma < 0.10f -> {
                    neutral++
                    nr += r; ng += g; nb += b
                    // Tinte leve de los grises: frío (plata) o cálido
                    if (chroma > 0.02f) { if (hue in 20f..70f) warmChroma += chroma else if (hue in 180f..260f) coolChroma += chroma }
                }
                hue in 28f..60f && chroma < 0.45f && l in 0.15f..0.85f -> gold++
                else -> {
                    val bin = (hue / 30f).toInt() % 12
                    hueCount[bin]++; hr[bin] += r; hg[bin] += g; hb[bin] += b
                }
            }
        }

        val nf = n.toFloat()
        val neutralFrac = neutral / nf
        val goldFrac = gold / nf
        val meanL = (sumL / n).toFloat()
        val stdL = sqrt((sumL2 / n - meanL * meanL).coerceAtLeast(0.0)).toFloat()

        // Acento: el matiz con más pixeles de color (al menos 1 % del área)
        val bestBin = hueCount.indices.maxBy { hueCount[it] }
        val accent = if (hueCount[bestBin] >= nf * 0.01f) {
            val k = hueCount[bestBin]
            (0xFF shl 24) or ((hr[bestBin] / k).toInt() shl 16) or ((hg[bestBin] / k).toInt() shl 8) or (hb[bestBin] / k).toInt()
        } else null

        val neutralFamily = neutralFrac >= 0.75f
        val goldFamily = !neutralFamily && goldFrac >= 0.30f && neutralFrac + goldFrac >= 0.80f
        if (!neutralFamily && !goldFamily) return CoverAnalysis(CoverKind.COLOR, null, accent)

        val base = if (neutral > 0) {
            (0xFF shl 24) or ((nr / neutral).toInt() shl 16) or ((ng / neutral).toInt() shl 8) or (nb / neutral).toInt()
        } else null

        // Oscura
        if (meanL < 0.18f && dark >= nf * 0.70f) return CoverAnalysis(CoverKind.DARK, base, accent)

        // Metal: rango de luz amplio (percentiles 5–95), algo de brillo y transiciones suaves
        var acc = 0; var p5 = 0f; var p95 = 1f; var got5 = false
        for (i in hist.indices) {
            acc += hist[i]
            if (!got5 && acc >= nf * 0.05f) { p5 = i / 20f; got5 = true }
            if (acc >= nf * 0.95f) { p95 = i / 20f; break }
        }
        var diff = 0.0; var dn = 0
        for (y in frame until SIZE - frame - 1) for (x in frame until SIZE - frame - 1) {
            val l = lum[y * SIZE + x]
            diff += abs(l - lum[y * SIZE + x + 1]) + abs(l - lum[(y + 1) * SIZE + x]); dn += 2
        }
        val roughness = (diff / dn).toFloat()
        val smooth = stdL > 0.12f && roughness / stdL < 0.30f
        val metal = smooth && p95 - p5 >= 0.40f && bright >= nf * 0.04f

        return when {
            metal && (goldFamily || warmChroma > coolChroma * 1.5 && goldFrac >= 0.10f) ->
                CoverAnalysis(CoverKind.METAL_GOLD, base, accent)
            metal -> CoverAnalysis(CoverKind.METAL_SILVER, base, accent)
            neutralFamily -> CoverAnalysis(CoverKind.NEUTRAL, base, accent)
            else -> CoverAnalysis(CoverKind.COLOR, null, accent) // dorado pero sin brillo de metal: es un color
        }
    }

    /**
     * Color "de luz" para portadas no de color (halo, bordes, vinilo, mini reproductor):
     * el acento si lo hay; si no, plata/oro o un gris claro.
     */
    fun lightFor(a: CoverAnalysis): Int? = when (a.kind) {
        CoverKind.COLOR -> null
        CoverKind.METAL_SILVER -> SILVER
        CoverKind.METAL_GOLD -> GOLD
        CoverKind.DARK -> a.accent ?: 0xFF9DA3AC.toInt()
        CoverKind.NEUTRAL -> a.accent ?: a.base
    }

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

    /** Color con matiz [hue] y saturación [sat] cuya luminancia (WCAG) es [target]. */
    fun withLuminance(hue: Float, sat: Float, target: Double): Int {
        val hsl = floatArrayOf(hue, sat, 0.5f)
        var lo = 0f; var hi = 1f
        repeat(14) {
            hsl[2] = (lo + hi) / 2
            if (ColorUtils.calculateLuminance(ColorUtils.HSLToColor(hsl)) > target) hi = hsl[2] else lo = hsl[2]
        }
        hsl[2] = (lo + hi) / 2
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
