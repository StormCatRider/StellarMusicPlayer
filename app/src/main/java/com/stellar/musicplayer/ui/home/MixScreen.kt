package com.stellar.musicplayer.ui.home

import com.stellar.musicplayer.data.t
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.stellar.musicplayer.data.Mix
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.data.TasteStore
import com.stellar.musicplayer.ui.PlayerViewModel
import com.stellar.musicplayer.ui.components.MiniPlayer
import com.stellar.musicplayer.ui.components.PlayShuffleRow
import com.stellar.musicplayer.ui.components.ScreenHeader
import com.stellar.musicplayer.ui.components.SongRow

/** Canciones de una mezcla del día. Los gatos indican tus preferencias. */
@Composable
fun MixScreen(mix: Mix, vm: PlayerViewModel, onBack: () -> Unit, onOpenPlayer: () -> Unit) {
    val player by vm.state.collectAsState()
    val taste by TasteStore.prefsFlow.collectAsState()
    val showReasons = SettingsStore.state.collectAsState().value.showMixReasons
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
    ) {
        ScreenHeader(mix.title, t("${mix.songs.size} songs · ${mix.subtitle}", "${mix.songs.size} canciones · ${mix.subtitle}"), Icons.AutoMirrored.Rounded.ArrowBack, onBack)
        LazyColumn(Modifier.weight(1f)) {
            item {
                PlayShuffleRow(
                    { vm.playSongs(mix.songs); onOpenPlayer() },
                    { vm.playSongs(mix.songs, shuffle = true); onOpenPlayer() },
                )
            }
            itemsIndexed(mix.songs, key = { _, s -> s.id }) { i, s ->
                SongRow(
                    s, vm, isCurrent = s.id == player.song?.id,
                    onClick = { vm.playSongs(mix.songs, i); onOpenPlayer() },
                    note = if (showReasons) mix.reasons[s.id]?.let { t("Why? $it", "¿Por qué? $it") } else null,
                    trailing = {
                        val pref = taste[s.path] ?: TasteStore.NORMAL
                        if (pref != TasteStore.NORMAL) {
                            Box(Modifier.padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                                Text(TasteStore.label(pref), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    },
                )
            }
        }
        MiniPlayer(vm, onOpen = onOpenPlayer)
    }
}
