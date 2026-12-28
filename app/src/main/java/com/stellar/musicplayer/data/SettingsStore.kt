package com.stellar.musicplayer.data

import android.content.Context
import android.content.SharedPreferences
import com.stellar.musicplayer.ui.theme.Palettes
import com.stellar.musicplayer.ui.theme.StellarPalette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

data class UserEqPreset(val name: String, val levels: List<Int>)

data class Settings(
    val themeId: String = "ember",
    val customThemes: List<StellarPalette> = emptyList(),
    val coverTint: Boolean = true,
    val showTechInfo: Boolean = true,
    val resumeOnHeadphones: Boolean = true,
    /** 0 = gapless (sin fundido). */
    val crossfadeMs: Int = 0,
    val eqEnabled: Boolean = false,
    /** Nombre del preset elegido (para resaltar el chip). */
    val eqPresetLabel: String = "Plano",
    /** Niveles por banda en milibeles (100 mB = 1 dB). */
    val eqBands: List<Int> = emptyList(),
    val eqUserPresets: List<UserEqPreset> = emptyList(),
    /** 0..1000 */
    val bassBoost: Int = 0,
    val minDurationSec: Int = 30,
    val favorites: Set<String> = emptySet(),
    /** Carpetas excluidas de la biblioteca (incluye sus subcarpetas). */
    val excludedFolders: Set<String> = emptySet(),
    /** Modo Hi-Fi: ruta pura + bit-perfect por USB DAC. */
    val hifiMode: Boolean = false,
    /** Normalización de volumen (ReplayGain). */
    val normalization: Boolean = false,
    val normalizationAlbum: Boolean = false,
    /** "square" o "vinyl" */
    val coverStyle: String = "square",
    /** Barra de progreso: "classic", "thin" (fina), "wave" (onda), "sound" (forma del sonido) o "cat" (gatito). */
    val seekBarStyle: String = "classic",
    /** Fondo animado con la música. */
    val animatedBg: Boolean = false,
    /** "tones" (graves/medios/agudos), "cover", "theme" o "adaptive" (Adaptativa: zonas de la portada) */
    val animatedColorMode: String = "tones",
    val glowFill: Boolean = true,
    val glowEdges: Boolean = true,
    val glowIntensity: Float = 0.8f,
    /**
     * Estilos combinables: "breath" (respiración), "beat" (pulso suave en golpes), "wave" (ola de color),
     * "still" (fijo) y "race" (carrera: los colores recorren el borde; solo en Adaptativa).
     */
    val glowStyles: Set<String> = setOf("breath"),
    /** 0 = muy suave · 1 = reactivo */
    val glowSmoothness: Float = 0.3f,
    /** Nombres de los Bluetooth del coche. */
    val carDevices: Set<String> = emptySet(),
    /** Mostrar Stellar sobre la pantalla de bloqueo si estaba abierto. */
    val showOnLockScreen: Boolean = false,
    /** El icono de la app cambia según el tema. */
    val themedIcon: Boolean = true,
    /** Cómo se elige el color de la portada: "vivid" (más vivo), "dominant" (más presente), "soft" (más suave). */
    val coverColorMode: String = "vivid",
    /** Detecta portadas negras, grises y metálicas y les da su propio fondo (negro real, gris real o metal). */
    val detectNeutralCovers: Boolean = true,
    /** Idioma: "system" (el del teléfono), "es" o "en". */
    val language: String = "system",
    /** Aviso de apoyo (solo en la versión de GitHub): 0 = aún no, 1 = se mostró a los 1,000 min y eligió "Ahora no", 2 = ya no se muestra. */
    val donationStage: Int = 0,
    /** Minutos escuchados cuando se mostró el primer aviso (para que el segundo no salga enseguida). */
    val donationShownAtMin: Long = 0L,
    /** Intensidad del color del fondo y la luz: "sober" (sobrio), "vivid" (vivo), "neon" (neón). */
    val colorVividness: String = "vivid",
    /** Adaptativa: "soft" (difuminado suave) o "led" (LEDs neón con segmentos visibles). */
    val adaptiveLook: String = "soft",
    /** Adaptativa: zonas de color por lado de la portada (3..16). */
    val adaptiveZones: Int = 8,
    /** Adaptativa: tamaño del halo y de la luz (0..1). */
    val adaptiveSize: Float = 0.55f,
    /** Adaptativa: velocidad de la carrera (0..1). */
    val adaptiveSpeed: Float = 0.5f,
    /** Adaptativa: cómo se elige el color de cada zona: "wedge" (por zonas) o "palette" (paleta). */
    val adaptiveSampling: String = "wedge",
    /** Adaptativa, fondo (combinables): "blur" (portada difuminada), "blobs" (manchas), "edges" (bordes proyectados). */
    val adaptiveFills: Set<String> = setOf("blur"),
    /** Adaptativa + Tonos (fondo): el fondo Adaptativo también reacciona a graves/medios/agudos. */
    val adaptiveTones: Boolean = false,
    /** Cómo se juntan: "freq" (zonas por frecuencia), "mix" (mezclar colores), "hue" (tonos cambian el matiz). */
    val adaptiveTonesMode: String = "freq",
    /** Fuerza de la mezcla con los tonos (0..1). */
    val adaptiveTonesMix: Float = 0.5f,
    /** Adaptativa + tonos (matiz y mezcla): qué tan vivo sale el color de los tonos (0 apagado, 0.5 normal, 1 muy vivo). */
    val adaptiveTonesVivid: Float = 0.5f,
    /** Adaptativa + tonos: cuánto gira el matiz (o cuánto se mezcla el color de los tonos), 0..1. */
    val adaptiveTonesSpan: Float = 0.5f,
    /** Adaptativa, color de los bordes de pantalla: "zones" (por zonas), "cover", "theme" o "tones". */
    val adaptiveEdgeColor: String = "zones",
    /** Adaptativa: halo alrededor de la portada / vinilo. */
    val glowHalo: Boolean = true,
    /** Adaptativa: solo encender la luz mientras el teléfono carga (ahorro de batería). */
    val glowOnlyCharging: Boolean = false,
    /** Mixes: mostrar "¿Por qué esta canción?" debajo de cada canción. */
    val showMixReasons: Boolean = false,
)

