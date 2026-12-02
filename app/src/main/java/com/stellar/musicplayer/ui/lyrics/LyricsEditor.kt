package com.stellar.musicplayer.ui.lyrics

import com.stellar.musicplayer.data.t
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.stellar.musicplayer.data.LrcParser
import com.stellar.musicplayer.data.LyricsLoader
import com.stellar.musicplayer.data.LyricsWriter
import com.stellar.musicplayer.data.Song
import com.stellar.musicplayer.ui.PlayerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * Agregar o editar la letra de una canción:
 * 1) escribir o pegar · 2) importar un .lrc · 3) sincronizar tocando mientras suena.
 * Se guarda como .lrc junto al archivo de audio.
 */
@Composable
fun LyricsEditorDialog(
    song: Song,
    vm: PlayerViewModel,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player by vm.state.collectAsState()
    var tab by remember { mutableIntStateOf(0) }
    var text by remember { mutableStateOf("") }
    val times = remember { mutableStateListOf<Long?>() }
    var cursor by remember { mutableIntStateOf(0) }
    var loaded by remember { mutableStateOf(false) }

    // Cargar la letra existente (si hay)
    LaunchedEffect(song.id) {
        val existing = LyricsLoader.load(song)
        if (existing != null) {
            text = existing.lines.joinToString("\n") { it.text }
            times.clear()
            times.addAll(existing.lines.map { if (existing.synced) it.timeMs else null })
        }
        loaded = true
    }

    val lines = remember(text) { text.lines().map { it.trim() }.filter { it.isNotEmpty() } }
    // Ajustar tiempos al número de líneas
    LaunchedEffect(lines.size, loaded) {
        while (times.size < lines.size) times.add(null)
        while (times.size > lines.size) times.removeAt(times.lastIndex)
        cursor = cursor.coerceIn(0, max(0, lines.size))
    }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val content = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            } ?: return@launch
            val parsed = LrcParser.parse(content)
            text = parsed.lines.joinToString("\n") { it.text }
            times.clear()
            times.addAll(parsed.lines.map { if (parsed.synced) it.timeMs else null })
            Toast.makeText(context, t("Lyrics imported (${parsed.lines.size} lines)", "Letra importada (${parsed.lines.size} líneas)"), Toast.LENGTH_SHORT).show()
        }
    }

    fun save() {
        if (!LyricsLoader.canReadFiles()) {
            Toast.makeText(context, t("Turn on \"All files access\" to save the .lrc", "Activa \"Acceso a todos los archivos\" para guardar el .lrc"), Toast.LENGTH_LONG).show()
            if (Build.VERSION.SDK_INT >= 30) {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                        .setData(Uri.parse("package:${context.packageName}"))
                )
            }
            return
        }
        scope.launch {
            val ok = LyricsWriter.save(song, LyricsWriter.build(song, lines, times.toList()))
            Toast.makeText(context, if (ok) t("Lyrics saved", "Letra guardada") else t("Couldn't save the lyrics", "No se pudo guardar la letra"), Toast.LENGTH_SHORT).show()
            if (ok) onSaved()
        }
    }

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
                    Text(t("Lyrics", "Letra"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(song.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                TextButton(onClick = ::save, enabled = lines.isNotEmpty()) { Text(t("Save", "Guardar")) }
            }
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(t("Write", "Escribir")) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(t("Sync", "Sincronizar")) })
            }

            if (tab == 0) {
                Column(
                    Modifier
                        .weight(1f)
                        .padding(12.dp)
                ) {
                    OutlinedButton(onClick = { importer.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Rounded.FileOpen, null)
                        Spacer(Modifier.width(6.dp))
                        Text(t("Import .lrc file", "Importar archivo .lrc"))
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text(t("Type or paste the lyrics (one line per row)", "Escribe o pega la letra (una línea por renglón)")) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                    Text(
                        t("Then go to \"Sync\" to mark the time of each line, or save it as plain lyrics.", "Luego ve a \"Sincronizar\" para marcar el tiempo de cada línea, o guarda así como letra simple."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            } else {
                SyncTab(
                    lines = lines,
                    times = times,
                    cursor = cursor,
                    onCursor = { cursor = it },
                    positionMs = player.positionMs,
                    isPlaying = player.isPlaying,
                    isThisSong = player.song?.id == song.id,
                    vm = vm,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SyncTab(
    lines: List<String>,
    times: MutableList<Long?>,
    cursor: Int,
    onCursor: (Int) -> Unit,
    positionMs: Long,
    isPlaying: Boolean,
    isThisSong: Boolean,
    vm: PlayerViewModel,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    LaunchedEffect(cursor) { if (lines.isNotEmpty()) listState.animateScrollToItem(max(0, cursor - 3)) }

    Column(modifier.padding(12.dp)) {
        if (lines.isEmpty()) {
            Text(t("First type or import the lyrics in the \"Write\" tab.", "Primero escribe o importa la letra en la pestaña \"Escribir\"."), color = scheme.onSurfaceVariant)
            return@Column
        }
        if (!isThisSong) {
            Text(t("Play this song to sync.", "Reproduce esta canción para sincronizar."), color = scheme.error)
        }
        Text(
            t("Tap \"Mark\" right when each line starts. Tap a line to go back to it.", "Toca \"Marcar\" justo cuando empiece cada línea. Toca una línea para volver a ella."),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        // Controles ARRIBA de la lista para que siempre se vean, en cualquier pantalla
        Text(LyricsWriter.formatTime(positionMs), style = MaterialTheme.typography.titleMedium, color = scheme.primary)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { vm.seekTo(0); if (!isPlaying) vm.playPause(); onCursor(0) }) {
                Icon(Icons.Rounded.Replay, t("From the start", "Desde el inicio"))
            }
            IconButton(onClick = vm::playPause) {
                Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, t("Play/pause", "Reproducir/pausar"))
            }
            IconButton(onClick = {
                val prev = (cursor - 1).coerceAtLeast(0)
                if (prev < times.size) times[prev] = null
                onCursor(prev)
            }) { Icon(Icons.AutoMirrored.Rounded.Undo, t("Undo", "Deshacer")) }
            Button(
                onClick = {
                    if (cursor < lines.size) {
                        times[cursor] = (vm.currentPositionMs() - 150).coerceAtLeast(0) // compensar el tiempo de reacción
                        onCursor(cursor + 1)
                    }
                },
                enabled = isThisSong && cursor < lines.size,
                modifier = Modifier.weight(1f).height(56.dp),
            ) { Text(if (cursor < lines.size) t("Mark line ${cursor + 1}", "Marcar línea ${cursor + 1}") else t("Done! Save above", "¡Listo! Guarda arriba")) }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 4.dp, bottom = 48.dp),
        ) {
            itemsIndexed(lines) { i, line ->
                val t = times.getOrNull(i)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(if (i == cursor) scheme.primary.copy(alpha = 0.18f) else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { onCursor(i) }
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                ) {
                    Text(
                        t?.let { LyricsWriter.formatTime(it) } ?: "--:--.--",
                        color = if (t != null) scheme.primary else scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.width(74.dp),
                    )
                    Text(line, fontWeight = if (i == cursor) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }

    }
}
