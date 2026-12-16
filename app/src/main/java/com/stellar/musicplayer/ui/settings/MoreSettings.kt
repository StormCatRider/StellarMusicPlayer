package com.stellar.musicplayer.ui.settings

import com.stellar.musicplayer.data.t
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.stellar.musicplayer.data.MusicRepository
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.data.folderDisplayName
import com.stellar.musicplayer.playback.OutputInfo
import com.stellar.musicplayer.ui.components.SelectableChip
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Apariencia: portada cuadrada o vinilo, fondo animado y sus colores. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceSettings() {
    val s by SettingsStore.state.collectAsState()
    Text(t("Cover style", "Estilo de portada"), style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
        SelectableChip(t("Square", "Cuadrada"), s.coverStyle == "square") { SettingsStore.update { it.copy(coverStyle = "square") } }
        SelectableChip(t("Spinning vinyl", "Vinilo girando"), s.coverStyle == "vinyl") { SettingsStore.update { it.copy(coverStyle = "vinyl") } }
    }
    Text(t("Progress bar", "Barra de progreso"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(vertical = 6.dp),
    ) {
        listOf(
            "classic" to t("Classic", "Clásica"), "thin" to t("Thin", "Fina"), "wave" to t("Wave", "Onda"),
            "sound" to t("Sound shape", "Forma del sonido"), "cat" to t("Kitty", "Gatito"),
        ).forEach { (id, label) ->
            SelectableChip(label, s.seekBarStyle == id) { SettingsStore.update { it.copy(seekBarStyle = id) } }
        }
    }
    Text(
        when (s.seekBarStyle) {
            "thin" -> t("A slim line with a dot", "Una línea delgada con un punto")
            "wave" -> t("Moves while the music plays and flattens when paused", "Se mueve mientras suena y se aplana en pausa")
            "sound" -> t("The real volume of each song. The first time, it takes a moment to analyze", "El volumen real de cada canción. La primera vez tarda un momento en analizarla")
            "cat" -> t("Walks along the song and sits down when paused", "Camina por la canción y se sienta en pausa")
            else -> t("The usual bar", "La barra de siempre")
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    SeekBarPreview(s.seekBarStyle)
    Text(t("Cover color", "Color de la portada"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
        SelectableChip(t("Most vivid", "Más vivo"), s.coverColorMode == "vivid") { SettingsStore.update { it.copy(coverColorMode = "vivid") } }
        SelectableChip(t("Most present", "Más presente"), s.coverColorMode == "dominant") { SettingsStore.update { it.copy(coverColorMode = "dominant") } }
        SelectableChip(t("Softest", "Más suave"), s.coverColorMode == "soft") { SettingsStore.update { it.copy(coverColorMode = "soft") } }
    }
    Text(
        when (s.coverColorMode) {
            "dominant" -> t("The color that takes up the most space on the cover", "El color que ocupa más espacio en la portada")
            "soft" -> t("Muted, elegant tones from the cover", "Tonos apagados y elegantes de la portada")
            else -> t("The most eye-catching color on the cover", "El color más llamativo de la portada")
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    SwitchRow(
        t("Detect dark and metallic covers", "Detectar portadas oscuras y metálicas"),
        t("Black covers use their real black and silver or gold ones a metal background; ", "Las portadas negras usan su negro real y las plateadas o doradas un fondo de metal; ") +
            t("the color of their title or logo goes to the light", "el color de su título o logo va a la luz"),
        s.detectNeutralCovers,
    ) { v -> SettingsStore.update { it.copy(detectNeutralCovers = v) } }
    Text(t("Color intensity", "Intensidad del color"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
        SelectableChip(t("Subtle", "Sobrio"), s.colorVividness == "sober") { SettingsStore.update { it.copy(colorVividness = "sober") } }
        SelectableChip(t("Vivid", "Vivo"), s.colorVividness == "vivid") { SettingsStore.update { it.copy(colorVividness = "vivid") } }
        SelectableChip(t("Neon", "Neón"), s.colorVividness == "neon") { SettingsStore.update { it.copy(colorVividness = "neon") } }
    }
    Text(
        when (s.colorVividness) {
            "sober" -> t("Dark, understated tones, like the original Walkman", "Tonos oscuros y discretos, como el Walkman original")
            "neon" -> t("Maximum saturation and stronger light; text stays readable", "Saturación al máximo y luz más intensa; el texto se sigue leyendo")
            else -> t("Stronger colors for background and light, keeping the Walkman style", "Fondo y luz con colores más fuertes, sin perder el estilo Walkman")
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(8.dp))
    SwitchRow(
        t("Background animated with the music", "Fondo animado con la música"),
        t("The background pulses with the beat and volume (Home, player and mini player)", "El fondo pulsa con el beat y el volumen (Inicio, reproductor y mini reproductor)"),
        s.animatedBg,
    ) { v -> SettingsStore.update { it.copy(animatedBg = v) } }
    if (s.animatedBg) {
        if (s.hifiMode) {
            Text(
                t("In Hi-Fi mode the animated background pauses so it doesn't touch the audio.", "En modo Hi-Fi el fondo animado se pausa para no tocar el audio."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Text(t("Animation style (you can combine)", "Estilo de animación (puedes combinar)"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
        val styleOptions = buildList {
            add("breath" to t("Breathing", "Respiración")); add("beat" to t("Soft pulse on beats", "Pulso suave en golpes")); add("wave" to t("Color wave", "Ola de color"))
            add("still" to t("Steady", "Fijo"))
            if (s.animatedColorMode == "adaptive") add("race" to t("Race", "Carrera"))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            styleOptions.forEach { (id, label) ->
                SelectableChip(label, id in s.glowStyles) {
                    SettingsStore.update {
                        val next = if (id in it.glowStyles) it.glowStyles - id else it.glowStyles + id
                        it.copy(glowStyles = next.ifEmpty { setOf("breath") }) // siempre al menos uno
                    }
                }
            }
        }
        Text(
            when {
                s.glowStyles.size > 1 -> t("Combined: they blend smoothly", "Combinados: se mezclan de forma suave")
                "beat" in s.glowStyles -> t("Lights up a bit with bass hits and fades out slowly", "Se enciende un poco con los golpes de bajo y se apaga despacio")
                "wave" in s.glowStyles -> t("Brightness barely changes; the color flows slowly with the tones", "El brillo casi no cambia; el color fluye lento con los tonos")
                "still" in s.glowStyles -> t("Steady brightness, not moving with the music", "Brillo fijo, sin moverse con la música")
                "race" in s.glowStyles -> t("The cover's colors run around the edge, like LEDs in race mode", "Los colores de la portada recorren el borde, como LEDs en modo carrera")
                else -> t("Rises and falls slowly with the volume, like breathing", "Sube y baja despacio con el volumen, como respirando")
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(t("Smoothness", "Suavidad"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        Slider(
            value = s.glowSmoothness,
            onValueChange = { v -> SettingsStore.update { it.copy(glowSmoothness = v) } },
            valueRange = 0f..1f,
        )
        Row(Modifier.fillMaxWidth()) {
            Text(t("Very smooth", "Muy suave"), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
            Text(t("Reactive", "Reactivo"), style = MaterialTheme.typography.labelSmall)
        }
        Text(
            t("Anti-flicker protection always on (max. 3 strong changes per second). ", "Protección anti-parpadeo siempre activa (máx. 3 cambios fuertes por segundo). ") +
                t("If you turn on \"Remove animations\" in Android, the smoothest mode is used.", "Si activas \"Quitar animaciones\" en Android, se usa el modo más suave."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        Text(t("Colors", "Colores"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Tonos y Adaptativa se pueden juntar; Portada y Tema van solos
            val adaptive = s.animatedColorMode == "adaptive"
            val tonesOn = s.animatedColorMode == "tones" || (adaptive && s.adaptiveTones)
            SelectableChip(t("By tones 🎵", "Según tonos 🎵"), tonesOn) {
                SettingsStore.update {
                    when {
                        it.animatedColorMode == "adaptive" -> it.copy(adaptiveTones = !it.adaptiveTones)
                        else -> it.copy(animatedColorMode = "tones")
                    }
                }
            }
            SelectableChip(t("Cover color", "Color de portada"), s.animatedColorMode == "cover") {
                SettingsStore.update { it.copy(animatedColorMode = "cover", adaptiveTones = false) }
            }
            SelectableChip(t("Theme color", "Color del tema"), s.animatedColorMode == "theme") {
                SettingsStore.update { it.copy(animatedColorMode = "theme", adaptiveTones = false) }
            }
            SelectableChip(t("Adaptive ✨", "Adaptativa ✨"), adaptive) {
                SettingsStore.update {
                    when (it.animatedColorMode) {
                        // Quitar Adaptativa: si Tonos estaba junto, se queda Tonos
                        "adaptive" -> if (it.adaptiveTones) it.copy(animatedColorMode = "tones", adaptiveTones = false) else it
                        // Tonos + Adaptativa juntas
                        "tones" -> it.copy(animatedColorMode = "adaptive", adaptiveTones = true)
                        else -> it.copy(animatedColorMode = "adaptive", adaptiveTones = false)
                    }
                }
            }
        }
        Text(
            t("By tones and Adaptive can be combined: the cover background also reacts to the music", "Según tonos y Adaptativa se pueden combinar: el fondo de la portada también reacciona a la música"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (s.animatedColorMode == "adaptive" && s.adaptiveTones) AdaptiveTonesSettings()
        if (s.animatedColorMode == "adaptive") AdaptiveSettings()
        if (s.animatedColorMode == "tones") {
            Text(
                if (s.colorVividness == "sober") t("Bass = warm · mids = cover color · treble = cool", "Graves = cálido · medios = color de portada · agudos = frío")
                else t("Bass = warmer cover tone · mids = cover · treble = cooler tone", "Graves = tono más cálido de la portada · medios = portada · agudos = tono más frío"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SwitchRow(t("Light up the whole background", "Iluminar todo el fondo"), null, s.glowFill) { v -> SettingsStore.update { it.copy(glowFill = v) } }
        if (s.animatedColorMode == "adaptive") {
            SwitchRow(t("Halo around the cover", "Halo alrededor de la portada"), t("Also around the vinyl (doesn't spin with the record)", "También alrededor del vinilo (no gira con el disco)"), s.glowHalo) { v ->
                SettingsStore.update { it.copy(glowHalo = v) }
            }
        }
        SwitchRow(t("Light up the edges", "Iluminar los bordes"), null, s.glowEdges) { v -> SettingsStore.update { it.copy(glowEdges = v) } }
        Text(t("Intensity: ${(s.glowIntensity * 100).toInt()}%", "Intensidad: ${(s.glowIntensity * 100).toInt()}%"), style = MaterialTheme.typography.labelLarge)
        Slider(
            value = s.glowIntensity,
            onValueChange = { v -> SettingsStore.update { it.copy(glowIntensity = v) } },
            valueRange = 0.2f..1f,
        )
        SwitchRow(
            t("Only while charging", "Solo mientras carga"),
            t("Saves battery: the animated light only turns on while the phone is plugged in", "Ahorra batería: la luz animada se enciende solo con el teléfono conectado"),
            s.glowOnlyCharging,
        ) { v -> SettingsStore.update { it.copy(glowOnlyCharging = v) } }
    }
}

/** Opciones de la iluminación Adaptativa. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdaptiveSettings() {
    val s by SettingsStore.state.collectAsState()
    Text(
        t("Each side of the light takes the color of that side of the cover. It turns off when paused.", "Cada lado de la luz toma el color de ese lado de la portada. En pausa se apaga."),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(t("How the color is picked", "Cómo se toma el color"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
        SelectableChip(t("By zones", "Por zonas"), s.adaptiveSampling == "wedge") { SettingsStore.update { it.copy(adaptiveSampling = "wedge") } }
        SelectableChip(t("Palette", "Paleta"), s.adaptiveSampling == "palette") { SettingsStore.update { it.copy(adaptiveSampling = "palette") } }
    }
    Text(
        if (s.adaptiveSampling == "palette") t("Each side uses the closest main color of the cover: fewer, cleaner colors", "Cada lado usa el color principal de la portada más parecido: menos colores, más limpios")
        else t("Each side looks from the center out to its edge and takes the most present color (ignores white/black frames)", "Cada lado mira desde el centro hacia su orilla y toma el color con más presencia (ignora marcos blancos/negros)"),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (s.glowFill) {
        Text(t("Background (you can combine)", "Fondo (puedes combinar)"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("blur" to t("Blurred cover", "Portada difuminada"), "blobs" to t("Color blobs", "Manchas de color"), "edges" to t("Projected edges", "Bordes proyectados")).forEach { (id, label) ->
                SelectableChip(label, id in s.adaptiveFills) {
                    SettingsStore.update {
                        val next = if (id in it.adaptiveFills) it.adaptiveFills - id else it.adaptiveFills + id
                        it.copy(adaptiveFills = next.ifEmpty { setOf("blur") })
                    }
                }
            }
        }
    }
    if (s.glowEdges) {
        Text(t("Edge color", "Color de los bordes"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("zones" to t("By zones", "Por zonas"), "cover" to t("Cover color", "Color de portada"), "theme" to t("Theme color", "Color del tema"), "tones" to t("By tones 🎵", "Según tonos 🎵"))
                .forEach { (id, label) ->
                    SelectableChip(label, s.adaptiveEdgeColor == id) { SettingsStore.update { it.copy(adaptiveEdgeColor = id) } }
                }
        }
        Text(
            t("Only changes the light on the screen edges; the halo and background stay Adaptive", "Solo cambia la luz de las orillas de la pantalla; el halo y el fondo siguen siendo Adaptativos"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Text(t("Light style", "Estilo de luz"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
        SelectableChip(t("Soft", "Suave"), s.adaptiveLook == "soft") { SettingsStore.update { it.copy(adaptiveLook = "soft") } }
        SelectableChip(t("Neon LEDs", "LEDs neón"), s.adaptiveLook == "led") { SettingsStore.update { it.copy(adaptiveLook = "led") } }
    }
    Text(t("Zones per side: ${s.adaptiveZones}", "Zonas por lado: ${s.adaptiveZones}"), style = MaterialTheme.typography.labelLarge)
    Slider(
        value = s.adaptiveZones.toFloat(),
        onValueChange = { v -> SettingsStore.update { it.copy(adaptiveZones = v.roundToInt().coerceIn(3, 16)) } },
        valueRange = 3f..16f,
        steps = 12,
    )
    Text(t("Light size: ${(s.adaptiveSize * 100).roundToInt()}%", "Tamaño de la luz: ${(s.adaptiveSize * 100).roundToInt()}%"), style = MaterialTheme.typography.labelLarge)
    Slider(
        value = s.adaptiveSize,
        onValueChange = { v -> SettingsStore.update { it.copy(adaptiveSize = v) } },
        valueRange = 0f..1f,
    )
    if ("race" in s.glowStyles || "blobs" in s.adaptiveFills) {
        Text(t("Speed (race and blobs): ${(s.adaptiveSpeed * 100).roundToInt()}%", "Velocidad (carrera y manchas): ${(s.adaptiveSpeed * 100).roundToInt()}%"), style = MaterialTheme.typography.labelLarge)
        Slider(
            value = s.adaptiveSpeed,
            onValueChange = { v -> SettingsStore.update { it.copy(adaptiveSpeed = v) } },
            valueRange = 0f..1f,
        )
    }
}

/** Hi-Fi: ruta pura + bit-perfect por DAC USB + indicador de salida real. */
@Composable
fun HifiSettings() {
    val s by SettingsStore.state.collectAsState()
    val out by OutputInfo.state.collectAsState()
    SwitchRow(
        t("Hi-Fi mode", "Modo Hi-Fi"),
        t("No equalizer, crossfade or normalization. High-resolution output and bit-perfect with a USB DAC (Android 14+)", "Sin ecualizador, fundido ni normalización. Salida en alta resolución y bit-perfect con DAC USB (Android 14+)"),
        s.hifiMode,
    ) { v -> SettingsStore.update { it.copy(hifiMode = v) } }
    Text(
        t("Current output: ", "Salida actual: ") + out.label().ifEmpty { t("play something to see it", "reproduce algo para verla") },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
    )
    out.bitPerfect?.let {
        Text(
            (if (out.bitPerfectActive) "✓ " else "• ") + it,
            style = MaterialTheme.typography.bodySmall,
            color = if (out.bitPerfectActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Normalización de volumen con ReplayGain. */
@Composable
fun VolumeSettings() {
    val s by SettingsStore.state.collectAsState()
    SwitchRow(
        t("Normalize volume (ReplayGain)", "Normalizar volumen (ReplayGain)"),
        t("All songs play at a similar loudness. Uses the ReplayGain tags in your files", "Todas las canciones suenan parecido de fuerte. Usa las etiquetas ReplayGain de tus archivos"),
        s.normalization,
    ) { v -> SettingsStore.update { it.copy(normalization = v) } }
    if (s.normalization) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectableChip(t("Per song", "Por canción"), !s.normalizationAlbum) { SettingsStore.update { it.copy(normalizationAlbum = false) } }
            SelectableChip(t("Per album", "Por álbum"), s.normalizationAlbum) { SettingsStore.update { it.copy(normalizationAlbum = true) } }
        }
        Text(
            t("Songs without ReplayGain tags play unchanged.", "Las canciones sin etiquetas ReplayGain se reproducen sin cambios."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Modo coche: elegir los Bluetooth del auto. */
@Composable
fun CarSettings() {
    val s by SettingsStore.state.collectAsState()
    val context = LocalContext.current
    var picking by remember { mutableStateOf(false) }
    Text(
        t("When your car's Bluetooth connects, Stellar switches to car mode (giant buttons and screen always on).", "Al conectar el Bluetooth de tu coche, Stellar entra en modo coche (botones gigantes y pantalla siempre encendida)."),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    s.carDevices.forEach { name ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🚗 $name", modifier = Modifier.weight(1f))
            IconButton(onClick = { SettingsStore.update { it.copy(carDevices = it.carDevices - name) } }) {
                Icon(Icons.Rounded.Close, t("Remove", "Quitar"))
            }
        }
    }
    OutlinedButton(onClick = { picking = true }, modifier = Modifier.padding(top = 6.dp)) {
        Text(t("Add the Bluetooth connected now", "Agregar el Bluetooth conectado ahora"))
    }
    if (picking) {
        val connected = remember {
            context.getSystemService(AudioManager::class.java)
                .getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .filter { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
                .mapNotNull { it.productName?.toString()?.takeIf { n -> n.isNotBlank() } }
                .distinct()
        }
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text(t("Bluetooth connected", "Bluetooth conectado")) },
            text = {
                if (connected.isEmpty()) {
                    Text(t("Connect your phone to your car's Bluetooth and try again.", "Conecta el teléfono al Bluetooth de tu coche y vuelve a intentarlo."))
                } else {
                    Column {
                        connected.forEach { name ->
                            Text(
                                name,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        SettingsStore.update { it.copy(carDevices = it.carDevices + name) }
                                        picking = false
                                    }
                                    .padding(vertical = 12.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picking = false }) { Text(t("Close", "Cerrar")) } },
        )
    }
}

@Composable
fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/**
 * Elegir qué carpetas usa Stellar. Desmarcar una carpeta oculta su música
 * y la de todas sus subcarpetas.
 */
@Composable
fun FolderPickerDialog(onDismiss: () -> Unit) {
    val s by SettingsStore.state.collectAsState()
    val scope = rememberCoroutineScope()
    val music = remember { MusicRepository.allMusicFolders() }

    // Árbol: carpetas con música + sus carpetas padre (desde la raíz común)
    val rows = remember(music) {
        val counts = HashMap<String, Int>()
        val all = sortedSetOf<String>()
        val root = commonRoot(music.map { it.first })
        for ((dir, n) in music) {
            var d = dir
            while (d.length >= root.length && d.isNotEmpty()) {
                all += d
                counts[d] = (counts[d] ?: 0) + n
                if (d == root) break
                d = d.substringBeforeLast('/', "")
            }
        }
        all.toList().sortedBy { it.lowercase() }.map { path ->
            val depth = path.removePrefix(root).count { it == '/' }
            Triple(path, depth, counts[path] ?: 0)
        }
    }

    fun isExcluded(path: String) = path in s.excludedFolders
    fun ancestorExcluded(path: String) = s.excludedFolders.any { ex -> path != ex && path.startsWith("$ex/") }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .systemBarsPadding()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, t("Close", "Cerrar")) }
                Column(Modifier.weight(1f)) {
                    Text(t("Music folders", "Carpetas de música"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        t("Uncheck the ones you don't want (WhatsApp, recordings…)", "Desmarca las que no quieras (WhatsApp, grabaciones…)"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            LazyColumn(Modifier.weight(1f)) {
                items(rows, key = { it.first }) { (path, depth, count) ->
                    val blocked = ancestorExcluded(path)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !blocked) {
                                SettingsStore.update {
                                    val ex = it.excludedFolders.toMutableSet()
                                    if (!ex.add(path)) ex.remove(path)
                                    // Quitar exclusiones de subcarpetas que ya quedan cubiertas
                                    it.copy(excludedFolders = ex.filterNot { e -> e != path && e.startsWith("$path/") && path in ex }.toSet())
                                }
                                scope.launch { MusicRepository.applyFolderFilter() }
                            }
                            .padding(start = (12 + depth * 18).dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = !isExcluded(path) && !blocked, onCheckedChange = null, enabled = !blocked)
                        Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(folderDisplayName(path), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                t("$count songs", "$count canciones"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun commonRoot(paths: List<String>): String {
    if (paths.isEmpty()) return ""
    val parts = paths.map { it.split('/') }
    var n = parts.first().size
    for (p in parts) {
        var i = 0
        while (i < n && i < p.size && p[i] == parts.first()[i]) i++
        n = i
    }
    return parts.first().take(n).joinToString("/")
}

/** Adaptativa + Tonos: cómo se juntan en el fondo y con qué fuerza. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdaptiveTonesSettings() {
    val s by SettingsStore.state.collectAsState()
    Text(t("Adaptive + tones (background)", "Adaptativa + tonos (fondo)"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(vertical = 6.dp),
    ) {
        listOf("freq" to t("Zones by frequency", "Zonas por frecuencia"), "mix" to t("Mix colors", "Mezclar colores"), "hue" to t("Tones shift the hue", "Tonos cambian el matiz")).forEach { (id, label) ->
            SelectableChip(label, s.adaptiveTonesMode == id) { SettingsStore.update { it.copy(adaptiveTonesMode = id) } }
        }
    }
    Text(
        when (s.adaptiveTonesMode) {
            "mix" -> t("The cover's colors blend with the tone colors: warm bass, cool treble", "Los colores de la portada se mezclan con los de los tonos: graves cálidos, agudos fríos")
            "hue" -> t("The cover's colors turn warmer with bass and cooler with treble", "Los colores de la portada se vuelven más cálidos con los graves y más fríos con los agudos")
            else -> t("Cover colors; the top glows with treble, the middle with mids and the bottom with bass", "Colores de la portada; arriba brilla con los agudos, en medio con los medios y abajo con los graves")
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(t("How closely it follows the music: ${(s.adaptiveTonesMix * 100).roundToInt()}%", "Qué tanto sigue a la música: ${(s.adaptiveTonesMix * 100).roundToInt()}%"), style = MaterialTheme.typography.labelLarge)
    Slider(
        value = s.adaptiveTonesMix,
        onValueChange = { v -> SettingsStore.update { it.copy(adaptiveTonesMix = v) } },
        valueRange = 0.1f..1f,
    )
    Text(
        t("Higher: the color follows whichever band stands out at that moment, even if the song is even. ", "Más alto: el color sigue a la banda que destaca en ese momento, aunque la canción sea pareja. ") +
            t("With \"Soft pulse on beats\" the color changes with the rhythm.", "Con \"Pulso suave en golpes\" el color cambia al ritmo."),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (s.adaptiveTonesMode == "hue" || s.adaptiveTonesMode == "mix") {
        Text(
            t("How vivid: ${(s.adaptiveTonesVivid * 100).roundToInt()}%", "Qué tan vivo: ${(s.adaptiveTonesVivid * 100).roundToInt()}%"),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = 8.dp),
        )
        Slider(
            value = s.adaptiveTonesVivid,
            onValueChange = { v -> SettingsStore.update { it.copy(adaptiveTonesVivid = v) } },
            valueRange = 0f..1f,
        )
        Text(
            t("0% almost gray · 50% normal · 100% very vivid. Brightness is limited so text stays readable.", "0 % casi gris · 50 % normal · 100 % muy vivo. El brillo se limita para que el texto se lea."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val spanLabel = if (s.adaptiveTonesMode == "hue") t("How far it shifts", "Cuánto gira") else t("How much it blends", "Cuánto se mezcla")
        Text(
            "$spanLabel: ${(s.adaptiveTonesSpan * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = 8.dp),
        )
        Slider(
            value = s.adaptiveTonesSpan,
            onValueChange = { v -> SettingsStore.update { it.copy(adaptiveTonesSpan = v) } },
            valueRange = 0f..1f,
        )
        Text(
            if (s.adaptiveTonesMode == "hue") {
                t("Low: a touch warmer or cooler. High: colors very different from the cover.", "Poco: un toque más cálido o más frío. Mucho: colores muy distintos a la portada.")
            } else {
                t("Low: an orange/blue veil. High: the tone color covers almost the whole cover.", "Poco: un velo naranja/azul. Mucho: el color de los tonos cubre casi toda la portada.")
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