data class PlaybackSnapshot(
    val ids: List<Long>,
    val index: Int,
    val positionMs: Long,
    val title: String,
    val artist: String,
)

/**
 * Ajustes en SharedPreferences expuestos como StateFlow.
 * La app y el servicio viven en el mismo proceso, así que ambos leen el mismo estado.
 */
object SettingsStore {
    private lateinit var prefs: SharedPreferences
    private lateinit var snapPrefs: SharedPreferences

    private val _state = MutableStateFlow(Settings())
    val state: StateFlow<Settings> = _state

    fun init(context: Context) {
        prefs = context.getSharedPreferences("stellar_settings", Context.MODE_PRIVATE)
        snapPrefs = context.getSharedPreferences("stellar_snapshot", Context.MODE_PRIVATE)
        _state.value = read()
        I18n.set(_state.value.language)
    }

    fun update(transform: (Settings) -> Settings) {
        _state.update(transform)
        write(_state.value)
        I18n.set(_state.value.language)
    }

    fun isFavorite(song: Song) = song.path in _state.value.favorites

    fun toggleFavorite(song: Song) = update {
        val favs = it.favorites.toMutableSet()
        if (!favs.add(song.path)) favs.remove(song.path)
        it.copy(favorites = favs)
    }

    private fun read(): Settings {
        val d = Settings()
        val customThemes = StellarPalette.listFromJson(prefs.getString("customThemes", "[]"))
        // Si el tema guardado ya no existe (cambió de nombre en una actualización), se usa el tema por defecto
        val savedTheme = prefs.getString("themeId", d.themeId)
        val themeId = Palettes.all(customThemes).firstOrNull { it.id == savedTheme }?.id ?: d.themeId
        return Settings(
            themeId = themeId,
            customThemes = customThemes,
            coverTint = prefs.getBoolean("coverTint", d.coverTint),
            showTechInfo = prefs.getBoolean("showTechInfo", d.showTechInfo),
            resumeOnHeadphones = prefs.getBoolean("resumeOnHeadphones", d.resumeOnHeadphones),
            crossfadeMs = prefs.getInt("crossfadeMs", d.crossfadeMs),
            eqEnabled = prefs.getBoolean("eqEnabled", d.eqEnabled),
            eqPresetLabel = prefs.getString("eqPresetLabel", d.eqPresetLabel) ?: d.eqPresetLabel,
            eqBands = prefs.getString("eqBands", "")!!.split(',').mapNotNull { it.trim().toIntOrNull() },
            eqUserPresets = readUserPresets(prefs.getString("eqUserPresets", "[]")),
            bassBoost = prefs.getInt("bassBoost", d.bassBoost),
            minDurationSec = prefs.getInt("minDurationSec", d.minDurationSec),
            favorites = prefs.getStringSet("favorites", emptySet())!!.toSet(),
            excludedFolders = prefs.getStringSet("excludedFolders", emptySet())!!.toSet(),
            hifiMode = prefs.getBoolean("hifiMode", d.hifiMode),
            normalization = prefs.getBoolean("normalization", d.normalization),
            normalizationAlbum = prefs.getBoolean("normalizationAlbum", d.normalizationAlbum),
            coverStyle = prefs.getString("coverStyle", d.coverStyle) ?: d.coverStyle,
            seekBarStyle = prefs.getString("seekBarStyle", d.seekBarStyle) ?: d.seekBarStyle,
            animatedBg = prefs.getBoolean("animatedBg", d.animatedBg),
            animatedColorMode = prefs.getString("animatedColorMode", d.animatedColorMode) ?: d.animatedColorMode,
            glowFill = prefs.getBoolean("glowFill", d.glowFill),
            glowEdges = prefs.getBoolean("glowEdges", d.glowEdges),
            glowIntensity = prefs.getFloat("glowIntensity", d.glowIntensity),
            glowStyles = prefs.getStringSet("glowStyles", d.glowStyles)!!.toSet().ifEmpty { d.glowStyles },
            glowSmoothness = prefs.getFloat("glowSmoothness", d.glowSmoothness),
            carDevices = prefs.getStringSet("carDevices", emptySet())!!.toSet(),
            showOnLockScreen = prefs.getBoolean("showOnLockScreen", d.showOnLockScreen),
            themedIcon = prefs.getBoolean("themedIcon", d.themedIcon),
            coverColorMode = prefs.getString("coverColorMode", d.coverColorMode) ?: d.coverColorMode,
            detectNeutralCovers = prefs.getBoolean("detectNeutralCovers", d.detectNeutralCovers),
            language = prefs.getString("language", d.language) ?: d.language,
            donationStage = prefs.getInt("donationStage", d.donationStage),
            donationShownAtMin = prefs.getLong("donationShownAtMin", d.donationShownAtMin),
            colorVividness = prefs.getString("colorVividness", d.colorVividness) ?: d.colorVividness,
            adaptiveLook = prefs.getString("adaptiveLook", d.adaptiveLook) ?: d.adaptiveLook,
            adaptiveZones = prefs.getInt("adaptiveZones", d.adaptiveZones).coerceIn(3, 16),
            adaptiveSize = prefs.getFloat("adaptiveSize", d.adaptiveSize),
            adaptiveSpeed = prefs.getFloat("adaptiveSpeed", d.adaptiveSpeed),
            adaptiveSampling = prefs.getString("adaptiveSampling", d.adaptiveSampling) ?: d.adaptiveSampling,
            adaptiveFills = prefs.getStringSet("adaptiveFills", d.adaptiveFills)!!.toSet(),
            adaptiveTones = prefs.getBoolean("adaptiveTones", d.adaptiveTones),
            adaptiveTonesMode = prefs.getString("adaptiveTonesMode", d.adaptiveTonesMode) ?: d.adaptiveTonesMode,
            adaptiveTonesMix = prefs.getFloat("adaptiveTonesMix", d.adaptiveTonesMix),
            adaptiveTonesVivid = prefs.getFloat("adaptiveTonesVivid", d.adaptiveTonesVivid),
            adaptiveTonesSpan = prefs.getFloat("adaptiveTonesSpan", d.adaptiveTonesSpan),
            adaptiveEdgeColor = prefs.getString("adaptiveEdgeColor", d.adaptiveEdgeColor) ?: d.adaptiveEdgeColor,
            glowHalo = prefs.getBoolean("glowHalo", d.glowHalo),
            glowOnlyCharging = prefs.getBoolean("glowOnlyCharging", d.glowOnlyCharging),
            showMixReasons = prefs.getBoolean("showMixReasons", d.showMixReasons),
        )
    }

