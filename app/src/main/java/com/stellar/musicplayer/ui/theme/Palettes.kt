package com.stellar.musicplayer.ui.theme

import com.stellar.musicplayer.data.t
import org.json.JSONArray
import org.json.JSONObject

/** Una paleta de colores completa. Los colores se guardan como ARGB (0xFFRRGGBB). */
data class StellarPalette(
    val id: String,
    val name: String,
    val isDark: Boolean,
    val background: Long,
    val surface: Long,
    val surfaceVariant: Long,
    val primary: Long,
    val secondary: Long,
    val onBackground: Long,
    val onSurfaceVariant: Long,
    val isCustom: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("isDark", isDark)
        put("background", background); put("surface", surface); put("surfaceVariant", surfaceVariant)
        put("primary", primary); put("secondary", secondary)
        put("onBackground", onBackground); put("onSurfaceVariant", onSurfaceVariant)
    }

    companion object {
        fun fromJson(o: JSONObject) = StellarPalette(
            id = o.getString("id"),
            name = o.getString("name"),
            isDark = o.getBoolean("isDark"),
            background = o.getLong("background"),
            surface = o.getLong("surface"),
            surfaceVariant = o.getLong("surfaceVariant"),
            primary = o.getLong("primary"),
            secondary = o.getLong("secondary"),
            onBackground = o.getLong("onBackground"),
            onSurfaceVariant = o.getLong("onSurfaceVariant"),
            isCustom = true,
        )

        fun listToJson(list: List<StellarPalette>): String =
            JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()

        fun listFromJson(json: String?): List<StellarPalette> = runCatching {
            val arr = JSONArray(json ?: "[]")
            (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }
}

object Palettes {
    // get(): los nombres se traducen al idioma actual cada vez
    val builtIn: List<StellarPalette> get() = listOf(
        StellarPalette("ember", t("Ember", "Brasa"), true,
            0xFF0B0B0D, 0xFF17171B, 0xFF24242A, 0xFFFF7A1A, 0xFFFFB067, 0xFFF2F2F2, 0xFF9A9AA3),
        StellarPalette("normal_dark", t("Normal dark", "Normal oscuro"), true,
            0xFF121212, 0xFF1E1E1E, 0xFF2C2C2C, 0xFF8AB4F8, 0xFF81C995, 0xFFE8EAED, 0xFF9AA0A6),
        StellarPalette("normal_light", t("Normal light", "Normal claro"), false,
            0xFFFAFAFA, 0xFFFFFFFF, 0xFFECEFF1, 0xFF1A73E8, 0xFF188038, 0xFF202124, 0xFF5F6368),
        StellarPalette("classic", t("Classic", "Clásico"), false,
            0xFFF4EBDD, 0xFFFFF8EE, 0xFFE8D9C2, 0xFF8B3A1A, 0xFFB07D2B, 0xFF2B1D14, 0xFF6E5A48),
        StellarPalette("pastel", "Pastel", false,
            0xFFFFF6F9, 0xFFFFFFFF, 0xFFF3E8FF, 0xFFE86A9A, 0xFF5FB8A6, 0xFF4A3F55, 0xFF8C7F99),
        StellarPalette("cyberpunk", "Cyberpunk", true,
            0xFF0D0221, 0xFF1A0B3B, 0xFF261447, 0xFFFF2A6D, 0xFF05D9E8, 0xFFF5F3FF, 0xFFB39DDB),
        StellarPalette("midnight", t("Midnight", "Media noche"), true,
            0xFF070B1A, 0xFF0F1630, 0xFF1A2445, 0xFF7C9CFF, 0xFFC3B1FF, 0xFFE6EBFF, 0xFF8A94B8),
        StellarPalette("ocean", t("Ocean", "Océano"), true,
            0xFF04161F, 0xFF0A2733, 0xFF12394A, 0xFF2EC4B6, 0xFF7FDBFF, 0xFFE0F7FA, 0xFF89AEB8),
        StellarPalette("forest", t("Forest", "Bosque"), true,
            0xFF0E1A12, 0xFF16261B, 0xFF213827, 0xFF7BC47F, 0xFFD4E09B, 0xFFE8F5E9, 0xFF93AE97),
        StellarPalette("sunset", t("Sunset", "Atardecer"), true,
            0xFF1B0E14, 0xFF2A1520, 0xFF3A1D2C, 0xFFFF8C42, 0xFFFFD166, 0xFFFFF1E6, 0xFFC9A9A6),
        StellarPalette("sakura", "Sakura", false,
            0xFFFFF5F7, 0xFFFFFFFF, 0xFFFCE4EC, 0xFFD81B60, 0xFF8E24AA, 0xFF3E2733, 0xFF8D6E7A),
        StellarPalette("mono", t("Monochrome", "Monocromo"), true,
            0xFF000000, 0xFF111111, 0xFF222222, 0xFFFFFFFF, 0xFFBDBDBD, 0xFFFFFFFF, 0xFF9E9E9E),
        StellarPalette("amber", t("Retro amber", "Ámbar retro"), true,
            0xFF120C02, 0xFF1E1505, 0xFF2C1F08, 0xFFFFB000, 0xFFFF6F00, 0xFFFFE7B3, 0xFFB08F4E),
    )

    fun all(custom: List<StellarPalette>): List<StellarPalette> = builtIn + custom

    fun resolve(id: String, custom: List<StellarPalette>): StellarPalette =
        all(custom).firstOrNull { it.id == id } ?: builtIn.first()
}
