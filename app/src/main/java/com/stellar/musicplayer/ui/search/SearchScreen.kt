package com.stellar.musicplayer.ui.search

import com.stellar.musicplayer.data.t
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stellar.musicplayer.data.Album
import com.stellar.musicplayer.data.Artist
import com.stellar.musicplayer.data.MusicRepository
import com.stellar.musicplayer.ui.PlayerViewModel
import com.stellar.musicplayer.ui.components.Artwork
import com.stellar.musicplayer.ui.components.EmptyMessage
import com.stellar.musicplayer.ui.components.MiniPlayer
import com.stellar.musicplayer.ui.components.SongRow
import java.text.Normalizer

/** Quita acentos y mayúsculas para buscar "cancion" y encontrar "Canción". */
private fun norm(s: String): String =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

/** Búsqueda global: canciones, álbumes y artistas (sin acentos ni mayúsculas). */
@Composable
fun SearchScreen(vm: PlayerViewModel, onBack: () -> Unit, onOpenPlayer: () -> Unit) {
    val lib by MusicRepository.library.collectAsState()
    val player by vm.state.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    val q = remember(query) { norm(query.trim()) }
    val words = remember(q) { q.split(' ').filter { it.isNotBlank() } }
    fun matches(text: String) = words.isNotEmpty() && words.all { norm(text).contains(it) }

    val songs = remember(lib, words) {
        if (words.isEmpty()) emptyList()
        else lib.songs.filter { matches("${it.title} ${it.artist} ${it.album}") }.take(100)
    }
    val albums = remember(lib, words) {
        if (words.isEmpty()) emptyList() else lib.albums.filter { matches("${it.title} ${it.artist}") }.take(20)
    }
    val artists = remember(lib, words) {
        if (words.isEmpty()) emptyList() else lib.artists.filter { matches(it.name) }.take(20)
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, t("Back", "Volver")) }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(t("Song, artist or album", "Canción, artista o álbum")) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, t("Clear", "Borrar")) }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
                    .focusRequester(focus),
            )
        }

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp)) {
            when {
                words.isEmpty() -> item { EmptyMessage(t("Type to search your ${lib.songs.size} songs", "Escribe para buscar en tus ${lib.songs.size} canciones")) }
                songs.isEmpty() && albums.isEmpty() && artists.isEmpty() ->
                    item { EmptyMessage(t("Nothing found for \"$query\"", "No encontré nada con \"$query\"")) }
            }

            if (artists.isNotEmpty()) {
                item { Section(t("Artists", "Artistas")) }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(artists, key = { it.name }) { a -> ArtistChip(a) { vm.playSongs(a.songs, shuffle = true); onOpenPlayer() } }
                    }
                }
            }
            if (albums.isNotEmpty()) {
                item { Section(t("Albums", "Álbumes")) }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(albums, key = { it.id }) { a -> AlbumCard(a) { vm.playSongs(a.songs); onOpenPlayer() } }
                    }
                }
            }
            if (songs.isNotEmpty()) {
                item { Section(t("Songs (${songs.size})", "Canciones (${songs.size})")) }
                itemsIndexed(songs, key = { _, s -> s.id }) { i, s ->
                    SongRow(
                        s, vm, isCurrent = s.id == player.song?.id,
                        onClick = { vm.playSongs(songs, i); onOpenPlayer() },
                        marqueeTitle = true,
                    )
                }
            }
        }
        MiniPlayer(vm, onOpen = onOpenPlayer)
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
private fun AlbumCard(album: Album, onClick: () -> Unit) {
    Column(
        Modifier
            .width(130.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Artwork(album.songs.firstOrNull(), Modifier.fillMaxWidth().aspectRatio(1f), sizePx = 256, corner = 10.dp)
        Text(album.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        Text(
            album.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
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
