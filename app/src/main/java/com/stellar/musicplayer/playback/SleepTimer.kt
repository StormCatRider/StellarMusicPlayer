package com.stellar.musicplayer.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Temporizador para dormir. El servicio lo observa y pausa al llegar a cero. */
object SleepTimer {
    private val _endAt = MutableStateFlow<Long?>(null)
    val endAt: StateFlow<Long?> = _endAt

    private val _minutes = MutableStateFlow(0)
    /** Minutos elegidos (para resaltar el chip). */
    val minutes: StateFlow<Int> = _minutes

    fun start(minutes: Int) {
        _minutes.value = minutes
        _endAt.value = System.currentTimeMillis() + minutes * 60_000L
    }

    fun cancel() {
        _minutes.value = 0
        _endAt.value = null
    }
}
