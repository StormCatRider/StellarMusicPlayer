package com.stellar.musicplayer.ui.settings

import com.stellar.musicplayer.data.t
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.stellar.musicplayer.ui.theme.StellarPalette
import com.stellar.musicplayer.ui.theme.contentColorFor

private fun Color.toLongArgb(): Long = toArgb().toLong() and 0xFFFFFFFFL
private fun Long.hex(): String = "#%06X".format(this and 0xFFFFFF)

/** Editor de temas: elige nombre, modo claro/oscuro y 7 colores. */
@Composable
fun ThemeEditorDialog(
    initial: StellarPalette,
    onDismiss: () -> Unit,
    onSave: (StellarPalette) -> Unit,
) {
    var p by remember { mutableStateOf(initial) }
    var picking by remember { mutableStateOf<String?>(null) }

    val roles: List<Triple<String, Long, (Long) -> StellarPalette>> = listOf(
        Triple(t("Background", "Fondo"), p.background) { v: Long -> p.copy(background = v) },
        Triple(t("Surface", "Superficie"), p.surface) { v: Long -> p.copy(surface = v) },
        Triple(t("Cards", "Tarjetas"), p.surfaceVariant) { v: Long -> p.copy(surfaceVariant = v) },
        Triple(t("Main accent", "Acento principal"), p.primary) { v: Long -> p.copy(primary = v) },
        Triple(t("Secondary accent", "Acento secundario"), p.secondary) { v: Long -> p.copy(secondary = v) },
        Triple(t("Text", "Texto"), p.onBackground) { v: Long -> p.copy(onBackground = v) },
        Triple(t("Secondary text", "Texto secundario"), p.onSurfaceVariant) { v: Long -> p.copy(onSurfaceVariant = v) },
    )

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .systemBarsPadding()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, t("Close", "Cerrar")) }
                Text(t("Theme editor", "Editor de tema"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(enabled = p.name.isNotBlank(), onClick = { onSave(p.copy(isCustom = true)) }) { Text(t("Save", "Guardar")) }
            }
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                ThemePreview(p)
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = p.name,
                    onValueChange = { p = p.copy(name = it.take(24)) },
                    label = { Text(t("Theme name", "Nombre del tema")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(t("Dark theme (light status bar icons)", "Tema oscuro (iconos claros en la barra de estado)"), modifier = Modifier.weight(1f))
                    Switch(checked = p.isDark, onCheckedChange = { p = p.copy(isDark = it) })
                }
                roles.forEach { (label, value, _) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { picking = label }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(value))
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        )
                        Text(label, modifier = Modifier
                            .padding(start = 14.dp)
                            .weight(1f))
                        Text(value.hex(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    picking?.let { label ->
        val role = roles.first { it.first == label }
        ColorPickerDialog(
            title = label,
            initial = Color(role.second),
            onDismiss = { picking = null },
            onPick = { c ->
                p = role.third(c.toLongArgb())
                picking = null
            },
        )
    }
}

/** Mini maqueta del reproductor con los colores elegidos. */
@Composable
private fun ThemePreview(p: StellarPalette) {
    val primary = Color(p.primary)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(Color(p.surface), Color(p.background))))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(110.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.linearGradient(listOf(primary.copy(alpha = 0.7f), Color(p.surfaceVariant)))),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.MusicNote, null, tint = Color(p.onBackground), modifier = Modifier.size(40.dp)) }
        Spacer(Modifier.height(10.dp))
        Text(t("Song title", "Nombre de la canción"), color = Color(p.onBackground), fontWeight = FontWeight.Bold)
        Text(t("Artist · Album", "Artista · Álbum"), color = Color(p.onSurfaceVariant), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(p.surfaceVariant))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(0.4f)
                    .height(4.dp)
                    .background(primary)
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(Color(p.secondary)))
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(primary),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.PlayArrow, null, tint = contentColorFor(primary)) }
            Box(Modifier.size(12.dp).clip(CircleShape).background(Color(p.secondary)))
        }
    }
}

/** Selector de color HSV con campo hexadecimal. */
@Composable
private fun ColorPickerDialog(
    title: String,
    initial: Color,
    onDismiss: () -> Unit,
    onPick: (Color) -> Unit,
) {
    val hsvInit = remember {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toArgb(), it) }
    }
    var h by remember { mutableFloatStateOf(hsvInit[0]) }
    var s by remember { mutableFloatStateOf(hsvInit[1]) }
    var v by remember { mutableFloatStateOf(hsvInit[2]) }
    val color = Color.hsv(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
    var hexText by remember { mutableStateOf(color.toLongArgb().hex()) }

    fun syncHex(c: Color) { hexText = c.toLongArgb().hex() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(color)
                )
                Spacer(Modifier.height(8.dp))
                // Barra de tonos de referencia
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(
                            Brush.horizontalGradient(
                                (0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) }
                            )
                        )
                )
                Text(t("Hue", "Tono"), style = MaterialTheme.typography.labelMedium)
                Slider(value = h, onValueChange = { h = it; syncHex(Color.hsv(it, s, v)) }, valueRange = 0f..360f)
                Text(t("Saturation", "Saturación"), style = MaterialTheme.typography.labelMedium)
                Slider(value = s, onValueChange = { s = it; syncHex(Color.hsv(h, it, v)) }, valueRange = 0f..1f)
                Text(t("Brightness", "Brillo"), style = MaterialTheme.typography.labelMedium)
                Slider(value = v, onValueChange = { v = it; syncHex(Color.hsv(h, s, it)) }, valueRange = 0f..1f)
                OutlinedTextField(
                    value = hexText,
                    onValueChange = { t ->
                        hexText = t
                        val clean = t.trim().removePrefix("#")
                        if (clean.length == 6) {
                            clean.toLongOrNull(16)?.let { rgb ->
                                val arr = FloatArray(3)
                                android.graphics.Color.colorToHSV((0xFF000000 or rgb).toInt(), arr)
                                h = arr[0]; s = arr[1]; v = arr[2]
                            }
                        }
                    },
                    label = { Text("Hex (#RRGGBB)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.width(1.dp))
            }
        },
        confirmButton = { Button(onClick = { onPick(color) }) { Text(t("Use color", "Usar color")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Cancel", "Cancelar")) } },
    )
}
