package com.stellar.musicplayer.ui.home

import com.stellar.musicplayer.data.t
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stellar.musicplayer.R
import com.stellar.musicplayer.ui.theme.themedLogo
import com.stellar.musicplayer.data.Album
import com.stellar.musicplayer.data.MixEngine
import com.stellar.musicplayer.data.Mix
import com.stellar.musicplayer.data.MusicRepository
import com.stellar.musicplayer.data.Song
import com.stellar.musicplayer.data.StatsDb
import com.stellar.musicplayer.data.TasteStore
import com.stellar.musicplayer.ui.Pane
import com.stellar.musicplayer.ui.PlayerViewModel
import com.stellar.musicplayer.ui.components.Artwork
import com.stellar.musicplayer.ui.components.MiniPlayer
import com.stellar.musicplayer.ui.components.horizontalSwipe
import com.stellar.musicplayer.ui.components.musicBackground
import com.stellar.musicplayer.ui.components.rememberCoverInfo
import com.stellar.musicplayer.ui.components.rememberEdgeSwipe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Inicio: el centro de la cruz.
 * ↑ (al llegar abajo) Biblioteca · ↓ (al llegar arriba) Sonido · ← Cola · → Favoritos
 */
@Composable
fun HomeScreen(
    vm: PlayerViewModel,
    onNavigate: (Pane) -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenYearSummary: () -> Unit,
    onOpenCar: () -> Unit,
    onOpenMix: (Mix) -> Unit,
    onOpenSearch: () -> Unit = {},
) {
    val lib by MusicRepository.library.collectAsState()
    val player by vm.state.collectAsState()
    val statsVersion by StatsDb.version.collectAsState()
    val taste by TasteStore.prefsFlow.collectAsState()
    val coverInfo = rememberCoverInfo(player.song)
    val tint = coverInfo?.tint

    val mixes by produceState(emptyList<Mix>(), lib, taste, LocalDate.now()) { value = MixEngine.mixes() }
    val recent by produceState(emptyList<Song>(), lib, statsVersion) {
        value = withContext(Dispatchers.IO) { StatsDb.recentPaths(15).mapNotNull { MusicRepository.songByPath(it) } }
    }
    val weekMinutes by produceState(0L, statsVersion) {
        value = withContext(Dispatchers.IO) {
            val from = LocalDate.now().minusDays(6).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            StatsDb.events(from).filter { !it.skipped }.sumOf { it.listenedMs } / 60_000
        }
    }
    val recentAlbums = remember(lib) { lib.albums.sortedByDescending { a -> a.songs.maxOf { it.dateAdded } }.take(12) }

    val edgeSwipe = rememberEdgeSwipe(
        onPullDownAtTop = { onNavigate(Pane.SOUND) },
        onPushUpAtBottom = { onNavigate(Pane.LIBRARY) },
    )

    Column(
        Modifier
            .fillMaxSize()
            .musicBackground(tint, info = coverInfo)
            .horizontalSwipe(onSwipeLeft = { onNavigate(Pane.QUEUE) }, onSwipeRight = { onNavigate(Pane.FAVORITES) })
            .systemBarsPadding()
    ) {
        // Barra superior
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painterResource(themedLogo()), null,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp)),
            )
            Column(
                Modifier
                    .padding(start = 10.dp)
                    .weight(1f)
            ) {
                Text(greeting(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    t("${lib.songs.size} songs", "${lib.songs.size} canciones"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onOpenSearch) { Icon(Icons.Rounded.Search, t("Search", "Buscar")) }
            IconButton(onClick = onOpenStats) { Icon(Icons.Rounded.BarChart, t("Stats", "Estadísticas")) }
            IconButton(onClick = onOpenCar) { Icon(Icons.Rounded.DirectionsCar, t("Car mode", "Modo coche")) }
            IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Settings, t("Settings", "Ajustes")) }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .nestedScroll(edgeSwipe),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            // Botón grande de aleatorio
            item {
                ShuffleCard(
                    count = lib.songs.size,
                    onShuffle = {
                        vm.playSongs(lib.songs, shuffle = true)
                        onOpenPlayer()
                    },
                )
            }

            // Accesos de la cruz
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QuickTile(t("Library", "Biblioteca"), Icons.Rounded.LibraryMusic, Modifier.weight(1f)) { onNavigate(Pane.LIBRARY) }
                    QuickTile(t("Favorites", "Favoritos"), Icons.Rounded.Favorite, Modifier.weight(1f)) { onNavigate(Pane.FAVORITES) }
                    QuickTile(t("Queue", "Cola"), Icons.AutoMirrored.Rounded.QueueMusic, Modifier.weight(1f)) { onNavigate(Pane.QUEUE) }
                    QuickTile(t("Sound", "Sonido"), Icons.Rounded.Equalizer, Modifier.weight(1f)) { onNavigate(Pane.SOUND) }
                }
            }

            // Mezclas del día
            if (mixes.isNotEmpty()) {
                item { SectionTitle(t("Your mixes of the day", "Tus mezclas del día"), t("Refreshed daily · 😺 more · 😾 less", "Se renuevan cada día · 😺 más · 😾 menos")) }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(mixes, key = { it.id }) { mix -> MixCard(mix) { onOpenMix(mix) } }
                    }
                }
            }

            // Continuar escuchando
            if (recent.isNotEmpty()) {
                item { SectionTitle(t("Recently played", "Escuchado recientemente")) }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(recent, key = { it.id }) { s ->
                            SongCard(s) {
                                vm.playSongs(recent, recent.indexOf(s))
                                onOpenPlayer()
                            }
                        }
                    }
                }
            }

            // Agregados recientemente
            if (recentAlbums.isNotEmpty()) {
                item { SectionTitle(t("Recently added", "Agregados recientemente")) }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(recentAlbums, key = { it.id }) { a ->
                            AlbumCard(a) {
                                vm.playSongs(a.songs)
                                onOpenPlayer()
                            }
                        }
                    }
                }
            }

            // Estadísticas
            item {
                SectionTitle(t("Your music in numbers", "Tu música en números"))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    InfoTile("$weekMinutes min", t("listened this week", "escuchados esta semana"), Modifier.weight(1f), onOpenStats)
                    InfoTile(t("My ${LocalDate.now().year}", "Mi ${LocalDate.now().year}"), t("your year on Stellar", "tu año en Stellar"), Modifier.weight(1f), onOpenYearSummary)
                }
            }

            item {
                Text(
                    t("↓ at top: Sound · ↑ at bottom: Library · ← Queue · → Favorites", "↓ arriba: Sonido · ↑ al final: Biblioteca · ← Cola · → Favoritos"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp),
                )
            }
        }
        MiniPlayer(vm, onOpen = onOpenPlayer)
    }
}

