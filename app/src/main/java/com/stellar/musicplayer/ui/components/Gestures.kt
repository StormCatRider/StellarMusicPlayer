package com.stellar.musicplayer.ui.components

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Detecta cuando el usuario sigue arrastrando después de llegar al tope de una lista.
 * - [onPullDownAtTop]: la lista ya está arriba y el dedo sigue bajando.
 * - [onPushUpAtBottom]: la lista ya está abajo y el dedo sigue subiendo.
 * Se usa con Modifier.nestedScroll(...) en un contenedor de la lista.
 */
@Composable
fun rememberEdgeSwipe(
    onPullDownAtTop: (() -> Unit)? = null,
    onPushUpAtBottom: (() -> Unit)? = null,
): NestedScrollConnection {
    val threshold = with(LocalDensity.current) { 110.dp.toPx() }
    val down by rememberUpdatedState(onPullDownAtTop)
    val up by rememberUpdatedState(onPushUpAtBottom)
    return remember(threshold) {
        object : NestedScrollConnection {
            private var acc = 0f

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    if (available.y != 0f) {
                        // Reinicia si cambia de dirección
                        if (acc != 0f && (acc > 0) != (available.y > 0)) acc = 0f
                        acc += available.y
                    } else if (consumed.y != 0f) {
                        acc = 0f
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val total = acc
                acc = 0f
                if (total > threshold) down?.invoke()
                else if (total < -threshold) up?.invoke()
                return Velocity.Zero
            }
        }
    }
}

/** Deslizar a la izquierda o derecha en cualquier parte del contenedor. */
@Composable
fun Modifier.horizontalSwipe(
    onSwipeLeft: (() -> Unit)? = null,
    onSwipeRight: (() -> Unit)? = null,
): Modifier {
    val left by rememberUpdatedState(onSwipeLeft)
    val right by rememberUpdatedState(onSwipeRight)
    val threshold = with(LocalDensity.current) { 90.dp.toPx() }
    return this.pointerInput(Unit) {
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onDragEnd = {
                if (abs(total) > threshold) {
                    if (total < 0) left?.invoke() else right?.invoke()
                }
            },
        ) { change, amount ->
            change.consume()
            total += amount
        }
    }
}
