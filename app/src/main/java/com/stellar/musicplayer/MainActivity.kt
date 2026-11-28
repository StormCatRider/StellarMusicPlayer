package com.stellar.musicplayer

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.ui.PermissionGate
import com.stellar.musicplayer.ui.PlayerViewModel
import com.stellar.musicplayer.ui.StellarRoot
import com.stellar.musicplayer.ui.theme.Palettes
import com.stellar.musicplayer.ui.theme.StellarTheme

class MainActivity : ComponentActivity() {

    private val vm: PlayerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by SettingsStore.state.collectAsState()
            val palette = remember(settings.themeId, settings.customThemes) {
                Palettes.resolve(settings.themeId, settings.customThemes)
            }
            // Iconos de la barra de estado según el tema
            LaunchedEffect(palette.isDark) {
                val style = if (palette.isDark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            StellarTheme(palette) {
                PermissionGate { StellarRoot(vm) }
            }
        }
    }
}
