package com.stellar.musicplayer.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Preferencia de cada canción para los Daily Mix (botones de gato).
 *  1 = 😺 más seguido · 0 = normal · -1 = 😾 menos seguido · -2 = 😾😾 nunca
 */
object TasteStore {
    const val MORE = 1
    const val NORMAL = 0
    const val LESS = -1
    const val NEVER = -2

    private lateinit var prefs: SharedPreferences
    private val _prefs = MutableStateFlow<Map<String, Int>>(emptyMap())
    val prefsFlow: StateFlow<Map<String, Int>> = _prefs

    fun init(context: Context) {
        prefs = context.getSharedPreferences("stellar_taste", Context.MODE_PRIVATE)
        _prefs.value = prefs.all.mapNotNull { (k, v) -> (v as? Int)?.let { k to it } }.toMap()
    }

    fun of(song: Song): Int = _prefs.value[song.path] ?: NORMAL

    private fun set(song: Song, value: Int) {
        val map = _prefs.value.toMutableMap()
        if (value == NORMAL) map.remove(song.path) else map[song.path] = value
        _prefs.value = map
        prefs.edit().apply { if (value == NORMAL) remove(song.path) else putInt(song.path, value) }.apply()
    }

    /** 😺: activa "más seguido"; si ya estaba, lo quita. */
    fun happy(song: Song): Int {
        val next = if (of(song) == MORE) NORMAL else MORE
        set(song, next)
        return next
    }

    /** 😾: primera vez "menos", segunda "nunca", tercera vuelve a normal. */
    fun angry(song: Song): Int {
        val next = when (of(song)) {
            LESS -> NEVER
            NEVER -> NORMAL
            else -> LESS
        }
        set(song, next)
        return next
    }
}
