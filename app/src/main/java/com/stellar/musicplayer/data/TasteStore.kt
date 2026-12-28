package com.stellar.musicplayer.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.pow

/**
 * Preferencia de cada canción para las mezclas del día (botones de gato), acumulable:
 *  +1..+5 = 😺 (cada toque la recomienda más) · 0 = normal
 *  -1..-4 = 😾 (cada toque la recomienda menos) · -5 = 😾 al máximo: ya no sale en los mixes
 * Una pulsación larga en cualquiera de los dos gatos regresa la canción a normal.
 */
object TasteStore {
    const val NORMAL = 0
    const val MAX = 5
    const val NEVER = -MAX

    private lateinit var prefs: SharedPreferences
    private val _prefs = MutableStateFlow<Map<String, Int>>(emptyMap())
    val prefsFlow: StateFlow<Map<String, Int>> = _prefs

    fun init(context: Context) {
        prefs = context.getSharedPreferences("stellar_taste_v2", Context.MODE_PRIVATE)
        migrate(context)
        _prefs.value = prefs.all.mapNotNull { (k, v) -> (v as? Int)?.let { k to it.coerceIn(-MAX, MAX) } }.toMap()
    }

    /** Versión anterior: 1 = más, -1 = menos, -2 = nunca. Se pasa una sola vez a la escala nueva. */
    private fun migrate(context: Context) {
        val old = context.getSharedPreferences("stellar_taste", Context.MODE_PRIVATE)
        val all = old.all
        if (all.isEmpty()) return
        val e = prefs.edit()
        all.forEach { (k, v) ->
            val level = when (v as? Int) { 1 -> 2; -1 -> -2; -2 -> NEVER; else -> null }
            if (level != null && !prefs.contains(k)) e.putInt(k, level)
        }
        e.apply()
        old.edit().clear().apply()
    }

    fun of(song: Song): Int = _prefs.value[song.path] ?: NORMAL

    private fun set(song: Song, value: Int) {
        val v = value.coerceIn(-MAX, MAX)
        val map = _prefs.value.toMutableMap()
        if (v == NORMAL) map.remove(song.path) else map[song.path] = v
        _prefs.value = map
        prefs.edit().apply { if (v == NORMAL) remove(song.path) else putInt(song.path, v) }.apply()
    }

    /** 😺: suma un nivel (si estaba en 😾, primero la regresa a normal). Devuelve el nivel nuevo. */
    fun happy(song: Song): Int {
        val cur = of(song)
        val next = if (cur < 0) NORMAL else (cur + 1).coerceAtMost(MAX)
        set(song, next)
        return next
    }

    /** 😾: resta un nivel (si estaba en 😺, primero la regresa a normal). En -5 ya no sale. */
    fun angry(song: Song): Int {
        val cur = of(song)
        val next = if (cur > 0) NORMAL else (cur - 1).coerceAtLeast(NEVER)
        set(song, next)
        return next
    }

    /** Pulsación larga: de vuelta a normal. */
    fun reset(song: Song) = set(song, NORMAL)

    /**
     * Multiplicador para los mixes:
     *  😺×1 = 1.75 · 😺×2 = 2.5 · … · 😺×5 = 4.75
     *  😾×1 = 0.6 · 😾×2 = 0.36 · 😾×3 = 0.22 · 😾×4 = 0.13 · 😾×5 = 0 (nunca)
     */
    fun multiplier(level: Int): Double = when {
        level <= NEVER -> 0.0
        level > 0 -> 1.0 + 0.75 * level
        level < 0 -> 0.6.pow(abs(level))
        else -> 1.0
    }

    /** Texto corto para la UI: "😺×3", "😾×2", "😾 nunca". */
    fun label(level: Int): String = when {
        level <= NEVER -> t("😾 never", "😾 nunca")
        level > 0 -> if (level == 1) "😺" else "😺×$level"
        level < 0 -> if (level == -1) "😾" else "😾×${-level}"
        else -> ""
    }
}
