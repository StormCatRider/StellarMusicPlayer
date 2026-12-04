package com.stellar.musicplayer.data

import androidx.compose.runtime.mutableStateOf
import java.util.Locale

/**
 * Inglés / español.
 *
 * Cada texto visible se escribe como t("English", "Español") justo donde se usa, así se leen
 * las dos versiones juntas (mismo sistema que Alpha Blocker).
 *
 * Qué idioma se muestra (Ajustes → Idioma):
 * - "system" (por defecto): español si el teléfono está en español; si no, inglés.
 * - "es" o "en": fuerza ese idioma.
 */
object I18n {
    const val SYSTEM = "system"
    const val EN = "en"
    const val ES = "es"

    /**
     * Idioma elegido. Es estado de Compose: al cambiarlo, toda pantalla que usó t() se vuelve
     * a dibujar sola en el idioma nuevo, sin perder dónde estabas.
     */
    private val chosen = mutableStateOf(SYSTEM)

    /** Lo llama SettingsStore al cargar y al cambiar el ajuste. */
    fun set(language: String) {
        if (chosen.value != language) chosen.value = language
    }

    /** true si hay que mostrar español. */
    val spanish: Boolean
        get() = when (chosen.value) {
            ES -> true
            EN -> false
            else -> Locale.getDefault().language == "es"
        }
}

/** Devuelve [en] o [es] según el idioma actual (ver [I18n]). */
fun t(en: String, es: String): String = if (I18n.spanish) es else en
