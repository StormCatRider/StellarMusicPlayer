package com.stellar.musicplayer.ui.search

import com.stellar.musicplayer.data.t
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stellar.musicplayer.data.Artist
import com.stellar.musicplayer.data.AudioQualityIndex
import com.stellar.musicplayer.data.HifiFilter
import com.stellar.musicplayer.data.MusicRepository
import com.stellar.musicplayer.data.Song
import com.stellar.musicplayer.ui.PlayerViewModel
import com.stellar.musicplayer.ui.components.Artwork
import com.stellar.musicplayer.ui.components.EmptyMessage
import com.stellar.musicplayer.ui.components.HifiFilterRow
import com.stellar.musicplayer.ui.components.MiniPlayer
import com.stellar.musicplayer.ui.components.PlayShuffleRow
import com.stellar.musicplayer.ui.components.SongRow
import com.stellar.musicplayer.ui.components.TypingGuard
import com.stellar.musicplayer.ui.components.ignoreTapsWhileTyping
import com.stellar.musicplayer.ui.components.rememberEdgeSwipe
import com.stellar.musicplayer.ui.components.rememberKeyboardOpen
import com.stellar.musicplayer.ui.library.AlbumCard
import com.stellar.musicplayer.ui.library.AlbumDetail
import com.stellar.musicplayer.ui.library.ArtistDetail
import java.text.Normalizer

/** Quita acentos y mayúsculas para buscar "cancion" y encontrar "Canción". */
private fun norm(s: String): String =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

/**
 * Búsqueda global: canciones, álbumes y artistas (sin acentos ni mayúsculas).
 * Álbumes y artistas se abren aquí mismo; atrás regresa a los resultados.
 * Con el filtro Hi-Fi puesto y sin escribir nada, salen todas las canciones de esa calidad.
 * [isTop]: false si hay otra capa encima (canción, coche), para no robarle el botón atrás.
 */
