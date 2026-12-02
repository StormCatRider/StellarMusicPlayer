package com.stellar.musicplayer.ui.car

import com.stellar.musicplayer.data.t
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stellar.musicplayer.data.MusicRepository
import com.stellar.musicplayer.ui.PlayerViewModel
import com.stellar.musicplayer.ui.components.Artwork
import com.stellar.musicplayer.ui.components.horizontalSwipe
import com.stellar.musicplayer.ui.components.musicBackground
import com.stellar.musicplayer.ui.components.rememberCoverInfo

/**
 * Modo coche: botones gigantes, la pantalla no se apaga.
 * Deslizar a los lados cambia de canción.
 */
@Composable
fun CarModeScreen(vm: PlayerViewModel, onExit: () -> Unit) {
    val state by vm.state.collectAsState()
    val song = state.song
    val coverInfo = rememberCoverInfo(song)
    val tint = coverInfo?.tint
    val scheme = MaterialTheme.colorScheme
    val view = LocalView.current

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    Box(
        Modifier
            .fillMaxSize()
            .musicBackground(tint, info = coverInfo)
            .horizontalSwipe(onSwipeLeft = vm::next, onSwipeRight = vm::previous)
            .systemBarsPadding()
            .padding(20.dp)
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.DirectionsCar, null, tint = scheme.primary)
                Text(t("  Car mode", "  Modo coche"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                FilledTonalIconButton(onClick = onExit, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Rounded.Close, t("Exit car mode", "Salir del modo coche"), modifier = Modifier.size(32.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            Artwork(
                song,
                Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth(0.8f)
                    .aspectRatio(1f),
                sizePx = 768,
                corner = 20.dp,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                song?.title ?: t("Nothing playing", "Nada sonando"), fontSize = 30.sp, fontWeight = FontWeight.Black,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            )
            Text(
                song?.artist ?: "", fontSize = 20.sp, color = scheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(16.dp))
            val progress = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp),
            )
            Spacer(Modifier.height(24.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(onClick = vm::previous, modifier = Modifier.size(88.dp)) {
                    Icon(Icons.Rounded.SkipPrevious, t("Previous", "Anterior"), modifier = Modifier.size(56.dp))
                }
                FilledIconButton(
                    onClick = vm::playPause,
                    modifier = Modifier.size(120.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = scheme.primary),
                ) {
                    Icon(
                        if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        t("Play/pause", "Reproducir/pausar"), modifier = Modifier.size(80.dp),
                    )
                }
                FilledTonalIconButton(onClick = vm::next, modifier = Modifier.size(88.dp)) {
                    Icon(Icons.Rounded.SkipNext, t("Next", "Siguiente"), modifier = Modifier.size(56.dp))
                }
            }
            Spacer(Modifier.height(20.dp))
            IconButton(
                onClick = { vm.playSongs(MusicRepository.library.value.songs, shuffle = true) },
                modifier = Modifier.size(64.dp),
            ) { Icon(Icons.Rounded.Shuffle, t("Shuffle all", "Todo aleatorio"), modifier = Modifier.size(40.dp)) }
            Spacer(Modifier.width(1.dp))
        }
    }
}
