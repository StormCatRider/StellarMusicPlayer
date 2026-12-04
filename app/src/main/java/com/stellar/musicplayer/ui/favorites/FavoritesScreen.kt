package com.stellar.musicplayer.ui.favorites

import com.stellar.musicplayer.data.t
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.stellar.musicplayer.data.MusicRepository
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.ui.PlayerViewModel
import com.stellar.musicplayer.ui.components.EmptyMessage
import com.stellar.musicplayer.ui.components.MiniPlayer
import com.stellar.musicplayer.ui.components.PlayShuffleRow
import com.stellar.musicplayer.ui.components.ScreenHeader
import com.stellar.musicplayer.ui.components.SongRow

/** Favoritos (se abre deslizando a la derecha). */
@Composable
fun FavoritesScreen(vm: PlayerViewModel, onBack: () -> Unit, onOpenPlayer: () -> Unit = onBack) {
    val settings by SettingsStore.state.collectAsState()
    val lib by MusicRepository.library.collectAsState()
    val player by vm.state.collectAsState()
    val songs = remember(settings.favorites, lib) {
        settings.favorites.mapNotNull { MusicRepository.songByPath(it) }.sortedBy { it.title.lowercase() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        ScreenHeader(
            title = t("Favorites", "Favoritos"),
            subtitle = t("${songs.size} songs", "${songs.size} canciones"),
            backIcon = Icons.AutoMirrored.Rounded.ArrowForward,
            onBack = onBack,
        )
        if (songs.isEmpty()) {
            EmptyMessage(t("Tap the ♥ on a song to save it here", "Toca el ♥ en una canción para guardarla aquí"), Modifier.weight(1f))
        } else {
            LazyColumn(Modifier.weight(1f)) {
                item { PlayShuffleRow({ vm.playSongs(songs) }, { vm.playSongs(songs, shuffle = true) }) }
                itemsIndexed(songs, key = { _, s -> s.id }) { i, s ->
                    SongRow(
                        s, vm, isCurrent = s.id == player.song?.id,
                        onClick = { vm.playSongs(songs, i) },
                        trailing = {
                            IconButton(onClick = { SettingsStore.toggleFavorite(s) }) {
                                Icon(Icons.Rounded.Favorite, t("Remove from favorites", "Quitar de favoritos"), tint = MaterialTheme.colorScheme.primary)
                            }
                        },
                    )
                }
            }
        }
        MiniPlayer(vm, onOpen = onOpenPlayer)
    }
}