@Composable
fun SearchScreen(vm: PlayerViewModel, isTop: Boolean, onBack: () -> Unit, onOpenPlayer: () -> Unit) {
    val lib by MusicRepository.library.collectAsState()
    val player by vm.state.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var hifi by rememberSaveable { mutableStateOf<HifiFilter?>(null) }
    val quality by AudioQualityIndex.state.collectAsState()
    var openAlbum by rememberSaveable { mutableStateOf<Long?>(null) }
    var openArtist by rememberSaveable { mutableStateOf<String?>(null) }
    val guard = remember { TypingGuard(initialMs = 800) }
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    // Solo al abrir: si se regresa a una búsqueda ya hecha, no sacar el teclado
    LaunchedEffect(Unit) { if (query.isEmpty() && hifi == null) runCatching { focus.requestFocus() } }

    val q = remember(query) { norm(query.trim()) }
    // Al cambiar el texto, volver arriba (si no, la lista se queda a la mitad)
    var scrolledFor by rememberSaveable { mutableStateOf("|null") }
    LaunchedEffect(q, hifi) {
        val now = "$q|$hifi"
        if (now != scrolledFor) {
            scrolledFor = now
            listState.scrollToItem(0)
        }
    }
    val words = remember(q) { q.split(' ').filter { it.isNotBlank() } }
    fun matches(text: String) = words.isNotEmpty() && words.all { norm(text).contains(it) }

    // Sin filtro no cambia mientras se revisan los archivos, para no rehacer las listas
    val byId = if (hifi != null) quality.byId else emptyMap()
    fun passes(song: Song) = hifi?.accepts(byId[song.id]) ?: true

    val songs = remember(lib, words, hifi, byId) {
        when {
            hifi != null -> lib.songs.filter { passes(it) && (words.isEmpty() || matches("${it.title} ${it.artist} ${it.album}")) }
            words.isEmpty() -> emptyList()
            else -> lib.songs.filter { matches("${it.title} ${it.artist} ${it.album}") }.take(100)
        }
    }
    // Con filtro, solo los que tienen al menos una canción de esa calidad
    val albums = remember(lib, words, hifi, byId) {
        if (words.isEmpty()) emptyList() else lib.albums.filter { matches("${it.title} ${it.artist}") && it.songs.any(::passes) }.take(20)
    }
    val artists = remember(lib, words, hifi, byId) {
        if (words.isEmpty()) emptyList() else lib.artists.filter { matches(it.name) && it.songs.any(::passes) }.take(20)
    }

    // Detalle abierto desde los resultados (el álbum puede abrirse desde el artista)
    val album = openAlbum?.let { id -> lib.albums.firstOrNull { it.id == id } }
    val artist = openArtist?.let { name -> lib.artists.firstOrNull { it.name == name } }
    val closeDetail: () -> Unit = {
        if (openAlbum != null) {
            openAlbum = null
        } else {
            openArtist = null
        }
    }
    BackHandler(enabled = isTop && (album != null || artist != null)) { closeDetail() }

    val hideKeyboard = { focusManager.clearFocus(); keyboard?.hide(); Unit }
    val keyboardOpen = rememberKeyboardOpen()

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .imePadding()
    ) {
        if (album != null || artist != null) {
            Box(
                Modifier
                    .weight(1f)
                    .nestedScroll(rememberEdgeSwipe(onPullDownAtTop = closeDetail))
            ) {
                if (album != null) {
                    AlbumDetail(album, vm, player.song?.id, closeDetail)
                } else if (artist != null) {
                    val artistAlbums = remember(lib, artist) {
                        lib.albums.filter { a -> a.songs.any { it.artist == artist.name } }
                    }
                    ArtistDetail(artist.name, artistAlbums, artist.songs, vm, player.song?.id, closeDetail) { openAlbum = it.id }
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, t("Back", "Volver")) }
                OutlinedTextField(
                    value = query,
                    onValueChange = { guard.onType(); query = it },
                    placeholder = { Text(t("Song, artist or album", "Canción, artista o álbum")) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, t("Clear", "Borrar")) }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { hideKeyboard() }),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                        .focusRequester(focus),
                )
            }
            HifiFilterRow(hifi, onSelect = { hideKeyboard(); hifi = if (hifi == it) null else it })

            LazyColumn(
                Modifier
                    .weight(1f)
                    .ignoreTapsWhileTyping(guard),
                state = listState,
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                when {
                    hifi != null && songs.isEmpty() && albums.isEmpty() && artists.isEmpty() -> item {
                        EmptyMessage(
                            when {
                                quality.working -> t("Looking for songs…", "Buscando canciones…")
                                words.isEmpty() -> t("You don't have songs of this quality", "No tienes canciones de esta calidad")
                                else -> t("Nothing found for \"$query\" in this quality", "No encontré nada con \"$query\" en esta calidad")
                            }
                        )
                    }
                    words.isEmpty() && hifi == null -> item { EmptyMessage(t("Type to search your ${lib.songs.size} songs", "Escribe para buscar en tus ${lib.songs.size} canciones")) }
                    songs.isEmpty() && albums.isEmpty() && artists.isEmpty() ->
                        item { EmptyMessage(t("Nothing found for \"$query\"", "No encontré nada con \"$query\"")) }
                }

                // Álbumes primero: así se ven aunque el teclado esté abierto
                if (albums.isNotEmpty()) {
                    item { Section(t("Albums", "Álbumes")) }
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(albums, key = { it.id }) { a ->
                                AlbumCard(a, Modifier.width(130.dp)) { hideKeyboard(); openAlbum = a.id }
                            }
                        }
                    }
                }
                if (artists.isNotEmpty()) {
                    item { Section(t("Artists", "Artistas")) }
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(artists, key = { it.name }) { a -> ArtistChip(a) { hideKeyboard(); openArtist = a.name } }
                        }
                    }
                }
                if (songs.isNotEmpty()) {
                    item { Section(t("Songs (${songs.size})", "Canciones (${songs.size})")) }
                    if (hifi != null) item {
                        PlayShuffleRow(
                            { hideKeyboard(); vm.playSongs(songs) },
                            { hideKeyboard(); vm.playSongs(songs, shuffle = true) },
                        )
                    }
                    itemsIndexed(songs, key = { _, s -> s.id }) { i, s ->
                        SongRow(
                            s, vm, isCurrent = s.id == player.song?.id,
                            onClick = { hideKeyboard(); vm.playSongs(songs, i); onOpenPlayer() },
                        )
                    }
                }
            }
        }
        // Con el teclado abierto no se muestra: quedaba justo detrás de las teclas
        if (!keyboardOpen) {
            Box(Modifier.ignoreTapsWhileTyping(guard)) { MiniPlayer(vm, onOpen = { hideKeyboard(); onOpenPlayer() }) }
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
    )
}

@Composable
private fun ArtistChip(artist: Artist, onClick: () -> Unit) {
    Column(
        Modifier
            .width(96.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Artwork(artist.songs.firstOrNull(), Modifier.size(80.dp), sizePx = 192, corner = 40.dp)
        Text(artist.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Person, null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(" ${artist.songs.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
