package com.stellar.musicplayer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.stellar.musicplayer.ui.theme.ThemeIcons

/**
 * Android lo llama una vez, justo después de instalar una actualización de Stellar.
 *
 * Si en la versión nueva un icono cambió de nombre, Android olvida cuál estaba activo.
 * Aquí se vuelve a activar el del tema elegido y se apagan los demás, sin tener que abrir la app.
 */
class AppUpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) ThemeIcons.apply(context)
    }
}
