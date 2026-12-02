package com.stellar.musicplayer.ui.queue

import com.stellar.musicplayer.data.t
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.stellar.musicplayer.ui.PlayerViewModel
import com.stellar.musicplayer.ui.QueueEntry
import com.stellar.musicplayer.ui.components.AddToPlaylistDialog
import com.stellar.musicplayer.ui.components.EmptyMessage
import com.stellar.musicplayer.ui.components.MiniPlayer
import com.stellar.musicplayer.ui.components.ScreenHeader
import com.stellar.musicplayer.ui.components.SongRow
import kotlinx.coroutines.launch

private fun keyOf(e: QueueEntry) = "${e.index}_${e.song.id}"

/**
 * Cola de reproducción (se abre deslizando a la izquierda).
 * Muestra el orden REAL en que van a sonar las canciones (también con aleatorio).
 * Se reordena arrastrando el asa ≡; al quitar una canción se puede deshacer.
 */
@Composable
fun QueueScreen(vm: PlayerViewModel, onBack: () -> Unit, onOpenPlayer: () -> Unit = onBack) {
    val state by vm.state.collectAsState()
    val listState = rememberLazyListState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var saveDialog by remember { mutableStateOf(false) }

    // Copia local para que el arrastre se vea al instante; se sincroniza cuando no se arrastra
    val items = remember { mutableStateListOf<QueueEntry>() }
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragFrom by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state.queue) {
        if (dragKey == null) {
            items.clear()
            items.addAll(state.queue)
        }
    }

    LaunchedEffect(Unit) {
        val pos = state.queuePosition
        if (pos > 2) listState.scrollToItem(pos - 2)
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        ScreenHeader(
            title = t("Play queue", "Cola de reproducción"),
            subtitle = t("${state.queueSize} songs", "${state.queueSize} canciones") + if (state.shuffle) t(" · shuffled", " · en orden aleatorio") else "",
            backIcon = Icons.AutoMirrored.Rounded.ArrowBack,
            onBack = onBack,
            actions = {
                IconButton(onClick = { saveDialog = true }, enabled = state.queue.isNotEmpty()) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, t("Save as playlist (.m3u)", "Guardar como playlist (.m3u)"))
                }
                IconButton(onClick = vm::clearQueue, enabled = state.queue.isNotEmpty()) {
                    Icon(Icons.Rounded.ClearAll, t("Clear queue", "Vaciar cola"))
                }
            },
        )
        Box(Modifier.weight(1f)) {
            if (items.isEmpty()) {
                EmptyMessage(t("The queue is empty", "La cola está vacía"), Modifier.fillMaxSize())
            } else {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(items, key = { _, e -> keyOf(e) }) { pos, entry ->
                        val key = keyOf(entry)
                        val current = entry.index == state.queueIndex
                        val played = pos < state.queuePosition && dragKey == null
                        val dragging = key == dragKey
                        Box(
                            Modifier
                                .zIndex(if (dragging) 1f else 0f)
                                .graphicsLayer {
                                    translationY = if (dragging) dragOffset else 0f
                                    shadowElevation = if (dragging) 12f else 0f
                                }
                                .then(if (dragging) Modifier else Modifier.animateItem())
                                .alpha(if (played) 0.55f else 1f)
                        ) {
                            SongRow(
                                entry.song, vm, isCurrent = current,
                                onClick = { vm.jumpTo(entry.index) },
                                leading = {
                                    Text(
                                        "${pos + 1}",
                                        modifier = Modifier.width(32.dp),
                                        textAlign = TextAlign.Center,
                                        color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                                note = when {
                                    current -> t("Now playing", "Sonando ahora")
                                    pos == state.queuePosition + 1 -> t("Up next", "A continuación")
                                    else -> null
                                },
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = {
                                            val removed = vm.removeFromQueue(pos)
                                            scope.launch {
                                                snackbar.currentSnackbarData?.dismiss()
                                                val r = snackbar.showSnackbar(
                                                    t("Removed: ${entry.song.title}", "Quitada: ${entry.song.title}"),
                                                    actionLabel = if (removed != null) t("Undo", "Deshacer") else null,
                                                )
                                                if (r == SnackbarResult.ActionPerformed && removed != null) vm.undoRemove(removed)
                                            }
                                        }) {
                                            Icon(Icons.Rounded.Close, t("Remove", "Quitar"))
                                        }
                                        Icon(
                                            Icons.Rounded.DragHandle,
                                            contentDescription = t("Drag to reorder", "Arrastrar para reordenar"),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .padding(end = 4.dp)
                                                .size(40.dp)
                                                .padding(8.dp)
                                                .pointerInput(key) {
                                                    detectVerticalDragGestures(
                                                        onDragStart = {
                                                            dragKey = key
                                                            dragFrom = items.indexOfFirst { keyOf(it) == key }
                                                            dragOffset = 0f
                                                        },
                                                        onDragEnd = {
                                                            val to = items.indexOfFirst { keyOf(it) == key }
                                                            if (dragFrom >= 0 && to >= 0 && to != dragFrom) vm.moveInQueue(dragFrom, to)
                                                            dragKey = null
                                                            dragOffset = 0f
                                                        },
                                                        onDragCancel = {
                                                            dragKey = null
                                                            dragOffset = 0f
                                                            items.clear()
                                                            items.addAll(state.queue)
                                                        },
                                                    ) { change, dy ->
                                                        change.consume()
                                                        dragOffset += dy
                                                        val visible = listState.layoutInfo.visibleItemsInfo
                                                        val me = visible.firstOrNull { it.key == key } ?: return@detectVerticalDragGestures
                                                        val center = me.offset + dragOffset + me.size / 2f
                                                        val target = visible.firstOrNull {
                                                            it.key != key && center >= it.offset && center <= it.offset + it.size
                                                        } ?: return@detectVerticalDragGestures
                                                        val from = items.indexOfFirst { keyOf(it) == key }
                                                        val to = items.indexOfFirst { keyOf(it) == target.key }
                                                        if (from >= 0 && to >= 0) {
                                                            items.add(to, items.removeAt(from))
                                                            dragOffset += (me.offset - target.offset).toFloat()
                                                        }
                                                    }
                                                },
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).fillMaxWidth())
        }
        MiniPlayer(vm, onOpen = onOpenPlayer)
    }

    if (saveDialog) AddToPlaylistDialog(state.queue.map { it.song }) { saveDialog = false }
}
