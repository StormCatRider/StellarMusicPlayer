package com.stellar.musicplayer.ui.library

import com.stellar.musicplayer.data.t
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stellar.musicplayer.data.Album
import com.stellar.musicplayer.data.AudioQualityIndex
import com.stellar.musicplayer.data.HifiFilter
import com.stellar.musicplayer.data.MusicRepository
import com.stellar.musicplayer.data.Playlist
import com.stellar.musicplayer.data.PlaylistStore
import com.stellar.musicplayer.data.Song
import com.stellar.musicplayer.data.folderDisplayName
import com.stellar.musicplayer.ui.PlayerViewModel
import com.stellar.musicplayer.ui.components.Artwork
import com.stellar.musicplayer.ui.components.EmptyMessage
import com.stellar.musicplayer.ui.components.HifiFilterRow
import com.stellar.musicplayer.ui.components.MiniPlayer
import com.stellar.musicplayer.ui.components.PlayShuffleRow
import com.stellar.musicplayer.ui.components.ScreenHeader
import com.stellar.musicplayer.ui.components.SongRow
import com.stellar.musicplayer.ui.components.TypingGuard
import com.stellar.musicplayer.ui.components.ignoreTapsWhileTyping
import com.stellar.musicplayer.ui.components.rememberEdgeSwipe
import com.stellar.musicplayer.ui.components.rememberKeyboardOpen
import androidx.compose.ui.input.nestedscroll.nestedScroll
import kotlinx.coroutines.launch

private sealed interface LibDest {
    data class AlbumD(val id: Long) : LibDest
    data class ArtistD(val name: String) : LibDest
    data class GenreD(val name: String) : LibDest
    data class FolderD(val path: String) : LibDest
    data class PlaylistD(val name: String) : LibDest
}

/** Con get() para que cambien de idioma sin cerrar la app. */
private val tabs get() = listOf(t("Songs", "Canciones"), t("Albums", "Álbumes"), t("Artists", "Artistas"), t("Genres", "Géneros"), t("Folders", "Carpetas"), "Playlists", "Hi-Fi")

