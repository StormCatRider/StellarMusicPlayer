package com.stellar.musicplayer.ui.sound

import com.stellar.musicplayer.data.t
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.data.UserEqPreset
import com.stellar.musicplayer.data.formatDuration
import com.stellar.musicplayer.playback.AudioEffects
import com.stellar.musicplayer.playback.SleepTimer
import com.stellar.musicplayer.ui.PlayerViewModel
import com.stellar.musicplayer.ui.components.MiniPlayer
import com.stellar.musicplayer.ui.components.ScreenHeader
import com.stellar.musicplayer.ui.components.SelectableChip
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Ajustes de sonido (se abre deslizando hacia abajo). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SoundScreen(vm: PlayerViewModel, onBack: () -> Unit, onOpenPlayer: () -> Unit = onBack) {
    val settings by SettingsStore.state.collectAsState()
    val info by AudioEffects.info.collectAsState()
    var savePresetDialog by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        ScreenHeader(
            title = t("Sound", "Sonido"),
            subtitle = t("Equalizer, transitions and timer", "Ecualizador, transiciones y temporizador"),
            backIcon = Icons.Rounded.KeyboardArrowUp,
            onBack = onBack,
        )

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
        ) {
            // ---------- Ecualizador ----------
            Section(t("Equalizer", "Ecualizador")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Turn on equalizer", "Activar ecualizador"), modifier = Modifier.weight(1f))
                    Switch(
                        checked = settings.eqEnabled,
                        onCheckedChange = { on ->
                            SettingsStore.update {
                                val bands = if (it.eqBands.isEmpty()) AudioEffects.levelsForCurve { 0.0 } else it.eqBands
                                it.copy(eqEnabled = on, eqBands = bands)
                            }
                        },
                        enabled = info != null,
                    )
                }
                val eq = info
                if (eq == null) {
                    Text(
                        t("This device doesn't allow an equalizer on the audio session. Play a song and try again.", "Este dispositivo no permite ecualizador sobre la sesión de audio. Reproduce una canción y vuelve a intentarlo."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Spacer(Modifier.height(8.dp))
                    Text("Presets", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(vertical = 8.dp),
                    ) {
                        AudioEffects.stellarCurves.forEach { (name, curve) ->
                            SelectableChip(name, settings.eqPresetLabel == name) {
                                val levels = AudioEffects.levelsForCurve(curve)
                                SettingsStore.update { it.copy(eqEnabled = true, eqPresetLabel = name, eqBands = levels) }
                            }
                        }
                        eq.devicePresets.forEachIndexed { i, name ->
                            val label = "$name ★"
                            SelectableChip(label, settings.eqPresetLabel == label) {
                                val levels = AudioEffects.levelsForDevicePreset(i)
                                SettingsStore.update { it.copy(eqEnabled = true, eqPresetLabel = label, eqBands = levels) }
                            }
                        }
                        settings.eqUserPresets.forEach { p ->
                            SelectableChip("♪ ${p.name}", settings.eqPresetLabel == "♪ ${p.name}") {
                                SettingsStore.update {
                                    it.copy(eqEnabled = true, eqPresetLabel = "♪ ${p.name}", eqBands = p.levels)
                                }
                            }
                        }
                    }
                    Text(
                        t("★ = manufacturer presets   ♪ = your presets", "★ = presets del fabricante   ♪ = tus presets"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    // Bandas verticales estilo ecualizador gráfico
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        eq.centerHz.forEachIndexed { i, hz ->
                            val level = settings.eqBands.getOrElse(i) { 0 }
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                Text(
                                    "%+.1f".format(level / 100f),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                VerticalSlider(
                                    value = level.toFloat(),
                                    range = eq.minLevel.toFloat()..eq.maxLevel.toFloat(),
                                    enabled = settings.eqEnabled,
                                    onChange = { v ->
                                        SettingsStore.update {
                                            val bands = it.eqBands.toMutableList()
                                            while (bands.size < eq.centerHz.size) bands += 0
                                            bands[i] = (v / 50).roundToInt() * 50 // pasos de 0.5 dB
                                            it.copy(eqBands = bands, eqPresetLabel = t("Custom", "Personalizado"))
                                        }
                                    },
                                )
                                Text(
                                    if (hz >= 1000) "${hz / 1000}k" else "$hz",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { savePresetDialog = true }, enabled = settings.eqEnabled) {
                            Text(t("Save as preset", "Guardar como preset"))
                        }
                    }

                    if (eq.bassSupported) {
                        Text(t("Bass boost: ${settings.bassBoost / 10}%", "Refuerzo de graves: ${settings.bassBoost / 10}%"), style = MaterialTheme.typography.labelLarge)
                        Slider(
                            value = settings.bassBoost.toFloat(),
                            onValueChange = { v -> SettingsStore.update { it.copy(bassBoost = v.roundToInt()) } },
                            valueRange = 0f..1000f,
                            enabled = settings.eqEnabled,
                        )
                    }
                }
            }

            // ---------- Transiciones ----------
            Section(t("Transition between songs", "Transición entre canciones")) {
                val seconds = settings.crossfadeMs / 1000
                Text(
                    if (seconds == 0) t("Gapless: no gaps or fade", "Gapless: sin pausas ni fundido") else t("$seconds s crossfade", "Fundido de $seconds s"),
                    fontWeight = FontWeight.Medium,
                )
                Slider(
                    value = seconds.toFloat(),
                    onValueChange = { v -> SettingsStore.update { it.copy(crossfadeMs = v.roundToInt() * 1000) } },
                    valueRange = 0f..12f,
                    steps = 11,
                )
                Text(
                    t("At 0, songs run together with no silence (great for live albums or mixes). ", "En 0 las canciones se encadenan sin silencio (ideal para álbumes en vivo o mezclas). ") +
                        t("With crossfade, the volume fades out at the end of each song and fades in on the next.", "Con fundido, el volumen baja al final de cada canción y sube al inicio de la siguiente."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // ---------- Temporizador ----------
            Section(t("Sleep timer", "Temporizador para dormir")) {
                val endAt by SleepTimer.endAt.collectAsState()
                val minutes by SleepTimer.minutes.collectAsState()
                var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
                LaunchedEffect(endAt) {
                    while (endAt != null) {
                        now = System.currentTimeMillis()
                        delay(1000)
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SelectableChip(t("Off", "Apagado"), endAt == null) { SleepTimer.cancel() }
                    listOf(15, 30, 45, 60, 90, 120).forEach { m ->
                        SelectableChip("$m min", endAt != null && minutes == m) { SleepTimer.start(m) }
                    }
                }
                endAt?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        t("Music will pause in ${formatDuration((it - now).coerceAtLeast(0))}", "La música se pausará en ${formatDuration((it - now).coerceAtLeast(0))}"),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        MiniPlayer(vm, onOpen = onOpenPlayer)
    }

    if (savePresetDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { savePresetDialog = false },
            title = { Text(t("Save preset", "Guardar preset")) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(t("Name", "Nombre")) }) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    val n = name.trim()
                    SettingsStore.update {
                        it.copy(
                            eqUserPresets = it.eqUserPresets.filterNot { p -> p.name == n } + UserEqPreset(n, it.eqBands),
                            eqPresetLabel = "♪ $n",
                        )
                    }
                    savePresetDialog = false
                }) { Text(t("Save", "Guardar")) }
            },
            dismissButton = { TextButton(onClick = { savePresetDialog = false }) { Text(t("Cancel", "Cancelar")) } },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

/** Slider girado 270° para las bandas del ecualizador. */
@Composable
private fun VerticalSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onChange: (Float) -> Unit,
) {
    Box(
        Modifier
            .height(180.dp)
            .width(44.dp),
        contentAlignment = Alignment.Center,
    ) {
        Slider(
            value = value.coerceIn(range),
            onValueChange = onChange,
            valueRange = range,
            enabled = enabled,
            modifier = Modifier
                .graphicsLayer {
                    rotationZ = 270f
                    transformOrigin = TransformOrigin(0f, 0f)
                }
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(
                        Constraints(
                            minWidth = constraints.minHeight,
                            maxWidth = constraints.maxHeight,
                            minHeight = constraints.minWidth,
                            maxHeight = constraints.maxWidth,
                        )
                    )
                    layout(placeable.height, placeable.width) {
                        placeable.place(-placeable.width, 0)
                    }
                },
        )
    }
}

