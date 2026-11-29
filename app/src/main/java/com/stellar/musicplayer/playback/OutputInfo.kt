package com.stellar.musicplayer.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** Cómo está saliendo realmente el audio (para el indicador Hi-Fi). */
data class OutputState(
    val sampleRateHz: Int? = null,
    val bits: Int? = null,
    val channels: Int? = null,
    val device: String = "",
    /** null = no aplica; texto = estado del bit-perfect. */
    val bitPerfect: String? = null,
    val bitPerfectActive: Boolean = false,
) {
    fun label(): String = buildList {
        sampleRateHz?.let { add(if (it % 1000 == 0) "${it / 1000} kHz" else "%.1f kHz".format(it / 1000f)) }
        bits?.let { add(if (it == 32) "32 bit float" else "$it bit") }
        if (device.isNotEmpty()) add(device)
    }.joinToString(" · ")
}

object OutputInfo {
    private val _state = MutableStateFlow(OutputState())
    val state: StateFlow<OutputState> = _state

    fun setFormat(sampleRateHz: Int, bits: Int?, channels: Int?) =
        _state.update { it.copy(sampleRateHz = sampleRateHz, bits = bits, channels = channels) }

    fun setDevice(name: String) = _state.update { it.copy(device = name) }

    fun setBitPerfect(status: String?, active: Boolean) =
        _state.update { it.copy(bitPerfect = status, bitPerfectActive = active) }
}

/** Modo coche: lo activa el servicio al conectar el Bluetooth del auto. */
object CarMode {
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active

    fun enter() { _active.value = true }
    fun exit() { _active.value = false }
}
