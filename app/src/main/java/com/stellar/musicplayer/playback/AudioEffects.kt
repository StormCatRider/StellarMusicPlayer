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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

    // ---------- Anti-chasquido ----------
    // Activar/desactivar un efecto de audio de golpe produce un "click" o estática.
    // Antes de esos cambios se baja el volumen ~0.12 s, se aplica el cambio y se sube ~0.25 s.

    /** Multiplicador de volumen (0..1) que aplica el servicio sobre el reproductor. */
    @Volatile var duck: Float = 1f
        private set

    /** true mientras hay una transición: el servicio actualiza el volumen más seguido. */
    @Volatile var ducking: Boolean = false
        private set

    /** El servicio lo usa para aplicar [duck] al volumen en cada paso de la rampa, sin retraso. */
    var volumeHook: (() -> Unit)? = null

    private val mutex = Mutex()
    private var lastEq: Boolean? = null
    private var lastBass: Boolean? = null
    private var lastLoud: Boolean? = null
    private var lastBands: List<Int> = emptyList()

    private data class Wanted(val eq: Boolean, val bass: Boolean, val loud: Boolean, val bands: List<Int>)

    private fun wanted(s: Settings): Wanted {
        val pure = s.hifiMode // Hi-Fi: ruta de audio pura, sin efectos
        return Wanted(
            eq = s.eqEnabled && !pure,
            bass = s.eqEnabled && !pure && s.bassBoost > 0 && bass?.strengthSupported == true,
            loud = !pure && loudnessGainMb > 0,
            bands = s.eqBands,
        )
    }

    private fun apply(s: Settings) {
        val w = wanted(s)
        val flips = (lastEq != null && w.eq != lastEq) || (lastBass != null && w.bass != lastBass) ||
            (lastLoud != null && w.loud != lastLoud)
        // Saltos grandes de ecualización (cambio de preset) también hacen click; los pasos del deslizador no
        val bigJump = w.eq && lastBands.isNotEmpty() && w.bands.size == lastBands.size &&
            w.bands.zip(lastBands).any { (a, b) -> kotlin.math.abs(a - b) > 300 }

        if (flips || bigJump || ducking) {
            scope.launch {
                mutex.withLock {
                    try {
                        ducking = true
                        ramp(to = 0f, millis = 120)
                        applyNow(SettingsStore.state.value) // siempre los ajustes más recientes
                        delay(60)
                        ramp(to = 1f, millis = 250)
                    } finally {
                        duck = 1f
                        ducking = false
                        volumeHook?.invoke()
                    }
                }
            }
        } else {
            applyNow(s)
        }
    }

    private suspend fun ramp(to: Float, millis: Int) {
        val from = duck
        val steps = (millis / 10).coerceAtLeast(1)
        for (i in 1..steps) {
            val t = i / steps.toFloat()
            // curva suave (seno) para que la bajada no se note
            duck = from + (to - from) * (0.5f - 0.5f * kotlin.math.cos(Math.PI.toFloat() * t))
            volumeHook?.invoke()
            delay(10)
        }
        duck = to
        volumeHook?.invoke()
    }

    private fun applyNow(s: Settings) {
        val w = wanted(s)
        runCatching {
            loudness?.let { l ->
                if (w.loud) l.setTargetGain(loudnessGainMb)
                if (l.enabled != w.loud) l.enabled = w.loud
            }
        }
        runCatching {
            eq?.let { e ->
                if (w.eq) {
                    val range = e.bandLevelRange
                    s.eqBands.forEachIndexed { i, level ->
                        if (i < e.numberOfBands) {
                            e.setBandLevel(i.toShort(), level.coerceIn(range[0].toInt(), range[1].toInt()).toShort())
                        }
                    }
                }
                if (e.enabled != w.eq) e.enabled = w.eq
            }
        }
        runCatching {
            bass?.let { b ->
                if (w.bass) b.setStrength(s.bassBoost.coerceIn(0, 1000).toShort())
                if (b.enabled != w.bass) b.enabled = w.bass
            }
        }
        lastEq = w.eq
        lastBass = w.bass
        lastLoud = w.loud
        lastBands = w.bands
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
            // Leer los niveles del preset sin aplicarlo en vivo (se aplicará con el anti-chasquido)
            val before = (0 until e.numberOfBands).map { e.getBandLevel(it.toShort()) }
            e.usePreset(index.toShort())
            val levels = (0 until e.numberOfBands).map { e.getBandLevel(it.toShort()).toInt() }
            before.forEachIndexed { i, lv -> e.setBandLevel(i.toShort(), lv) }
            levels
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
        lastEq = null
        lastBass = null
        lastLoud = null
        lastBands = emptyList()
    }
}
