package com.stellar.musicplayer.ui.player

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import androidx.palette.graphics.Palette
import com.stellar.musicplayer.R
import com.stellar.musicplayer.data.Lyrics
import com.stellar.musicplayer.data.LyricsLoader
import com.stellar.musicplayer.data.MusicRepository
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.data.Song
import com.stellar.musicplayer.data.TrackInfoReader
import com.stellar.musicplayer.data.TrackTechInfo
import com.stellar.musicplayer.data.formatDuration
import com.stellar.musicplayer.ui.Pane
import com.stellar.musicplayer.ui.PlayerViewModel
import com.stellar.musicplayer.ui.components.AddToPlaylistDialog
import com.stellar.musicplayer.ui.components.Artwork
import com.stellar.musicplayer.ui.components.HiResBadge
import com.stellar.musicplayer.ui.components.rememberArtworkBitmap
import com.stellar.musicplayer.ui.theme.LocalStellarPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max

/**
 * Pantalla central de reproducción.
 * Navegación en cruz tipo Walkman: ↑ Biblioteca · ↓ Sonido · ← Cola · → Favoritos.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerScreen(
    vm: PlayerViewModel,
    onNavigate: (Pane) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by vm.state.collectAsState()
    val settings by SettingsStore.state.collectAsState()
    val palette = LocalStellarPalette.current
    val scheme = MaterialTheme.colorScheme
    val song = state.song
    val navigate by rememberUpdatedState(onNavigate)

    // Color de fondo tomado de la portada
    val art = rememberArtworkBitmap(song, 768)
    val tint by produceState<Color?>(null, art, palette.isDark) {
        value = art?.let { bmp ->
            withContext(Dispatchers.Default) {
                val p = Palette.from(bmp).maximumColorCount(16).generate()
                val sw = if (palette.isDark) p.darkVibrantSwatch ?: p.darkMutedSwatch ?: p.dominantSwatch
                else p.lightVibrantSwatch ?: p.lightMutedSwatch ?: p.dominantSwatch
                sw?.rgb?.let { Color(it) }
            }
        }
    }
    val topColor by animateColorAsState(
        targetValue = if (settings.coverTint && tint != null) tint!! else scheme.background,
        animationSpec = tween(700),
        label = "tint",
    )

    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var playlistDialog by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(0f to topColor, 0.8f to scheme.background))
            .pointerInput(Unit) {
                var total = Offset.Zero
                detectDragGestures(
                    onDragStart = { total = Offset.Zero },
                    onDragEnd = {
                        val t = 72.dp.toPx()
                        if (abs(total.x) > abs(total.y)) {
                            if (total.x < -t) navigate(Pane.QUEUE) else if (total.x > t) navigate(Pane.FAVORITES)
                        } else {
                            if (total.y < -t) navigate(Pane.LIBRARY) else if (total.y > t) navigate(Pane.SOUND)
                        }
                    },
                ) { change, drag ->
                    change.consume()
                    total += drag
                }
            }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            // Barra superior
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onNavigate(Pane.LIBRARY) }) { Icon(Icons.Rounded.LibraryMusic, "Biblioteca") }
                IconButton(onClick = { onNavigate(Pane.SOUND) }) { Icon(Icons.Rounded.Equalizer, "Sonido") }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { onNavigate(Pane.FAVORITES) }) { Icon(Icons.Rounded.Favorite, "Favoritos") }
                IconButton(onClick = { onNavigate(Pane.QUEUE) }) { Icon(Icons.AutoMirrored.Rounded.QueueMusic, "Cola") }
                IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Settings, "Ajustes") }
            }

            if (song == null) {
                EmptyPlayer(
                    onLibrary = { onNavigate(Pane.LIBRARY) },
                    onShuffleAll = { vm.playSongs(MusicRepository.library.value.songs, shuffle = true) },
                    modifier = Modifier.weight(1f),
                )
                SwipeHints()
                return@Column
            }

            if (settings.showTechInfo) TechInfoRow(song)

            // Portada o letra
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(showLyrics, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "lyrics") { lyricsOn ->
                    if (lyricsOn) {
                        LyricsView(song, state.positionMs, onSeek = vm::seekTo)
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Artwork(
                                song,
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .shadow(24.dp, RoundedCornerShape(12.dp))
                                    .clickable { showLyrics = true },
                                sizePx = 1024,
                                corner = 12.dp,
                            )
                        }
                    }
                }
            }

            // Título y artista
            Text(
                song.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.basicMarquee(),
            )
            Text(
                "${song.artist}  ·  ${song.album}",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            // Acciones secundarias
            val fav = song.path in settings.favorites
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${state.queueIndex + 1} / ${state.queueSize}",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { SettingsStore.toggleFavorite(song) }) {
                    Icon(
                        if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorito",
                        tint = if (fav) scheme.primary else scheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { showLyrics = !showLyrics }) {
                    Icon(Icons.Rounded.Lyrics, "Letra", tint = if (showLyrics) scheme.primary else scheme.onSurfaceVariant)
                }
                IconButton(onClick = { playlistDialog = true }) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, "Añadir a playlist", tint = scheme.onSurfaceVariant)
                }
            }

            // Barra de progreso
            SeekBar(state.positionMs, state.durationMs, onSeek = vm::seekTo)

            // Controles
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = vm::toggleShuffle) {
                    Icon(Icons.Rounded.Shuffle, "Aleatorio", tint = if (state.shuffle) scheme.primary else scheme.onSurfaceVariant)
                }
                IconButton(onClick = vm::previous, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Rounded.SkipPrevious, "Anterior", modifier = Modifier.size(38.dp))
                }
                FilledIconButton(
                    onClick = vm::playPause,
                    modifier = Modifier.size(76.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = scheme.primary),
                ) {
                    Icon(
                        if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        "Reproducir/pausar",
                        modifier = Modifier.size(42.dp),
                    )
                }
                IconButton(onClick = vm::next, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Rounded.SkipNext, "Siguiente", modifier = Modifier.size(38.dp))
                }
                IconButton(onClick = vm::cycleRepeat) {
                    Icon(
                        if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        "Repetir",
                        tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) scheme.primary else scheme.onSurfaceVariant,
                    )
                }
            }
            SwipeHints()
        }
    }

    if (playlistDialog && song != null) AddToPlaylistDialog(listOf(song)) { playlistDialog = false }
}

@Composable
private fun TechInfoRow(song: Song) {
    val context = LocalContext.current
    val info by produceState<TrackTechInfo?>(null, song.id) { value = TrackInfoReader.read(context, song) }
    Row(
        Modifier
            .fillMaxWidth()
            .height(28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        info?.let { i ->
            if (i.isHiRes) {
                HiResBadge()
                Spacer(Modifier.width(8.dp))
            }
            Text(
                i.label(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SeekBar(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf(0f) }
    val progress = if (durationMs > 0) positionMs.toFloat() / durationMs else 0f
    Column {
        Slider(
            value = if (dragging) dragValue else progress.coerceIn(0f, 1f),
            onValueChange = { dragging = true; dragValue = it },
            onValueChangeFinished = {
                onSeek((dragValue * durationMs).toLong())
                dragging = false
            },
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
            ),
        )
        Row(Modifier.fillMaxWidth()) {
            val shown = if (dragging) (dragValue * durationMs).toLong() else positionMs
            Text(formatDuration(shown), style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.weight(1f))
            Text(formatDuration(durationMs), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun SwipeHints() {
    Text(
        "↑ Biblioteca   ↓ Sonido   ← Cola   → Favoritos",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp, top = 4.dp),
    )
}

@Composable
private fun EmptyPlayer(onLibrary: () -> Unit, onShuffleAll: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painterResource(R.drawable.stellar_vinyl_cat),
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth(0.7f)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(28.dp)),
        )
        Spacer(Modifier.height(24.dp))
        Text("Nada sonando todavía", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            "Desliza hacia arriba para abrir tu biblioteca",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onLibrary) { Text("Biblioteca") }
            Button(onClick = onShuffleAll) {
                Icon(Icons.Rounded.Shuffle, null)
                Spacer(Modifier.width(6.dp))
                Text("Todo aleatorio")
            }
        }
    }
}

/** Letra sincronizada (.lrc): resalta la línea actual y permite tocar una línea para saltar. */
@Composable
private fun LyricsView(song: Song, positionMs: Long, onSeek: (Long) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var canRead by remember { mutableStateOf(LyricsLoader.canReadFiles()) }
    var reloadKey by remember { mutableIntStateOf(0) }

    // Al volver de Ajustes de Android, revisar otra vez el permiso
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val now = LyricsLoader.canReadFiles()
            if (now != canRead) {
                canRead = now
                reloadKey++
            }
        }
    }

    val lyrics by produceState<Lyrics?>(null, song.id, reloadKey) { value = LyricsLoader.load(song) }
    val scheme = MaterialTheme.colorScheme

    when {
        !canRead -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "Para leer letras .lrc junto a tus canciones, Stellar necesita acceso a los archivos.",
                textAlign = TextAlign.Center,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = {
                if (Build.VERSION.SDK_INT >= 30) {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                            .setData(Uri.parse("package:${context.packageName}"))
                    )
                }
            }) { Text("Permitir acceso") }
        }

        lyrics == null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.Star, null, tint = scheme.primary)
            Spacer(Modifier.height(8.dp))
            Text(
                "No hay letra para esta canción.\nColoca un archivo .lrc con el mismo nombre junto al audio.",
                textAlign = TextAlign.Center,
                color = scheme.onSurfaceVariant,
            )
        }

        else -> {
            val l = lyrics!!
            val current = l.indexAt(positionMs)
            val listState = rememberLazyListState()
            LaunchedEffect(current) {
                if (current >= 0) listState.animateScrollToItem(max(0, current - 3))
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 24.dp),
            ) {
                itemsIndexed(l.lines) { i, line ->
                    val active = i == current
                    Text(
                        line.text.ifEmpty { "♪" },
                        style = if (active) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        color = when {
                            !l.synced -> scheme.onBackground
                            active -> scheme.primary
                            else -> scheme.onSurfaceVariant.copy(alpha = 0.75f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = l.synced && line.timeMs >= 0) { onSeek(line.timeMs) }
                            .padding(vertical = 6.dp),
                    )
                }
            }
        }
    }
}
