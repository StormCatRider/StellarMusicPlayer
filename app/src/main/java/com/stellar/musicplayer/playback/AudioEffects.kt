package com.stellar.musicplayer.playback

import com.stellar.musicplayer.data.t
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
        t("Flat", "Plano") to { _: Int -> 0.0 },
        t("Bass", "Graves") to { hz: Int -> when { hz <= 80 -> 6.0; hz <= 250 -> 4.0; hz <= 500 -> 1.5; else -> 0.0 } },
        t("Vocal", "Voz") to { hz: Int -> when { hz <= 150 -> -2.0; hz in 500..4000 -> 3.0; hz > 6000 -> 1.0; else -> 0.0 } },
        t("Bright", "Brillante") to { hz: Int -> when { hz >= 6000 -> 4.0; hz >= 2000 -> 2.0; else -> 0.0 } },
        "Rock" to { hz: Int -> when { hz <= 150 -> 4.0; hz in 400..1500 -> -1.0; hz >= 4000 -> 3.0; else -> 1.0 } },
        t("Electronic", "Electrónica") to { hz: Int -> when { hz <= 100 -> 5.0; hz in 800..2000 -> -1.0; hz >= 8000 -> 3.0; else -> 1.0 } },
        t("Classical", "Clásica") to { hz: Int -> when { hz <= 150 -> 2.0; hz >= 6000 -> 2.5; else -> 0.0 } },
        t("Acoustic", "Acústica") to { hz: Int -> when { hz <= 150 -> 1.5; hz in 1000..5000 -> 2.0; else -> 0.5 } },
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
    // Desconectar un efecto de audio (enabled = false) hace que Android lo quite de la cadena y
    // en muchos teléfonos eso suena como un golpe ("micrófono desconectado de la bocina"), aunque
    // se baje el volumen del reproductor. Por eso el ecualizador y los graves NO se desconectan al
    // apagarlos desde el switch: sus niveles bajan suavemente a 0 dB (plano) y se quedan conectados.
    // Solo el modo Hi-Fi (ruta pura) los desconecta de verdad, y eso sí va con la bajada de volumen.

    /** Multiplicador de volumen (0..1) que aplica el servicio sobre el reproductor. */
    @Volatile var duck: Float = 1f
        private set

    /** true mientras hay una transición: el servicio actualiza el volumen más seguido. */
    @Volatile var ducking: Boolean = false
        private set

    /** El servicio lo usa para aplicar [duck] al volumen en cada paso de la rampa, sin retraso. */
    var volumeHook: (() -> Unit)? = null

    private val mutex = Mutex()
    private var lastPure: Boolean? = null
    private var rampJob: Job? = null

    /** Lo que está aplicado ahora mismo en los efectos (para rampas sin saltos). */
    private var appliedBands = IntArray(0)
    private var appliedBass = 0
    private var appliedLoud = 0

    private data class Target(val pure: Boolean, val bands: IntArray, val bass: Int, val loud: Int)

    private fun target(s: Settings): Target {
        val pure = s.hifiMode // Hi-Fi: ruta de audio pura, sin efectos
        val on = s.eqEnabled && !pure
        val n = runCatching { eq?.numberOfBands?.toInt() ?: 0 }.getOrDefault(0)
        val range = runCatching { eq?.bandLevelRange }.getOrNull()
        val bands = IntArray(n) { i ->
            val lv = if (on) s.eqBands.getOrElse(i) { 0 } else 0
            if (range != null) lv.coerceIn(range[0].toInt(), range[1].toInt()) else lv
        }
        val bassOn = on && bass?.strengthSupported == true
        return Target(
            pure = pure,
            bands = bands,
            bass = if (bassOn) s.bassBoost.coerceIn(0, 1000) else 0,
            loud = if (!pure) loudnessGainMb else 0,
        )
    }

    private fun apply(s: Settings) {
        val t = target(s)
        val prevPure = lastPure
        when {
            prevPure == null -> {
                // Primera vez (al crear el servicio, antes de sonar): directo
                setLevels(t.bands, t.bass, t.loud)
                setConnected(!t.pure)
                lastPure = t.pure
            }
            prevPure != t.pure -> {
                // Entrar o salir de Hi-Fi: aquí sí se conectan/desconectan los efectos, con bajada de volumen
                lastPure = t.pure
                rampJob?.cancel()
                scope.launch {
                    mutex.withLock {
                        try {
                            ducking = true
                            ramp(to = 0f, millis = 120)
                            val now = target(SettingsStore.state.value)
                            if (now.pure) {
                                setLevels(IntArray(appliedBands.size), 0, 0)
                                setConnected(false)
                            } else {
                                setConnected(true)
                                setLevels(now.bands, now.bass, now.loud)
                            }
                            delay(60)
                            ramp(to = 1f, millis = 250)
                        } finally {
                            duck = 1f
                            ducking = false
                            volumeHook?.invoke()
                        }
                    }
                }
            }
            t.pure -> Unit // en Hi-Fi no se toca nada
            else -> {
                // Encender/apagar el EQ, cambiar de preset o mover un deslizador: rampa de niveles
                rampJob?.cancel()
                rampJob = scope.launch { rampLevels(t) }
            }
        }
    }

    /** Bajada/subida suave del volumen del reproductor (solo para conectar/desconectar en Hi-Fi). */
    private suspend fun ramp(to: Float, millis: Int) {
        val from = duck
        val steps = (millis / 10).coerceAtLeast(1)
        for (i in 1..steps) {
            val t = i / steps.toFloat()
            duck = from + (to - from) * (0.5f - 0.5f * kotlin.math.cos(Math.PI.toFloat() * t))
            volumeHook?.invoke()
            delay(10)
        }
        duck = to
        volumeHook?.invoke()
    }

    /** Lleva bandas, graves y LoudnessEnhancer a [t] en pasos de ≤0.5 dB (≈15 ms cada uno). */
    private suspend fun rampLevels(t: Target) {
        val fromBands = if (appliedBands.size == t.bands.size) appliedBands.copyOf() else IntArray(t.bands.size)
        val fromBass = appliedBass
        val fromLoud = appliedLoud
        var maxDelta = kotlin.math.abs(t.bass - fromBass) / 2 // 1000 de fuerza ≈ 5 dB
        maxDelta = maxOf(maxDelta, kotlin.math.abs(t.loud - fromLoud))
        t.bands.forEachIndexed { i, v -> maxDelta = maxOf(maxDelta, kotlin.math.abs(v - fromBands[i])) }
        val steps = (maxDelta / 50).coerceIn(1, 24)
        for (k in 1..steps) {
            val f = k / steps.toFloat()
            val e = 0.5f - 0.5f * kotlin.math.cos(Math.PI.toFloat() * f) // curva suave
            setLevels(
                IntArray(t.bands.size) { i -> (fromBands[i] + (t.bands[i] - fromBands[i]) * e).roundToInt() },
                (fromBass + (t.bass - fromBass) * e).roundToInt(),
                (fromLoud + (t.loud - fromLoud) * e).roundToInt(),
            )
            if (k < steps) delay(15)
        }
    }

    private fun setLevels(bands: IntArray, bassStrength: Int, loudMb: Int) {
        runCatching {
            eq?.let { e ->
                bands.forEachIndexed { i, lv -> if (i < e.numberOfBands) e.setBandLevel(i.toShort(), lv.toShort()) }
            }
        }
        appliedBands = bands.copyOf()
        runCatching { if (bass?.strengthSupported == true) bass?.setStrength(bassStrength.toShort()) }
        appliedBass = bassStrength
        runCatching { loudness?.setTargetGain(loudMb) }
        appliedLoud = loudMb
    }

    /** Conecta o desconecta los efectos de la cadena de audio (solo al iniciar y con Hi-Fi). */
    private fun setConnected(on: Boolean) {
        runCatching { eq?.let { if (it.enabled != on) it.enabled = on } }
        runCatching { bass?.let { b -> val want = on && b.strengthSupported; if (b.enabled != want) b.enabled = want } }
        runCatching { loudness?.let { if (it.enabled != on) it.enabled = on } }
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
        rampJob?.cancel()
        rampJob = null
        lastPure = null
        appliedBands = IntArray(0)
        appliedBass = 0
        appliedLoud = 0
    }
}
