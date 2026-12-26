package com.stellar.musicplayer.ui.components

import com.stellar.musicplayer.data.t
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import com.stellar.musicplayer.R
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stellar.musicplayer.data.ArtworkLoader
import com.stellar.musicplayer.data.PlaylistStore
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.data.Song
import com.stellar.musicplayer.data.formatDuration
import com.stellar.musicplayer.ui.PlayerViewModel
import kotlin.math.abs

// ---------------- Portadas ----------------

/** Carga de una portada: [key] = canción, [done] = ya se buscó (para saber si de verdad no tiene). */
private class ArtLoad(val key: Long?, val bmp: Bitmap?, val done: Boolean)

@Composable
private fun rememberArtworkLoad(song: Song?, sizePx: Int): ArtLoad {
    val context = LocalContext.current
    val cached = song?.let { ArtworkLoader.cached(it, sizePx) }
    val load by produceState(ArtLoad(song?.id, cached, song == null || cached != null), song?.id, sizePx, ArtworkLoader.version) {
        value = ArtLoad(song?.id, song?.let { ArtworkLoader.load(context, it, sizePx) }, true)
    }
    return load
}

@Composable
fun rememberArtworkBitmap(song: Song?, sizePx: Int = 512): Bitmap? = rememberArtworkLoad(song, sizePx).bmp

/**
 * Portada de una canción. Si la canción no tiene arte, se muestra el gato en el vinilo
 * (el logo de Stellar). Mientras carga, un cuadro liso para que el gato no parpadee.
 */
@Composable
fun Artwork(
    song: Song?,
    modifier: Modifier = Modifier,
    sizePx: Int = 256,
    corner: Dp = 8.dp,
) {
    val load = rememberArtworkLoad(song, sizePx)
    val bmp = load.bmp
    val shape = RoundedCornerShape(corner)
    when {
        bmp != null -> {
            val image = remember(bmp) { bmp.asImageBitmap() }
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = modifier.clip(shape),
            )
        }
        load.done && load.key == song?.id -> Image(
            painter = painterResource(R.drawable.stellar_vinyl_cat),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape),
        )
        else -> Box(modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceVariant))
    }
}

// ---------------- Cabecera de las pantallas laterales ----------------

/**
 * Cabecera con flecha para volver al reproductor.
 * También se puede volver arrastrando la cabecera.
 */
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    backIcon: ImageVector,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
) {
    val back by rememberUpdatedState(onBack)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                var total = androidx.compose.ui.geometry.Offset.Zero
                detectDragGestures(
                    onDragStart = { total = androidx.compose.ui.geometry.Offset.Zero },
                    onDragEnd = {
                        if (abs(total.x) > 64.dp.toPx() || abs(total.y) > 64.dp.toPx()) back()
                    },
                ) { change, drag ->
                    change.consume()
                    total += drag
                }
            }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { Icon(backIcon, contentDescription = t("Back to player", "Volver al reproductor")) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        actions()
    }
}

// ---------------- Mini reproductor ----------------

@Composable
fun MiniPlayer(vm: PlayerViewModel, onOpen: () -> Unit) {
    val state by vm.state.collectAsState()
    val song = state.song ?: return
    val tint = rememberCoverTint(song)
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp)
            .clip(RoundedCornerShape(14.dp))
            .musicEdgeGlow(tint)
            .clickable(onClick = onOpen),
    ) {
        Column {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(song, Modifier.size(44.dp), sizePx = 160, corner = 6.dp)
                Column(
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp)
                ) {
                    Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    Text(
                        song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = vm::playPause) {
                    Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = t("Play/pause", "Reproducir/pausar"))
                }
                IconButton(onClick = vm::next) { Icon(Icons.Rounded.SkipNext, contentDescription = t("Next", "Siguiente")) }
            }
            val progress = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                trackColor = Color.Transparent,
            )
        }
    }
}

// ---------------- Filas de canciones ----------------

/**
 * Texto de una línea que se desplaza si no cabe, para poder leerlo completo. Si cabe, no se mueve.
 * Se repite mientras la fila esté a la vista (por defecto basicMarquee se detiene a las 3 vueltas).
 */
private fun Modifier.rowMarquee() = basicMarquee(iterations = Int.MAX_VALUE)

@Composable
fun SongRow(
    song: Song,
    vm: PlayerViewModel,
    isCurrent: Boolean,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    /** Línea extra debajo (p. ej. "¿Por qué esta canción?" en los mixes). */
    note: String? = null,
) {
    var menu by remember { mutableStateOf(false) }
    var playlistDialog by remember { mutableStateOf(false) }
    val settings by SettingsStore.state.collectAsState()
    val fav = song.path in settings.favorites

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) leading() else Artwork(song, Modifier.size(46.dp), sizePx = 160, corner = 6.dp)
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
        ) {
            Text(
                song.title, maxLines = 1, overflow = TextOverflow.Clip,
                modifier = Modifier.rowMarquee(),
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
            )
            Text(
                "${song.artist} · ${formatDuration(song.durationMs)}",
                maxLines = 1, overflow = TextOverflow.Clip,
                modifier = Modifier.rowMarquee(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (note != null) {
                Text(
                    note,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        if (trailing != null) trailing()
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = t("Options", "Opciones")) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(t("Play next", "Reproducir siguiente")) },
                    leadingIcon = { Icon(Icons.Rounded.SkipNext, null) },
                    onClick = { vm.playNext(listOf(song)); menu = false },
                )
                DropdownMenuItem(
                    text = { Text(t("Add to end of queue", "Añadir al final de la cola")) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                    onClick = { vm.addToQueue(listOf(song)); menu = false },
                )
                DropdownMenuItem(
                    text = { Text(t("Add to playlist", "Añadir a playlist")) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                    onClick = { playlistDialog = true; menu = false },
                )
                DropdownMenuItem(
                    text = { Text(if (fav) t("Remove from favorites", "Quitar de favoritos") else t("Add to favorites", "Añadir a favoritos")) },
                    leadingIcon = { Icon(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null) },
                    onClick = { SettingsStore.toggleFavorite(song); menu = false },
                )
            }
        }
    }
    if (playlistDialog) AddToPlaylistDialog(listOf(song)) { playlistDialog = false }
}

