package com.stellar.musicplayer.ui.queue

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.stellar.musicplayer.ui.PlayerViewModel
import com.stellar.musicplayer.ui.components.AddToPlaylistDialog
import com.stellar.musicplayer.ui.components.EmptyMessage
import com.stellar.musicplayer.ui.components.MiniPlayer
import com.stellar.musicplayer.ui.components.ScreenHeader
import com.stellar.musicplayer.ui.components.SongRow

/** Cola de reproducción (se abre deslizando a la izquierda). */
@Composable
fun QueueScreen(vm: PlayerViewModel, onBack: () -> Unit, onOpenPlayer: () -> Unit = onBack) {
    val state by vm.state.collectAsState()
    val listState = rememberLazyListState()
    var saveDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val pos = state.queue.indexOfFirst { it.index == state.queueIndex }
        if (pos > 2) listState.scrollToItem(pos - 2)
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        ScreenHeader(
            title = "Cola de reproducción",
            subtitle = "${state.queueSize} canciones",
            backIcon = Icons.AutoMirrored.Rounded.ArrowBack,
            onBack = onBack,
            actions = {
                IconButton(onClick = { saveDialog = true }, enabled = state.queue.isNotEmpty()) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, "Guardar como playlist")
                }
                IconButton(onClick = vm::clearQueue, enabled = state.queue.isNotEmpty()) {
                    Icon(Icons.Rounded.ClearAll, "Vaciar cola")
                }
            },
        )
        if (state.queue.isEmpty()) {
            EmptyMessage("La cola está vacía", Modifier.weight(1f))
        } else {
            LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
                items(state.queue, key = { "${it.index}_${it.song.id}" }) { entry ->
                    val current = entry.index == state.queueIndex
                    SongRow(
                        entry.song, vm, isCurrent = current,
                        onClick = { vm.jumpTo(entry.index) },
                        leading = {
                            Text(
                                "${entry.index + 1}",
                                modifier = Modifier.width(32.dp),
                                textAlign = TextAlign.Center,
                                color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { vm.moveInQueue(entry.index, entry.index - 1) }) {
                                    Icon(Icons.Rounded.ArrowUpward, "Subir")
                                }
                                IconButton(onClick = { vm.moveInQueue(entry.index, entry.index + 1) }) {
                                    Icon(Icons.Rounded.ArrowDownward, "Bajar")
                                }
                                IconButton(onClick = { vm.removeFromQueue(entry.index) }) {
                                    Icon(Icons.Rounded.Close, "Quitar")
                                }
                            }
                        },
                    )
                }
            }
        }
        MiniPlayer(vm, onOpen = onOpenPlayer)
    }

    if (saveDialog) AddToPlaylistDialog(state.queue.map { it.song }) { saveDialog = false }
}
