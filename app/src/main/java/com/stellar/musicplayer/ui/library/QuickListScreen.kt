package com.stellar.musicplayer.ui.library

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.stellar.musicplayer.data.FolderSelection
import com.stellar.musicplayer.data.FolderTree
import com.stellar.musicplayer.data.MusicRepository
import com.stellar.musicplayer.data.PlaylistStore
import com.stellar.musicplayer.data.Song
import com.stellar.musicplayer.data.folderDisplayName
import com.stellar.musicplayer.data.formatDuration
import com.stellar.musicplayer.data.t
import com.stellar.musicplayer.ui.PlayerViewModel
import com.stellar.musicplayer.ui.components.AddToPlaylistDialog
import com.stellar.musicplayer.ui.components.EmptyMessage

/** Renglón visible del árbol. */
private sealed interface TreeRow {
    val depth: Int

    data class FolderRow(val path: String, override val depth: Int) : TreeRow
    data class SongItem(val song: Song, override val depth: Int) : TreeRow
}

/**
 * Lista rápida: marcar carpetas completas, abrirlas para quitar canciones y luego
 * reproducir, mandar a la cola o guardar como playlist.
 *
 * [start]: carpeta que ya sale marcada y abierta; null = toda la música, sin marcar nada.
 */
@Composable
fun QuickListScreen(start: String?, vm: PlayerViewModel, onDismiss: () -> Unit) {
    val lib by MusicRepository.library.collectAsState()
    val context = LocalContext.current
    val root = start ?: lib.rootFolder
    val tree = remember(lib, root) { FolderTree(lib.songs, root) }
    var selection by remember {
        mutableStateOf(if (start != null) FolderSelection().toggleFolder(tree, start) else FolderSelection())
    }
    var expanded by remember { mutableStateOf(setOf(root)) }
    var saving by remember { mutableStateOf(false) }

    val counts = remember(tree, selection) { tree.countSelected(selection.songs) }
    // En el orden de las carpetas, no en el que se fueron marcando
    val chosen = remember(tree, selection) { tree.all.filter { it.path in selection.songs } }
    val rows = remember(tree, expanded) {
        buildList {
            fun visit(dir: String, depth: Int) {
                add(TreeRow.FolderRow(dir, depth))
                if (dir !in expanded) return
                tree.children[dir].orEmpty().forEach { visit(it, depth + 1) }
                tree.direct[dir].orEmpty().forEach { add(TreeRow.SongItem(it, depth + 1)) }
            }
            if (tree.all.isNotEmpty()) visit(root, 0)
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
                    Text(
                        t("Quick list", "Lista rápida"), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        t("Check whole folders; open them to remove songs", "Marca carpetas completas; ábrelas para quitar canciones"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            LazyColumn(Modifier.weight(1f)) {
                if (rows.isEmpty()) item { EmptyMessage(t("No songs", "No hay canciones")) }
                items(
                    rows,
                    key = { if (it is TreeRow.FolderRow) "f:${it.path}" else "s:${(it as TreeRow.SongItem).song.id}" },
                ) { row ->
                    when (row) {
                        is TreeRow.FolderRow -> FolderCheckRow(
                            path = row.path,
                            depth = row.depth,
                            selected = counts[row.path] ?: 0,
                            total = tree.under[row.path].orEmpty().size,
                            open = row.path in expanded,
                            onOpen = { expanded = if (row.path in expanded) expanded - row.path else expanded + row.path },
                            onToggle = { selection = selection.toggleFolder(tree, row.path) },
                        )
                        is TreeRow.SongItem -> SongCheckRow(row.song, row.depth, row.song.path in selection.songs) {
                            selection = selection.toggleSong(row.song.path)
                        }
                    }
                }
            }
            HorizontalDivider()
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (chosen.isEmpty()) t("Nothing selected", "Nada seleccionado")
                    else t("${chosen.size} songs", "${chosen.size} canciones") + " · " + formatDuration(chosen.sumOf { it.durationMs }),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton(Icons.Rounded.PlayArrow, t("Play", "Reproducir"), chosen.isNotEmpty(), Modifier.weight(1f)) {
                        vm.playSongs(chosen)
                        onDismiss()
                    }
                    ActionButton(Icons.Rounded.Shuffle, t("Shuffle", "Aleatorio"), chosen.isNotEmpty(), Modifier.weight(1f)) {
                        vm.playSongs(chosen, shuffle = true)
                        onDismiss()
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton(Icons.AutoMirrored.Rounded.QueueMusic, t("To queue", "A la cola"), chosen.isNotEmpty(), Modifier.weight(1f)) {
                        vm.addToQueue(chosen)
                        Toast.makeText(context, t("${chosen.size} songs added to the queue", "${chosen.size} canciones añadidas a la cola"), Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                    ActionButton(Icons.AutoMirrored.Rounded.PlaylistAdd, t("Save", "Guardar"), chosen.isNotEmpty(), Modifier.weight(1f)) { saving = true }
                }
            }
        }

        if (saving) {
            val follow = remember(tree, selection) { selection.follow(tree) }
            var saved by remember { mutableStateOf(false) }
            AddToPlaylistDialog(
                songs = chosen,
                suggestedName = follow?.folders?.singleOrNull()?.let { folderDisplayName(it) } ?: "",
                skipDuplicates = true,
                note = follow?.let { f ->
                    val names = f.folders.joinToString(", ") { folderDisplayName(it) }
                    t("New songs in these folders will be added automatically: $names", "Las canciones nuevas de estas carpetas se añadirán solas: $names")
                },
                onAdded = { names ->
                    if (follow != null) names.forEach { PlaylistStore.follow(it, follow) }
                    saved = true
                    Toast.makeText(context, t("Saved in: ${names.joinToString(", ")}", "Guardada en: ${names.joinToString(", ")}"), Toast.LENGTH_SHORT).show()
                },
                onDismiss = { saving = false; if (saved) onDismiss() },
            )
        }
    }
}

/** Tocar la casilla marca toda la carpeta; tocar el resto del renglón la abre o la cierra. */
@Composable
private fun FolderCheckRow(path: String, depth: Int, selected: Int, total: Int, open: Boolean, onOpen: () -> Unit, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = if (open) t("Close folder", "Cerrar carpeta") else t("Open folder", "Abrir carpeta"), onClick = onOpen)
            .padding(start = indent(depth), end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TriStateCheckbox(
            state = when (selected) {
                0 -> ToggleableState.Off
                total -> ToggleableState.On
                else -> ToggleableState.Indeterminate
            },
            onClick = onToggle,
        )
        Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary)
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                folderDisplayName(path), maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                if (selected in 1 until total) t("$selected of $total songs", "$selected de $total canciones") else t("$total songs", "$total canciones"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SongCheckRow(song: Song, depth: Int, checked: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(start = indent(depth) + 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Column(
            Modifier
                .weight(1f)
                .padding(start = 12.dp)
        ) {
            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onBackground)
            Text(
                "${song.artist} · ${formatDuration(song.durationMs)}", maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Sangría con tope, para que las carpetas muy profundas no dejen sin espacio al nombre. */
private fun indent(depth: Int) = (4 + depth.coerceAtMost(6) * 16).dp

@Composable
private fun ActionButton(icon: ImageVector, label: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, enabled = enabled, modifier = modifier) {
        Icon(icon, null)
        Spacer(Modifier.width(6.dp))
        Text(label, maxLines = 1)
    }
}