@Composable
fun PlayShuffleRow(onPlay: () -> Unit, onShuffle: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilledTonalButton(onClick = onPlay, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.PlayArrow, null)
            Spacer(Modifier.width(6.dp))
            Text(t("Play", "Reproducir"))
        }
        FilledTonalButton(onClick = onShuffle, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.Shuffle, null)
            Spacer(Modifier.width(6.dp))
            Text(t("Shuffle", "Aleatorio"))
        }
    }
}

// ---------------- Diálogo de playlists ----------------

/**
 * Añade [songs] a una o varias playlists: se marcan y se confirma con "Añadir".
 * Con una sola canción, las playlists que ya la tienen salen marcadas y no se duplica.
 */
@Composable
fun AddToPlaylistDialog(
    songs: List<Song>,
    /** Nombres de las playlists a las que se añadieron. */
    onAdded: (List<String>) -> Unit = {},
    /** Nombre que ya sale escrito para la playlist nueva. */
    suggestedName: String = "",
    /** Con varias canciones: no repetir las que la playlist ya tiene. */
    skipDuplicates: Boolean = false,
    /** Aviso debajo del nombre. */
    note: String? = null,
    onDismiss: () -> Unit,
) {
    val playlists by PlaylistStore.playlists.collectAsState()
    val single = songs.singleOrNull()
    var newName by remember { mutableStateOf(suggestedName) }
    // En el orden en que se marcan: la última queda como la del botón rápido
    val chosen = remember { mutableStateListOf<String>() }
    // Las nuevas se crean hasta confirmar, para no dejar playlists vacías al cancelar
    val created = remember { mutableStateListOf<String>() }

    fun alreadyIn(name: String) =
        single != null && playlists.any { it.name == name && single.path in it.paths }

    /** Marca la playlist escrita; si no existe, la agrega a la lista como nueva. */
    fun takeNewName() {
        if (newName.isBlank()) return
        val name = PlaylistStore.sanitize(newName)
        if (playlists.none { it.name == name } && name !in created) created.add(0, name)
        if (name !in chosen && !alreadyIn(name)) chosen.add(name)
        newName = ""
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Add to playlists", "Añadir a playlists")) },
        text = {
            Column {
                LazyColumn(Modifier.height(240.dp)) {
                    items(created, key = { "new:$it" }) { name ->
                        PlaylistCheckRow(name, t("New", "Nueva"), checked = name in chosen) {
                            if (!chosen.remove(name)) chosen.add(name)
                        }
                    }
                    items(playlists, key = { it.name }) { p ->
                        val already = alreadyIn(p.name)
                        PlaylistCheckRow(
                            p.name,
                            if (already) t("Already added", "Ya está") else t("${p.paths.size} songs", "${p.paths.size} canciones"),
                            checked = already || p.name in chosen,
                            enabled = !already,
                        ) {
                            if (!chosen.remove(p.name)) chosen.add(p.name)
                            // Eligió una que ya existe: no crear además la sugerida
                            if (newName == suggestedName) newName = ""
                        }
                    }
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(t("New playlist", "Nueva playlist")) },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(enabled = newName.isNotBlank(), onClick = { takeNewName() }) {
                            Icon(Icons.Rounded.Add, contentDescription = t("Create", "Crear"))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (note != null) {
                    Text(
                        note, maxLines = 4, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = chosen.isNotEmpty() || newName.isNotBlank(),
                onClick = {
                    takeNewName() // por si se escribió el nombre sin tocar "+"
                    val names = chosen.toList()
                    names.forEach { PlaylistStore.addSongs(it, songs, skipDuplicates) }
                    if (names.isNotEmpty()) onAdded(names)
                    onDismiss()
                },
            ) { Text(if (chosen.size > 1) t("Add (${chosen.size})", "Añadir (${chosen.size})") else t("Add", "Añadir")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Cancel", "Cancelar")) } },
    )
}

@Composable
private fun PlaylistCheckRow(name: String, detail: String, checked: Boolean, enabled: Boolean = true, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------- Varios ----------------

@Composable
fun HiResBadge() {
    Box(
        Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFE8C66A), Color(0xFFB8892B))))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text("Hi-Res", color = Color(0xFF2A1C00), fontSize = 11.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
fun EmptyMessage(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun SelectableChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) scheme.primary else scheme.surfaceVariant)
            .border(1.dp, if (selected) scheme.primary else scheme.outlineVariant, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            label,
            color = if (selected) scheme.onPrimary else scheme.onSurface,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