/** [isTop]: false si hay otra capa encima (canción, coche), para no robarle el botón atrás. */
@Composable
fun LibraryScreen(vm: PlayerViewModel, isTop: Boolean, onBack: () -> Unit, onOpenPlayer: () -> Unit = onBack) {
    val lib by MusicRepository.library.collectAsState()
    val playerState by vm.state.collectAsState()
    val stack = remember { mutableStateListOf<LibDest>() }
    var tab by rememberSaveable { mutableStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    val currentId = playerState.song?.id
    val guard = remember { TypingGuard() }
    val keyboardOpen = rememberKeyboardOpen()

    BackHandler(enabled = isTop && stack.isNotEmpty()) { stack.removeAt(stack.lastIndex) }

    // Bajar el dedo estando hasta arriba = regresar (como el Walkman)
    val edgeSwipe = rememberEdgeSwipe(onPullDownAtTop = {
        if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) else onBack()
    })

    Column(
        Modifier
            .fillMaxSize()
            .nestedScroll(edgeSwipe)
            .systemBarsPadding()
            .imePadding()
    ) {
        val dest = stack.lastOrNull()
        if (dest == null) {
            ScreenHeader(
                title = t("Library", "Biblioteca"),
                subtitle = t("${lib.songs.size} songs · ${lib.albums.size} albums", "${lib.songs.size} canciones · ${lib.albums.size} álbumes"),
                backIcon = Icons.Rounded.KeyboardArrowDown,
                onBack = onBack,
                actions = {
                    IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                        Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, t("Search", "Buscar"))
                    }
                },
            )
            if (searching) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { guard.onType(); query = it },
                    placeholder = { Text(t("Search song, artist, album…", "Buscar canción, artista, álbum…")) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                )
            }
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
                tabs.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
            }
            val q = query.trim().lowercase()
            Box(
                Modifier
                    .weight(1f)
                    .ignoreTapsWhileTyping(guard)
            ) {
                when (tab) {
                    0 -> {
                        val songs = if (q.isEmpty()) lib.songs else lib.songs.filter {
                            it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) || it.album.lowercase().contains(q)
                        }
                        // Al buscar, los álbumes que coinciden salen arriba de las canciones
                        val albums = if (q.isEmpty()) emptyList() else lib.albums.filter {
                            it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
                        }
                        SongList(songs, vm, currentId, albums) { stack += LibDest.AlbumD(it.id) }
                    }
                    1 -> AlbumGrid(
                        lib.albums.filter { q.isEmpty() || it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) }
                    ) { stack += LibDest.AlbumD(it.id) }
                    2 -> SimpleList(
                        lib.artists.filter { q.isEmpty() || it.name.lowercase().contains(q) },
                        icon = Icons.Rounded.Person,
                        title = { it.name },
                        subtitle = { t("${it.albumCount} albums · ${it.songs.size} songs", "${it.albumCount} álbumes · ${it.songs.size} canciones") },
                    ) { stack += LibDest.ArtistD(it.name) }
                    3 -> SimpleList(
                        lib.genres.filter { q.isEmpty() || it.name.lowercase().contains(q) },
                        icon = Icons.Rounded.Category,
                        title = { it.name },
                        subtitle = { t("${it.songs.size} songs", "${it.songs.size} canciones") },
                    ) { stack += LibDest.GenreD(it.name) }
                    4 -> FolderView(lib.rootFolder, vm, currentId) { stack += LibDest.FolderD(it) }
                    5 -> PlaylistsTab(vm) { stack += LibDest.PlaylistD(it) }
                    6 -> HifiTab(q, vm, currentId)
                }
            }
        } else {
            val back = { stack.removeAt(stack.lastIndex); Unit }
            Box(Modifier.weight(1f)) {
                when (dest) {
                    is LibDest.AlbumD -> lib.albums.firstOrNull { it.id == dest.id }?.let { AlbumDetail(it, vm, currentId, back) }
                    is LibDest.ArtistD -> lib.artists.firstOrNull { it.name == dest.name }?.let { artist ->
                        val albums = lib.albums.filter { a -> a.songs.any { it.artist == artist.name } }
                        ArtistDetail(artist.name, albums, artist.songs, vm, currentId, back) { stack += LibDest.AlbumD(it.id) }
                    }
                    is LibDest.GenreD -> lib.genres.firstOrNull { it.name == dest.name }?.let { g ->
                        Column {
                            ScreenHeader(g.name, t("${g.songs.size} songs", "${g.songs.size} canciones"), Icons.Rounded.KeyboardArrowDown, back)
                            PlayShuffleRow({ vm.playSongs(g.songs) }, { vm.playSongs(g.songs, shuffle = true) })
                            SongList(g.songs, vm, currentId)
                        }
                    }
                    is LibDest.FolderD -> Column {
                        ScreenHeader(folderDisplayName(dest.path), dest.path, Icons.Rounded.KeyboardArrowDown, back)
                        FolderView(dest.path, vm, currentId) { stack += LibDest.FolderD(it) }
                    }
                    is LibDest.PlaylistD -> PlaylistDetail(dest.name, vm, currentId, back)
                }
            }
        }
        // Con el teclado abierto no se muestra: quedaba justo detrás de las teclas
        if (!keyboardOpen) MiniPlayer(vm, onOpen = onOpenPlayer)
    }
}

// ---------------- Listas ----------------

