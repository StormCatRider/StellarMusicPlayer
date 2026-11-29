package com.stellar.musicplayer.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import com.stellar.musicplayer.data.Settings
import com.stellar.musicplayer.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Datos del ecualizador del dispositivo, para dibujar la UI. */
data class EqInfo(
    val centerHz: List<Int>,
    val minLevel: Int,
    val maxLevel: Int,
    val devicePresets: List<String>,
    val bassSupported: Boolean,
)

/**
 * Ecualizador gráfico + refuerzo de graves sobre la sesión de audio del reproductor.
 * Se configura con SettingsStore; la UI solo cambia ajustes.
 */
object AudioEffects {
    private var eq: Equalizer? = null
    private var bass: BassBoost? = null
    private var loudness: LoudnessEnhancer? = null
    private var loudnessGainMb = 0
    private var job: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _info = MutableStateFlow<EqInfo?>(null)
    val info: StateFlow<EqInfo?> = _info

    /** Curvas propias (dB según frecuencia), funcionan con cualquier número de bandas. */
    val stellarCurves: List<Pair<String, (Int) -> Double>> = listOf(
        "Plano" to { _: Int -> 0.0 },
        "Graves" to { hz: Int -> when { hz <= 80 -> 6.0; hz <= 250 -> 4.0; hz <= 500 -> 1.5; else -> 0.0 } },
        "Voz" to { hz: Int -> when { hz <= 150 -> -2.0; hz in 500..4000 -> 3.0; hz > 6000 -> 1.0; else -> 0.0 } },
        "Brillante" to { hz: Int -> when { hz >= 6000 -> 4.0; hz >= 2000 -> 2.0; else -> 0.0 } },
        "Rock" to { hz: Int -> when { hz <= 150 -> 4.0; hz in 400..1500 -> -1.0; hz >= 4000 -> 3.0; else -> 1.0 } },
        "Electrónica" to { hz: Int -> when { hz <= 100 -> 5.0; hz in 800..2000 -> -1.0; hz >= 8000 -> 3.0; else -> 1.0 } },
        "Clásica" to { hz: Int -> when { hz <= 150 -> 2.0; hz >= 6000 -> 2.5; else -> 0.0 } },
        "Acústica" to { hz: Int -> when { hz <= 150 -> 1.5; hz in 1000..5000 -> 2.0; else -> 0.5 } },
    )

    fun attach(audioSessionId: Int) {
        release()
        eq = runCatching { Equalizer(0, audioSessionId) }.getOrNull()
        bass = runCatching { BassBoost(0, audioSessionId) }.getOrNull()
        loudness = runCatching { LoudnessEnhancer(audioSessionId) }.getOrNull()
        val e = eq
        _info.value = if (e == null) null else runCatching {
            val n = e.numberOfBands.toInt()
            val range = e.bandLevelRange
            EqInfo(
                centerHz = (0 until n).map { e.getCenterFreq(it.toShort()) / 1000 },
                minLevel = range[0].toInt(),
                maxLevel = range[1].toInt(),
                devicePresets = (0 until e.numberOfPresets).map { e.getPresetName(it.toShort()) },
                bassSupported = bass?.strengthSupported == true,
            )
        }.getOrNull()
        job = scope.launch { SettingsStore.state.collect { apply(it) } }
    }

    /** Ganancia positiva de ReplayGain (la negativa se aplica bajando el volumen). */
    fun setLoudnessGain(mB: Int) {
        loudnessGainMb = mB.coerceIn(0, 600)
        apply(SettingsStore.state.value)
    }

    private fun apply(s: Settings) {
        val pure = s.hifiMode // Hi-Fi: ruta de audio pura, sin efectos
        runCatching {
            loudness?.let { l ->
                val on = !pure && loudnessGainMb > 0
                if (on) l.setTargetGain(loudnessGainMb)
                l.enabled = on
            }
        }
        runCatching {
            eq?.let { e ->
                e.enabled = s.eqEnabled && !pure
                if (s.eqEnabled && !pure) {
                    val range = e.bandLevelRange
                    s.eqBands.forEachIndexed { i, level ->
                        if (i < e.numberOfBands) {
                            e.setBandLevel(i.toShort(), level.coerceIn(range[0].toInt(), range[1].toInt()).toShort())
                        }
                    }
                }
            }
        }
        runCatching {
            bass?.let { b ->
                val on = s.eqEnabled && !pure && s.bassBoost > 0 && b.strengthSupported
                b.enabled = on
                if (on) b.setStrength(s.bassBoost.coerceIn(0, 1000).toShort())
            }
        }
    }

    /** Niveles (mB) de una curva Stellar para las bandas de este dispositivo. */
    fun levelsForCurve(curve: (Int) -> Double): List<Int> {
        val info = _info.value ?: return emptyList()
        return info.centerHz.map { hz: Int ->
            (curve(hz) * 100).roundToInt().coerceIn(info.minLevel, info.maxLevel)
        }
    }

    /** Niveles (mB) de un preset del fabricante. */
    fun levelsForDevicePreset(index: Int): List<Int> {
        val e = eq ?: return emptyList()
        return runCatching {
            e.usePreset(index.toShort())
            (0 until e.numberOfBands).map { e.getBandLevel(it.toShort()).toInt() }
        }.getOrDefault(emptyList())
    }

    fun release() {
        job?.cancel()
        job = null
        runCatching { eq?.release() }
        runCatching { bass?.release() }
        runCatching { loudness?.release() }
        eq = null
        bass = null
        loudness = null
    }
}