    private fun write(s: Settings) {
        prefs.edit()
            .putString("themeId", s.themeId)
            .putString("customThemes", StellarPalette.listToJson(s.customThemes))
            .putBoolean("coverTint", s.coverTint)
            .putBoolean("showTechInfo", s.showTechInfo)
            .putBoolean("resumeOnHeadphones", s.resumeOnHeadphones)
            .putInt("crossfadeMs", s.crossfadeMs)
            .putBoolean("eqEnabled", s.eqEnabled)
            .putString("eqPresetLabel", s.eqPresetLabel)
            .putString("eqBands", s.eqBands.joinToString(","))
            .putString("eqUserPresets", writeUserPresets(s.eqUserPresets))
            .putInt("bassBoost", s.bassBoost)
            .putInt("minDurationSec", s.minDurationSec)
            .putStringSet("favorites", HashSet(s.favorites))
            .putStringSet("excludedFolders", HashSet(s.excludedFolders))
            .putBoolean("hifiMode", s.hifiMode)
            .putBoolean("normalization", s.normalization)
            .putBoolean("normalizationAlbum", s.normalizationAlbum)
            .putString("coverStyle", s.coverStyle)
            .putString("seekBarStyle", s.seekBarStyle)
            .putBoolean("animatedBg", s.animatedBg)
            .putString("animatedColorMode", s.animatedColorMode)
            .putBoolean("glowFill", s.glowFill)
            .putBoolean("glowEdges", s.glowEdges)
            .putFloat("glowIntensity", s.glowIntensity)
            .putStringSet("glowStyles", HashSet(s.glowStyles))
            .putFloat("glowSmoothness", s.glowSmoothness)
            .putStringSet("carDevices", HashSet(s.carDevices))
            .putBoolean("showOnLockScreen", s.showOnLockScreen)
            .putBoolean("themedIcon", s.themedIcon)
            .putString("coverColorMode", s.coverColorMode)
            .putBoolean("detectNeutralCovers", s.detectNeutralCovers)
            .putString("language", s.language)
            .putInt("donationStage", s.donationStage)
            .putLong("donationShownAtMin", s.donationShownAtMin)
            .putString("colorVividness", s.colorVividness)
            .putString("adaptiveLook", s.adaptiveLook)
            .putInt("adaptiveZones", s.adaptiveZones)
            .putFloat("adaptiveSize", s.adaptiveSize)
            .putFloat("adaptiveSpeed", s.adaptiveSpeed)
            .putString("adaptiveSampling", s.adaptiveSampling)
            .putStringSet("adaptiveFills", HashSet(s.adaptiveFills))
            .putBoolean("adaptiveTones", s.adaptiveTones)
            .putString("adaptiveTonesMode", s.adaptiveTonesMode)
            .putFloat("adaptiveTonesMix", s.adaptiveTonesMix)
            .putFloat("adaptiveTonesVivid", s.adaptiveTonesVivid)
            .putFloat("adaptiveTonesSpan", s.adaptiveTonesSpan)
            .putString("adaptiveEdgeColor", s.adaptiveEdgeColor)
            .putBoolean("glowHalo", s.glowHalo)
            .putBoolean("glowOnlyCharging", s.glowOnlyCharging)
            .putBoolean("showMixReasons", s.showMixReasons)
            .apply()
    }