@Composable
private fun SongList(
    songs: List<Song>,
    vm: PlayerViewModel,
    currentId: Long?,
    albums: List<Album> = emptyList(),
    onAlbum: (Album) -> Unit = {},
) {
    if (songs.isEmpty() && albums.isEmpty()) {
        EmptyMessage(t("No songs", "No hay canciones"))
        return
    }
    val focusManager = LocalFocusManager.current
    LazyColumn(Modifier.fillMaxSize()) {
        if (albums.isNotEmpty()) {
            item {
                Text(t("Albums", "Álbumes"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp, 8.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(albums, key = { it.id }) { a -> AlbumCard(a, Modifier.width(130.dp)) { onAlbum(a) } }
                }
            }
        }
        if (songs.isNotEmpty()) item { PlayShuffleRow({ vm.playSongs(songs) }, { vm.playSongs(songs, shuffle = true) }) }
        itemsIndexed(songs, key = { _, s -> s.id }) { i, s ->
            // clearFocus: cierra el teclado si se estaba buscando, para ver el mini reproductor
            SongRow(s, vm, isCurrent = s.id == currentId, onClick = { focusManager.clearFocus(); vm.playSongs(songs, i) })
        }
    }
}

@Composable
private fun <T> SimpleList(
    entries: List<T>,
    icon: ImageVector,
    title: (T) -> String,
    subtitle: (T) -> String,
    onClick: (T) -> Unit,
) {
    if (entries.isEmpty()) {
        EmptyMessage(t("Nothing here", "Nada por aquí"))
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(entries) { item ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onClick(item) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                Column(
                    Modifier
                        .padding(start = 16.dp)
                        .weight(1f)
                ) {
                    Text(title(item), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                    Text(subtitle(item), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun AlbumGrid(albums: List<Album>, onClick: (Album) -> Unit) {
    if (albums.isEmpty()) {
        EmptyMessage(t("No albums", "No hay álbumes"))
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(albums, key = { it.id }) { album -> AlbumCard(album, Modifier.fillMaxWidth()) { onClick(album) } }
    }
}

@Composable
internal fun AlbumCard(album: Album, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Artwork(
            album.songs.firstOrNull(),
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            sizePx = 384,
            corner = 10.dp,
        )
        Text(
            album.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            album.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------- Detalles ----------------

@Composable
internal fun AlbumDetail(album: Album, vm: PlayerViewModel, currentId: Long?, onBack: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize()) {
        item { ScreenHeader(album.title, album.artist, Icons.Rounded.KeyboardArrowDown, onBack) }
        item {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(album.songs.firstOrNull(), Modifier.size(140.dp), sizePx = 512, corner = 12.dp)
                Column(Modifier.padding(start = 16.dp)) {
                    Text(album.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(album.artist, color = MaterialTheme.colorScheme.primary)
                    val total = album.songs.sumOf { it.durationMs } / 60000
                    Text(
                        listOfNotNull(album.year.takeIf { it > 0 }?.toString(), t("${album.songs.size} songs", "${album.songs.size} canciones"), "$total min")
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item { PlayShuffleRow({ vm.playSongs(album.songs) }, { vm.playSongs(album.songs, shuffle = true) }) }
        itemsIndexed(album.songs, key = { _, s -> s.id }) { i, s ->
            SongRow(
                s, vm, isCurrent = s.id == currentId, onClick = { vm.playSongs(album.songs, i) },
                leading = {
                    Text(
                        s.trackInDisc.takeIf { it > 0 }?.toString() ?: "–",
                        modifier = Modifier.width(32.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
        }
    }
}

@Composable
internal fun ArtistDetail(
    name: String,
    albums: List<Album>,
    songs: List<Song>,
    vm: PlayerViewModel,
    currentId: Long?,
    onBack: () -> Unit,
    onAlbum: (Album) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize()) {
        item { ScreenHeader(name, t("${songs.size} songs", "${songs.size} canciones"), Icons.Rounded.KeyboardArrowDown, onBack) }
        if (albums.isNotEmpty()) {
            item {
                Text(t("Albums", "Álbumes"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp, 8.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(albums, key = { it.id }) { a -> AlbumCard(a, Modifier.width(140.dp)) { onAlbum(a) } }
                }
            }
        }
        item { PlayShuffleRow({ vm.playSongs(songs) }, { vm.playSongs(songs, shuffle = true) }) }
        itemsIndexed(songs, key = { _, s -> s.id }) { i, s ->
            SongRow(s, vm, isCurrent = s.id == currentId, onClick = { vm.playSongs(songs, i) })
        }
    }
}

/** Toda la música sin pérdida o solo la Hi-Res. */
@Composable
private fun HifiTab(q: String, vm: PlayerViewModel, currentId: Long?) {
    val lib by MusicRepository.library.collectAsState()
    val quality by AudioQualityIndex.state.collectAsState()
    var filter by rememberSaveable { mutableStateOf(HifiFilter.LOSSLESS) }
    val songs = remember(lib, quality.byId, filter, q) {
        lib.songs.filter {
            filter.accepts(quality.byId[it.id]) &&
                (q.isEmpty() || it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) || it.album.lowercase().contains(q))
        }
    }
    Column(Modifier.fillMaxSize()) {
        HifiFilterRow(filter, onSelect = { filter = it })
        if (songs.isEmpty() && quality.working) EmptyMessage(t("Looking for songs…", "Buscando canciones…"))
        else {
            if (songs.isNotEmpty()) {
                Text(
                    t("${songs.size} songs", "${songs.size} canciones"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            SongList(songs, vm, currentId)
        }
    }
}

/**
 * Explorador de carpetas: subcarpetas arriba y canciones de esta carpeta abajo.
 * Mantener presionada una carpeta abre la lista rápida con esa carpeta marcada.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderView(dir: String, vm: PlayerViewModel, currentId: Long?, onOpen: (String) -> Unit) {
    val lib by MusicRepository.library.collectAsState()
    val subfolders = remember(lib, dir) { lib.subfolders(dir) }
    val songs = remember(lib, dir) { lib.songsInFolder(dir) }
    val all = remember(lib, dir) { lib.songsUnderFolder(dir) }
    var quickList by remember { mutableStateOf<String?>(null) }
    quickList?.let { start -> QuickListScreen(start, vm) { quickList = null } }
    LazyColumn(Modifier.fillMaxSize()) {
        if (all.isNotEmpty()) {
            item { PlayShuffleRow({ vm.playSongs(all) }, { vm.playSongs(all, shuffle = true) }) }
            item {
                TextButton(onClick = { quickList = dir }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Icon(Icons.Rounded.Checklist, null)
                    Spacer(Modifier.width(8.dp))
                    Text(t("Make a list with this folder", "Hacer lista con esta carpeta"))
                }
            }
        }
        items(subfolders, key = { it.first }) { (path, count) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onLongClickLabel = t("Make a list", "Hacer lista"),
                        onLongClick = { quickList = path },
                        onClick = { onOpen(path) },
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary)
                Column(
                    Modifier
                        .padding(start = 16.dp)
                        .weight(1f)
                ) {
                    Text(folderDisplayName(path), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t("$count songs", "$count canciones"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (subfolders.isNotEmpty() && songs.isNotEmpty()) item { HorizontalDivider(Modifier.padding(vertical = 4.dp)) }
        itemsIndexed(songs, key = { _, s -> s.id }) { i, s ->
            SongRow(s, vm, isCurrent = s.id == currentId, onClick = { vm.playSongs(songs, i) })
        }
        if (subfolders.isEmpty() && songs.isEmpty()) item { EmptyMessage(t("Empty folder", "Carpeta vacía")) }
    }
}

// ---------------- Playlists ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaylistsTab(vm: PlayerViewModel, onOpen: (String) -> Unit) {
    val playlists by PlaylistStore.playlists.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val follows by PlaylistStore.follows.collectAsState()
    var creating by remember { mutableStateOf(false) }
    var fromFolders by remember { mutableStateOf(false) }
    if (fromFolders) QuickListScreen(null, vm) { fromFolders = false }
    var name by remember { mutableStateOf("") }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val fileName = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: t("Imported", "Importada")
            val n = runCatching { PlaylistStore.importM3u(context, uri, fileName) }.getOrDefault(-1)
            Toast.makeText(
                context,
                if (n >= 0) t("Imported $n songs", "Importadas $n canciones") else t("Couldn't import", "No se pudo importar"),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            FlowRow(
                Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(onClick = { creating = true }) {
                    Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(4.dp)); Text(t("New", "Nueva"))
                }
                TextButton(onClick = { fromFolders = true }) {
                    Icon(Icons.Rounded.Checklist, null); Spacer(Modifier.width(4.dp)); Text(t("From folders", "Desde carpetas"))
                }
                TextButton(onClick = { importer.launch(arrayOf("audio/x-mpegurl", "audio/mpegurl", "application/vnd.apple.mpegurl", "*/*")) }) {
                    Icon(Icons.Rounded.FileDownload, null); Spacer(Modifier.width(4.dp)); Text(t("Import .m3u", "Importar .m3u"))
                }
            }
        }
        if (playlists.isEmpty()) item { EmptyMessage(t("You don't have any playlists yet", "Aún no tienes playlists")) }
        items(playlists, key = { it.name }) { p ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(p.name) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = MaterialTheme.colorScheme.primary)
                Column(
                    Modifier
                        .padding(start = 16.dp)
                        .weight(1f)
                ) {
                    Text(p.name, fontWeight = FontWeight.Medium)
                    val songs = t("${p.paths.size} songs", "${p.paths.size} canciones")
                    Text(if (p.name in follows) songs + t(" · follows folders", " · sigue carpetas") else songs, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    if (creating) {
        AlertDialog(
            onDismissRequest = { creating = false },
            title = { Text(t("New playlist", "Nueva playlist")) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(t("Name", "Nombre")) }) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    PlaylistStore.create(name); name = ""; creating = false
                }) { Text(t("Create", "Crear")) }
            },
            dismissButton = { TextButton(onClick = { creating = false }) { Text(t("Cancel", "Cancelar")) } },
        )
    }
}

@Composable
private fun PlaylistDetail(name: String, vm: PlayerViewModel, currentId: Long?, onBack: () -> Unit) {
    val playlists by PlaylistStore.playlists.collectAsState()
    val playlist: Playlist = playlists.firstOrNull { it.name == name } ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val follows by PlaylistStore.follows.collectAsState()
    val follow = follows[name]
    var confirmDelete by remember { mutableStateOf(false) }
    val songs = remember(playlist) { playlist.songs() }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
        if (uri != null) scope.launch {
            runCatching { PlaylistStore.exportM3u(context, uri, playlist) }
            Toast.makeText(context, t("Playlist exported", "Playlist exportada"), Toast.LENGTH_SHORT).show()
        }
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            ScreenHeader(
                playlist.name, t("${songs.size} songs", "${songs.size} canciones"), Icons.Rounded.KeyboardArrowDown, onBack,
                actions = {
                    IconButton(onClick = { exporter.launch("${playlist.name}.m3u") }) { Icon(Icons.Rounded.FileUpload, t("Export", "Exportar")) }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Rounded.Delete, t("Delete playlist", "Borrar playlist")) }
                },
            )
        }
        item { PlayShuffleRow({ vm.playSongs(songs) }, { vm.playSongs(songs, shuffle = true) }) }
        if (follow != null) item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary)
                val names = follow.folders.joinToString(", ") { folderDisplayName(it) }
                Text(
                    t("Adds new songs from: $names", "Añade sola lo nuevo de: $names"),
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                )
                TextButton(onClick = { PlaylistStore.unfollow(playlist.name) }) { Text(t("Stop", "Dejar de seguir")) }
            }
        }
        if (songs.isEmpty()) item { EmptyMessage(t("Empty playlist. Add songs from the ⋮ menu on each song.", "Playlist vacía. Añade canciones desde el menú ⋮ de cada canción.")) }
        itemsIndexed(songs) { i, s ->
            SongRow(
                s, vm, isCurrent = s.id == currentId, onClick = { vm.playSongs(songs, i) },
                trailing = {
                    IconButton(onClick = {
                        val idx = playlist.paths.indexOf(s.path)
                        if (idx >= 0) PlaylistStore.removeAt(playlist.name, idx)
                    }) { Icon(Icons.Rounded.Close, t("Remove", "Quitar")) }
                },
            )
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(t("Delete \"${playlist.name}\"?", "¿Borrar \"${playlist.name}\"?")) },
            text = { Text(t("The songs won't be deleted from your phone.", "Las canciones no se borran del teléfono.")) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; PlaylistStore.delete(playlist.name); onBack() }) { Text(t("Delete", "Borrar")) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(t("Cancel", "Cancelar")) } },
        )
    }
}