private fun greeting(): String = when (LocalTime.now().hour) {
    in 5..11 -> t("Good morning", "Buenos días")
    in 12..18 -> t("Good afternoon", "Buenas tardes")
    else -> t("Good evening", "Buenas noches")
}

@Composable
private fun ShuffleCard(count: Int, onShuffle: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .padding(12.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(scheme.primary, scheme.secondary)))
            .clickable(onClick = onShuffle)
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t("Shuffle", "Aleatorio"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, color = scheme.onPrimary)
                Text(t("All your music · $count songs", "Toda tu música · $count canciones"), color = scheme.onPrimary.copy(alpha = 0.85f))
            }
            Surface(shape = RoundedCornerShape(50), color = scheme.onPrimary.copy(alpha = 0.2f)) {
                Icon(Icons.Rounded.Shuffle, t("Shuffle", "Aleatorio"), tint = scheme.onPrimary, modifier = Modifier.padding(14.dp).size(36.dp))
            }
        }
    }
}

@Composable
private fun QuickTile(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String? = null) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MixCard(mix: Mix, onClick: () -> Unit) {
    val color = Color.hsv(mix.hue * 360f, 0.65f, 0.75f)
    Column(
        Modifier
            .width(160.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
        ) {
            Artwork(mix.songs.firstOrNull(), Modifier.fillMaxSize(), sizePx = 384, corner = 14.dp)
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, color.copy(alpha = 0.92f))))
            )
            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    mix.title, color = Color.White, fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f),
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
            }
        }
        Text(
            mix.subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun SongCard(song: Song, onClick: () -> Unit) {
    Column(
        Modifier
            .width(120.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Artwork(song, Modifier.fillMaxWidth().aspectRatio(1f), sizePx = 256, corner = 10.dp)
        Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        Text(
            song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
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
private fun InfoTile(big: String, small: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Text(big, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
        Text(small, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
