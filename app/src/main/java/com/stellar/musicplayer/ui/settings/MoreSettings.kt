package com.stellar.musicplayer.ui.settings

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
    Text("Estilo de portada", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
        SelectableChip("Cuadrada", s.coverStyle == "square") { SettingsStore.update { it.copy(coverStyle = "square") } }
        SelectableChip("Vinilo girando", s.coverStyle == "vinyl") { SettingsStore.update { it.copy(coverStyle = "vinyl") } }
    }
    Text("Color de la portada", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
        SelectableChip("Más vivo", s.coverColorMode == "vivid") { SettingsStore.update { it.copy(coverColorMode = "vivid") } }
        SelectableChip("Más presente", s.coverColorMode == "dominant") { SettingsStore.update { it.copy(coverColorMode = "dominant") } }
        SelectableChip("Más suave", s.coverColorMode == "soft") { SettingsStore.update { it.copy(coverColorMode = "soft") } }
    }
    Text(
        when (s.coverColorMode) {
            "dominant" -> "El color que ocupa más espacio en la portada"
            "soft" -> "Tonos apagados y elegantes de la portada"
            else -> "El color más llamativo de la portada"
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    SwitchRow(
        "Detectar portadas oscuras y metálicas",
        "Las portadas negras usan su negro real y las plateadas o doradas un fondo de metal; " +
            "el color de su título o logo va a la luz",
        s.detectNeutralCovers,
    ) { v -> SettingsStore.update { it.copy(detectNeutralCovers = v) } }
    Text("Intensidad del color", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
        SelectableChip("Sobrio", s.colorVividness == "sober") { SettingsStore.update { it.copy(colorVividness = "sober") } }
        SelectableChip("Vivo", s.colorVividness == "vivid") { SettingsStore.update { it.copy(colorVividness = "vivid") } }
        SelectableChip("Neón", s.colorVividness == "neon") { SettingsStore.update { it.copy(colorVividness = "neon") } }
    }
    Text(
        when (s.colorVividness) {
            "sober" -> "Tonos oscuros y discretos, como el Walkman original"
            "neon" -> "Saturación al máximo y luz más intensa; el texto se sigue leyendo"
            else -> "Fondo y luz con colores más fuertes, sin perder el estilo Walkman"
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(8.dp))
    SwitchRow(
        "Fondo animado con la música",
        "El fondo pulsa con el beat y el volumen (Inicio, reproductor y mini reproductor)",
        s.animatedBg,
    ) { v -> SettingsStore.update { it.copy(animatedBg = v) } }
    if (s.animatedBg) {
        if (s.hifiMode) {
            Text(
                "En modo Hi-Fi el fondo animado se pausa para no tocar el audio.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Text("Estilo de animación (puedes combinar)", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
        val styleOptions = buildList {
            add("breath" to "Respiración"); add("beat" to "Pulso suave en golpes"); add("wave" to "Ola de color")
            add("still" to "Fijo")
            if (s.animatedColorMode == "adaptive") add("race" to "Carrera")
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
                s.glowStyles.size > 1 -> "Combinados: se mezclan de forma suave"
                "beat" in s.glowStyles -> "Se enciende un poco con los golpes de bajo y se apaga despacio"
                "wave" in s.glowStyles -> "El brillo casi no cambia; el color fluye lento con los tonos"
                "still" in s.glowStyles -> "Brillo fijo, sin moverse con la música"
                "race" in s.glowStyles -> "Los colores de la portada recorren el borde, como LEDs en modo carrera"
                else -> "Sube y baja despacio con el volumen, como respirando"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text("Suavidad", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        Slider(
            value = s.glowSmoothness,
            onValueChange = { v -> SettingsStore.update { it.copy(glowSmoothness = v) } },
            valueRange = 0f..1f,
        )
        Row(Modifier.fillMaxWidth()) {
            Text("Muy suave", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
            Text("Reactivo", style = MaterialTheme.typography.labelSmall)
        }
        Text(
            "Protección anti-parpadeo siempre activa (máx. 3 cambios fuertes por segundo). " +
                "Si activas \"Quitar animaciones\" en Android, se usa el modo más suave.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        Text("Colores", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Tonos y Adaptativa se pueden juntar; Portada y Tema van solos
            val adaptive = s.animatedColorMode == "adaptive"
            val tonesOn = s.animatedColorMode == "tones" || (adaptive && s.adaptiveTones)
            SelectableChip("Según tonos 🎵", tonesOn) {
                SettingsStore.update {
                    when {
                        it.animatedColorMode == "adaptive" -> it.copy(adaptiveTones = !it.adaptiveTones)
                        else -> it.copy(animatedColorMode = "tones")
                    }
                }
            }
            SelectableChip("Color de portada", s.animatedColorMode == "cover") {
                SettingsStore.update { it.copy(animatedColorMode = "cover", adaptiveTones = false) }
            }
            SelectableChip("Color del tema", s.animatedColorMode == "theme") {
                SettingsStore.update { it.copy(animatedColorMode = "theme", adaptiveTones = false) }
            }
            SelectableChip("Adaptativa ✨", adaptive) {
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
            "Según tonos y Adaptativa se pueden combinar: el fondo de la portada también reacciona a la música",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (s.animatedColorMode == "adaptive" && s.adaptiveTones) AdaptiveTonesSettings()
        if (s.animatedColorMode == "adaptive") AdaptiveSettings()
        if (s.animatedColorMode == "tones") {
            Text(
                if (s.colorVividness == "sober") "Graves = cálido · medios = color de portada · agudos = frío"
                else "Graves = tono más cálido de la portada · medios = portada · agudos = tono más frío",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SwitchRow("Iluminar todo el fondo", null, s.glowFill) { v -> SettingsStore.update { it.copy(glowFill = v) } }
        if (s.animatedColorMode == "adaptive") {
            SwitchRow("Halo alrededor de la portada", "También alrededor del vinilo (no gira con el disco)", s.glowHalo) { v ->
                SettingsStore.update { it.copy(glowHalo = v) }
            }
        }
        SwitchRow("Iluminar los bordes", null, s.glowEdges) { v -> SettingsStore.update { it.copy(glowEdges = v) } }
        Text("Intensidad: ${(s.glowIntensity * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
        Slider(
            value = s.glowIntensity,
            onValueChange = { v -> SettingsStore.update { it.copy(glowIntensity = v) } },
            valueRange = 0.2f..1f,
        )
        SwitchRow(
            "Solo mientras carga",
            "Ahorra batería: la luz animada se enciende solo con el teléfono conectado",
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
        "Cada lado de la luz toma el color de ese lado de la portada. En pausa se apaga.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text("Cómo se toma el color", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
        SelectableChip("Por zonas", s.adaptiveSampling == "wedge") { SettingsStore.update { it.copy(adaptiveSampling = "wedge") } }
        SelectableChip("Paleta", s.adaptiveSampling == "palette") { SettingsStore.update { it.copy(adaptiveSampling = "palette") } }
    }
    Text(
        if (s.adaptiveSampling == "palette") "Cada lado usa el color principal de la portada más parecido: menos colores, más limpios"
        else "Cada lado mira desde el centro hacia su orilla y toma el color con más presencia (ignora marcos blancos/negros)",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (s.glowFill) {
        Text("Fondo (puedes combinar)", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("blur" to "Portada difuminada", "blobs" to "Manchas de color", "edges" to "Bordes proyectados").forEach { (id, label) ->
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
        Text("Color de los bordes", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("zones" to "Por zonas", "cover" to "Color de portada", "theme" to "Color del tema", "tones" to "Según tonos 🎵")
                .forEach { (id, label) ->
                    SelectableChip(label, s.adaptiveEdgeColor == id) { SettingsStore.update { it.copy(adaptiveEdgeColor = id) } }
                }
        }
        Text(
            "Solo cambia la luz de las orillas de la pantalla; el halo y el fondo siguen siendo Adaptativos",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Text("Estilo de luz", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
        SelectableChip("Suave", s.adaptiveLook == "soft") { SettingsStore.update { it.copy(adaptiveLook = "soft") } }
        SelectableChip("LEDs neón", s.adaptiveLook == "led") { SettingsStore.update { it.copy(adaptiveLook = "led") } }
    }
    Text("Zonas por lado: ${s.adaptiveZones}", style = MaterialTheme.typography.labelLarge)
    Slider(
        value = s.adaptiveZones.toFloat(),
        onValueChange = { v -> SettingsStore.update { it.copy(adaptiveZones = v.roundToInt().coerceIn(3, 16)) } },
        valueRange = 3f..16f,
        steps = 12,
    )
    Text("Tamaño de la luz: ${(s.adaptiveSize * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
    Slider(
        value = s.adaptiveSize,
        onValueChange = { v -> SettingsStore.update { it.copy(adaptiveSize = v) } },
        valueRange = 0f..1f,
    )
    if ("race" in s.glowStyles || "blobs" in s.adaptiveFills) {
        Text("Velocidad (carrera y manchas): ${(s.adaptiveSpeed * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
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
        "Modo Hi-Fi",
        "Sin ecualizador, fundido ni normalización. Salida en alta resolución y bit-perfect con DAC USB (Android 14+)",
        s.hifiMode,
    ) { v -> SettingsStore.update { it.copy(hifiMode = v) } }
    Text(
        "Salida actual: ${out.label().ifEmpty { "reproduce algo para verla" }}",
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
        "Normalizar volumen (ReplayGain)",
        "Todas las canciones suenan parecido de fuerte. Usa las etiquetas ReplayGain de tus archivos",
        s.normalization,
    ) { v -> SettingsStore.update { it.copy(normalization = v) } }
    if (s.normalization) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectableChip("Por canción", !s.normalizationAlbum) { SettingsStore.update { it.copy(normalizationAlbum = false) } }
            SelectableChip("Por álbum", s.normalizationAlbum) { SettingsStore.update { it.copy(normalizationAlbum = true) } }
        }
        Text(
            "Las canciones sin etiquetas ReplayGain se reproducen sin cambios.",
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
        "Al conectar el Bluetooth de tu coche, Stellar entra en modo coche (botones gigantes y pantalla siempre encendida).",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    s.carDevices.forEach { name ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🚗 $name", modifier = Modifier.weight(1f))
            IconButton(onClick = { SettingsStore.update { it.copy(carDevices = it.carDevices - name) } }) {
                Icon(Icons.Rounded.Close, "Quitar")
            }
        }
    }
    OutlinedButton(onClick = { picking = true }, modifier = Modifier.padding(top = 6.dp)) {
        Text("Agregar el Bluetooth conectado ahora")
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
            title = { Text("Bluetooth conectado") },
            text = {
                if (connected.isEmpty()) {
                    Text("Conecta el teléfono al Bluetooth de tu coche y vuelve a intentarlo.")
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
            confirmButton = { TextButton(onClick = { picking = false }) { Text("Cerrar") } },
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
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Cerrar") }
                Column(Modifier.weight(1f)) {
                    Text("Carpetas de música", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "Desmarca las que no quieras (WhatsApp, grabaciones…)",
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
                                "$count canciones",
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
    Text("Adaptativa + tonos (fondo)", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(vertical = 6.dp),
    ) {
        listOf("freq" to "Zonas por frecuencia", "mix" to "Mezclar colores", "hue" to "Tonos cambian el matiz").forEach { (id, label) ->
            SelectableChip(label, s.adaptiveTonesMode == id) { SettingsStore.update { it.copy(adaptiveTonesMode = id) } }
        }
    }
    Text(
        when (s.adaptiveTonesMode) {
            "mix" -> "Los colores de la portada se mezclan con los de los tonos: graves cálidos, agudos fríos"
            "hue" -> "Los colores de la portada se vuelven más cálidos con los graves y más fríos con los agudos"
            else -> "Colores de la portada; arriba brilla con los agudos, en medio con los medios y abajo con los graves"
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text("Qué tanto sigue a la música: ${(s.adaptiveTonesMix * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
    Slider(
        value = s.adaptiveTonesMix,
        onValueChange = { v -> SettingsStore.update { it.copy(adaptiveTonesMix = v) } },
        valueRange = 0.1f..1f,
    )
    Text(
        "Más alto: el color sigue a la banda que destaca en ese momento, aunque la canción sea pareja. " +
            "Con \"Pulso suave en golpes\" el color cambia al ritmo.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (s.adaptiveTonesMode == "hue" || s.adaptiveTonesMode == "mix") {
        Text(
            "Qué tan vivo: ${(s.adaptiveTonesVivid * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = 8.dp),
        )
        Slider(
            value = s.adaptiveTonesVivid,
            onValueChange = { v -> SettingsStore.update { it.copy(adaptiveTonesVivid = v) } },
            valueRange = 0f..1f,
        )
        Text(
            "0 % casi gris · 50 % normal · 100 % muy vivo. El brillo se limita para que el texto se lea.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val spanLabel = if (s.adaptiveTonesMode == "hue") "Cuánto gira" else "Cuánto se mezcla"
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
                "Poco: un toque más cálido o más frío. Mucho: colores muy distintos a la portada."
            } else {
                "Poco: un velo naranja/azul. Mucho: el color de los tonos cubre casi toda la portada."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