    private fun readUserPresets(json: String?): List<UserEqPreset> = runCatching {
        val arr = JSONArray(json ?: "[]")
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val lv = o.getJSONArray("levels")
            UserEqPreset(o.getString("name"), (0 until lv.length()).map { lv.getInt(it) })
        }
    }.getOrDefault(emptyList())

    private fun writeUserPresets(list: List<UserEqPreset>): String = JSONArray().apply {
        list.forEach { p ->
            put(JSONObject().put("name", p.name).put("levels", JSONArray(p.levels)))
        }
    }.toString()

    // ---------- Estado de reproducción para reanudar ----------

    fun saveSnapshot(snapshot: PlaybackSnapshot) {
        snapPrefs.edit()
            .putString("ids", snapshot.ids.joinToString(","))
            .putInt("index", snapshot.index)
            .putLong("position", snapshot.positionMs)
            .putString("title", snapshot.title)
            .putString("artist", snapshot.artist)
            .apply()
    }

    /** Modo de repetición (Player.REPEAT_MODE_*): se guarda aparte para que no se pierda si el servicio se reinicia. */
    fun saveRepeatMode(mode: Int) {
        snapPrefs.edit().putInt("repeat", mode).apply()
    }

    fun loadRepeatMode(): Int = snapPrefs.getInt("repeat", 0)

    fun loadSnapshot(): PlaybackSnapshot? {
        val ids = snapPrefs.getString("ids", "")!!.split(',').mapNotNull { it.toLongOrNull() }
        if (ids.isEmpty()) return null
        return PlaybackSnapshot(
            ids = ids,
            index = snapPrefs.getInt("index", 0),
            positionMs = snapPrefs.getLong("position", 0),
            title = snapPrefs.getString("title", "") ?: "",
            artist = snapPrefs.getString("artist", "") ?: "",
        )
    }
}
