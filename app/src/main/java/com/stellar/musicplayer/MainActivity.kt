package com.stellar.musicplayer

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.ui.PermissionGate
import com.stellar.musicplayer.ui.PlayerViewModel
import com.stellar.musicplayer.ui.StellarRoot
import com.stellar.musicplayer.ui.theme.Palettes
import com.stellar.musicplayer.ui.theme.StellarTheme
import com.stellar.musicplayer.ui.theme.ThemeIcons

class MainActivity : ComponentActivity() {

    private val vm: PlayerViewModel by viewModels()
    private var carRequest by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        carRequest = intent?.getBooleanExtra(EXTRA_CAR_MODE, false) == true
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
            // Mostrar sobre la pantalla de bloqueo (si estaba abierta)
            LaunchedEffect(settings.showOnLockScreen) { setShowWhenLocked(settings.showOnLockScreen) }

            StellarTheme(palette) {
                // Surface fija el color del texto según el tema (arregla el texto invisible en temas oscuros)
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                ) {
                    PermissionGate {
                        StellarRoot(vm, carRequested = carRequest, onCarRequestHandled = { carRequest = false })
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Cambiar el icono al salir, para no interrumpir mientras se usa la app
        ThemeIcons.apply(applicationContext)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_CAR_MODE, false)) carRequest = true
    }

    companion object {
        const val EXTRA_CAR_MODE = "car_mode"
    }
}
