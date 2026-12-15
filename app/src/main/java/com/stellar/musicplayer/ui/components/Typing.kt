package com.stellar.musicplayer.ui.components

import android.os.SystemClock
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity

/**
 * Evita abrir algo sin querer al escribir en un buscador: mientras se teclea (y un instante
 * después) los toques en los resultados no cuentan. Deslizar la lista sí funciona.
 * [initialMs]: cuánto ignorar al abrir, mientras el teclado termina de subir.
 */
@Stable
class TypingGuard(initialMs: Long = 0L) {
    private var until = SystemClock.uptimeMillis() + initialMs

    /** Llamar en cada cambio del texto. */
    fun onType() {
        until = SystemClock.uptimeMillis() + TYPING_MS
    }

    fun blocks(uptimeMs: Long) = uptimeMs < until

    private companion object {
        const val TYPING_MS = 500L
    }
}

/** Se pone en el contenedor de los resultados (no en el campo de texto). */
fun Modifier.ignoreTapsWhileTyping(guard: TypingGuard): Modifier = pointerInput(guard) {
    awaitPointerEventScope {
        while (true) {
            // Initial: llega aquí antes que a las filas, así un toque consumido no hace clic
            awaitPointerEvent(PointerEventPass.Initial).changes.forEach {
                if (it.changedToDown() && guard.blocks(it.uptimeMillis)) it.consume()
            }
        }
    }
}

/** true mientras el teclado ocupa parte de la pantalla. */
@Composable
fun rememberKeyboardOpen(): Boolean {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val open by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    return open
}
