package com.stellar.musicplayer.ui.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.Composable
import com.stellar.musicplayer.R
import com.stellar.musicplayer.data.SettingsStore

/**
 * Icono y logo según el tema.
 * El icono del lanzador se cambia activando un activity-alias distinto (uno por tema).
 */
object ThemeIcons {
    private val themed = listOf("walkman", "normal_dark", "normal_light", "classic", "pastel", "cyberpunk", "midnight", "ocean", "forest", "sunset", "sakura", "mono", "amber")

    /** Logo dentro de la app para un tema (los temas propios usan el original). */
    fun logoFor(themeId: String): Int = when (themeId) {
        "walkman" -> R.drawable.logo_walkman
        "normal_dark" -> R.drawable.logo_normal_dark
        "normal_light" -> R.drawable.logo_normal_light
        "classic" -> R.drawable.logo_classic
        "pastel" -> R.drawable.logo_pastel
        "cyberpunk" -> R.drawable.logo_cyberpunk
        "midnight" -> R.drawable.logo_midnight
        "ocean" -> R.drawable.logo_ocean
        "forest" -> R.drawable.logo_forest
        "sunset" -> R.drawable.logo_sunset
        "sakura" -> R.drawable.logo_sakura
        "mono" -> R.drawable.logo_mono
        "amber" -> R.drawable.logo_amber
        else -> R.drawable.stellar_logo
    }

    private fun alias(context: Context, name: String) = ComponentName(context.packageName, "com.stellar.musicplayer.$name")

    /**
     * Activa el icono del tema actual. Se llama al salir de la app (onStop),
     * porque algunos lanzadores cierran la app o tardan unos segundos en actualizar el icono.
     */
    fun apply(context: Context) {
        val s = SettingsStore.state.value
        val target = if (s.themedIcon && s.themeId in themed) "Launcher_${s.themeId}" else "LauncherDefault"
        val all = listOf("LauncherDefault") + themed.map { "Launcher_$it" }
        val pm = context.packageManager
        runCatching {
            // Primero activar el nuevo, luego desactivar los demás (nunca quedarse sin icono)
            val targetComp = alias(context, target)
            if (pm.getComponentEnabledSetting(targetComp) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                pm.setComponentEnabledSetting(targetComp, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            }
            for (name in all) {
                if (name == target) continue
                val comp = alias(context, name)
                if (pm.getComponentEnabledSetting(comp) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                    pm.setComponentEnabledSetting(comp, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
                }
            }
        }
    }
}

/** Logo del tema activo, para usar dentro de la app. */
@Composable
fun themedLogo(): Int = ThemeIcons.logoFor(LocalStellarPalette.current.id)
