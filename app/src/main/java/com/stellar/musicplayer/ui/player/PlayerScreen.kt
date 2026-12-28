package com.stellar.musicplayer.ui.player

import com.stellar.musicplayer.data.t
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistAddCheck
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import com.stellar.musicplayer.data.Lyrics
import com.stellar.musicplayer.data.LyricsLoader
import com.stellar.musicplayer.data.PlaylistStore
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.data.Song
import com.stellar.musicplayer.data.TasteStore
import com.stellar.musicplayer.data.TrackInfoReader
import com.stellar.musicplayer.data.TrackTechInfo
import com.stellar.musicplayer.playback.OutputInfo
import com.stellar.musicplayer.ui.Pane
import com.stellar.musicplayer.ui.PlayerViewModel
import com.stellar.musicplayer.ui.components.AddToPlaylistDialog
import com.stellar.musicplayer.ui.components.Artwork
import com.stellar.musicplayer.ui.components.HiResBadge
import com.stellar.musicplayer.ui.components.SongSeekBar
import com.stellar.musicplayer.ui.components.adaptiveHalo
import com.stellar.musicplayer.ui.components.adaptiveOn
import com.stellar.musicplayer.ui.components.musicBackground
import com.stellar.musicplayer.ui.components.rememberCoverInfo
import com.stellar.musicplayer.ui.components.rememberGlowTint
import com.stellar.musicplayer.ui.components.rememberWaveform
import com.stellar.musicplayer.ui.lyrics.LyricsEditorDialog
import com.stellar.musicplayer.ui.tags.TagEditorDialog
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/**
 * Pantalla de reproducción (se abre desde el mini reproductor).
 * Gestos en cruz: ← Cola · → Favoritos · ↑ Biblioteca · ↓ Inicio.
 * Las canciones se cambian solo con los botones.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerScreen(
    vm: PlayerViewModel,
    onClose: () -> Unit,
    onNavigate: (Pane) -> Unit,
) {
    val state by vm.state.collectAsState()
    val settings by SettingsStore.state.collectAsState()
    val taste by TasteStore.prefsFlow.collectAsState()
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val song = state.song
    val coverInfo = rememberCoverInfo(song)
    val tint = coverInfo?.tint
    // Halo de color detrás de la portada cuadrada (en "Sobrio" queda la sombra negra de siempre)
    val glowTint = rememberGlowTint(tint)
    val artHalo = if (settings.colorVividness != "sober" && glowTint != null) glowTint else Color.Black
    val close by rememberUpdatedState(onClose)
    val navigate by rememberUpdatedState(onNavigate)

    var showLyrics by rememberSaveable { mutableStateOf(false) }
    val playlists by PlaylistStore.playlists.collectAsState()
    val lastPlaylist by PlaylistStore.lastUsed.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // Guardan la canción con la que se abrieron: si termina y empieza otra, se sigue con la misma
    var playlistDialog by remember { mutableStateOf<Song?>(null) }
    var lyricsEditor by remember { mutableStateOf<Song?>(null) }
    var tagEditor by remember { mutableStateOf<Song?>(null) }
    var menu by remember { mutableStateOf(false) }
    var lyricsReload by remember { mutableIntStateOf(0) }

    /** Aviso arriba de la pantalla, para no tapar los controles. */
    fun notify(message: String, action: String, onAction: () -> Unit) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar(message, actionLabel = action, duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) onAction()
        }
    }
    fun notifyAdded(added: Song, names: List<String>) = notify(
        names.singleOrNull()?.let { t("Added to “$it”", "Añadida a «$it»") }
            ?: t("Added to ${names.size} playlists", "Añadida a ${names.size} playlists"),
        t("Undo", "Deshacer"),
    ) { names.forEach { PlaylistStore.removeLast(it, added) } }

    Box(
        Modifier
            .fillMaxSize()
            .musicBackground(tint, info = coverInfo)
            .pointerInput(Unit) {
                var total = Offset.Zero
                detectDragGestures(
                    onDragStart = { total = Offset.Zero },
                    onDragEnd = {
                        val t = 80.dp.toPx()
                        if (abs(total.x) > abs(total.y)) {
                            if (total.x < -t) navigate(Pane.QUEUE) else if (total.x > t) navigate(Pane.FAVORITES)
                        } else {
                            if (total.y < -t) navigate(Pane.LIBRARY) else if (total.y > t) close()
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
                IconButton(onClick = onClose) { Icon(Icons.Rounded.KeyboardArrowDown, t("Close", "Cerrar"), modifier = Modifier.size(32.dp)) }
                Text(
                    t("Now playing", "Reproduciendo"),
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onNavigate(Pane.SOUND) }) { Icon(Icons.Rounded.Equalizer, t("Sound", "Sonido")) }
                IconButton(onClick = { onNavigate(Pane.QUEUE) }) { Icon(Icons.AutoMirrored.Rounded.QueueMusic, t("Queue", "Cola")) }
                Box {
                    IconButton(onClick = { menu = true }, enabled = song != null) { Icon(Icons.Rounded.MoreVert, t("More", "Más")) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(t("Add or edit lyrics", "Agregar o editar letra")) },
                            leadingIcon = { Icon(Icons.Rounded.Lyrics, null) },
                            onClick = { menu = false; lyricsEditor = song },
                        )
                        DropdownMenuItem(
                            text = { Text(t("Edit tags and cover", "Editar etiquetas y portada")) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                            onClick = { menu = false; tagEditor = song },
                        )
                        DropdownMenuItem(
                            text = { Text(t("Add to playlist", "Añadir a playlist")) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                            onClick = { menu = false; playlistDialog = song },
                        )
                    }
                }
            }

            if (song == null) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(t("Nothing playing yet", "Nada sonando todavía"), color = scheme.onSurfaceVariant)
                }
                return@Column
            }

            if (settings.showTechInfo) TechInfoRow(song)
            if (settings.hifiMode) HifiRow()

            // Portada / vinilo / letra
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(showLyrics, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "lyrics") { lyricsOn ->
                    if (lyricsOn) {
                        LyricsView(
                            song, state.positionMs, lyricsReload,
                            onSeek = vm::seekTo,
                            onAdd = { lyricsEditor = song },
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (settings.coverStyle == "vinyl") {
                                VinylDisc(
                                    song, state.isPlaying, tint,
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { showLyrics = true },
                                )
                            } else {
                                Artwork(
                                    song,
                                    Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .then(
                                            // Adaptativa: halo por zonas (por zonas de la portada); si no, la sombra de color de siempre
                                            if (settings.adaptiveOn() && settings.glowHalo) Modifier.adaptiveHalo(12.dp)
                                            else Modifier.shadow(
                                                if (settings.colorVividness == "neon") 32.dp else 24.dp,
                                                RoundedCornerShape(12.dp),
                                                ambientColor = artHalo,
                                                spotColor = artHalo,
                                            )
                                        )
                                        .clickable { showLyrics = true },
                                    sizePx = 1024,
                                    corner = 12.dp,
                                )
                            }
                        }
                    }
                }
            }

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

            // Gatos para las mezclas del día, favorito y letra
            val fav = song.path in settings.favorites
            val pref = taste[song.path] ?: TasteStore.NORMAL
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val resetCat = {
                    TasteStore.reset(song)
                    Toast.makeText(context, t("Normal preference", "Preferencia normal"), Toast.LENGTH_SHORT).show()
                }
                CatButton("😾", level = if (pref < 0) -pref else 0, never = pref <= TasteStore.NEVER, onLongClick = resetCat) {
                    val next = TasteStore.angry(song)
                    val msg = when {
                        next <= TasteStore.NEVER -> t("😾 maxed out: it won't show up in your mixes anymore", "😾 al máximo: ya no saldrá en tus mixes")
                        next < 0 -> t("${TasteStore.label(next)} It'll show up less in your mixes", "${TasteStore.label(next)} Saldrá menos en tus mixes")
                        else -> t("Normal preference", "Preferencia normal")
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
                IconButton(onClick = { SettingsStore.toggleFavorite(song) }) {
                    Icon(
                        if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = t("Favorite", "Favorito"),
                        tint = if (fav) scheme.primary else scheme.onSurfaceVariant,
                    )
                }
                CatButton("😺", level = if (pref > 0) pref else 0, onLongClick = resetCat) {
                    val next = TasteStore.happy(song)
                    val msg = when {
                        next >= TasteStore.MAX -> t("😺×${TasteStore.MAX} Maximum recommendation", "😺×${TasteStore.MAX} Recomendación al máximo")
                        next > 0 -> t("${TasteStore.label(next)} It'll show up more often in your mixes", "${TasteStore.label(next)} Saldrá más seguido en tus mixes")
                        else -> t("Normal preference", "Preferencia normal")
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
                // Si la última playlist se borró, el toque abre la lista
                val target = playlists.firstOrNull { it.name == lastPlaylist }
                val inTarget = target != null && song.path in target.paths
                QuickPlaylistButton(
                    target = target?.name,
                    inTarget = inTarget,
                    onLongClick = { playlistDialog = song },
                    onClick = {
                        when {
                            target == null -> playlistDialog = song
                            inTarget -> notify(
                                t("Already in “${target.name}”", "Ya está en «${target.name}»"),
                                t("Choose another", "Elegir otra"),
                            ) { playlistDialog = song }
                            else -> {
                                PlaylistStore.addSongs(target.name, listOf(song))
                                notifyAdded(song, listOf(target.name))
                            }
                        }
                    },
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "${state.queuePosition + 1}/${state.queueSize}",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
                IconButton(onClick = { showLyrics = !showLyrics }) {
                    Icon(Icons.Rounded.Lyrics, t("Lyrics", "Letra"), tint = if (showLyrics) scheme.primary else scheme.onSurfaceVariant)
                }
            }

            SongSeekBar(
                style = settings.seekBarStyle,
                positionMs = state.positionMs,
                durationMs = state.durationMs,
                isPlaying = state.isPlaying,
                waveform = rememberWaveform(song, enabled = settings.seekBarStyle == "sound"),
                onSeek = vm::seekTo,
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = vm::toggleShuffle) {
                    Icon(Icons.Rounded.Shuffle, t("Shuffle", "Aleatorio"), tint = if (state.shuffle) scheme.primary else scheme.onSurfaceVariant)
                }
                IconButton(onClick = vm::previous, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Rounded.SkipPrevious, t("Previous", "Anterior"), modifier = Modifier.size(38.dp))
                }
                FilledIconButton(
                    onClick = vm::playPause,
                    modifier = Modifier.size(76.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = scheme.primary),
                ) {
                    Icon(
                        if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        t("Play/pause", "Reproducir/pausar"),
                        modifier = Modifier.size(42.dp),
                    )
                }
                IconButton(onClick = vm::next, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Rounded.SkipNext, t("Next", "Siguiente"), modifier = Modifier.size(38.dp))
                }
                IconButton(onClick = {
                    val mode = vm.cycleRepeat() ?: return@IconButton
                    // Aviso breve: "toda la cola" y "no" usan el mismo ícono, así queda claro qué se eligió
                    scope.launch {
                        snackbar.currentSnackbarData?.dismiss()
                        snackbar.showSnackbar(
                            when (mode) {
                                Player.REPEAT_MODE_ALL -> t("Repeat: whole queue", "Repetir: toda la cola")
                                Player.REPEAT_MODE_ONE -> t("Repeat: this song", "Repetir: esta canción")
                                else -> t("Repeat: off", "Repetir: desactivado")
                            },
                            duration = SnackbarDuration.Short,
                        )
                    }
                }) {
                    val repeatOn = state.repeatMode != Player.REPEAT_MODE_OFF
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            t("Repeat", "Repetir"),
                            tint = if (repeatOn) scheme.primary else scheme.onSurfaceVariant,
                        )
                        // Puntito de "activado" (se ve aunque el color del tema se parezca al gris)
                        Box(
                            Modifier
                                .padding(top = 2.dp)
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(if (repeatOn) scheme.primary else Color.Transparent)
                        )
                    }
                }
            }
            Text(
                t("↓ Home · ↑ Library · ← Queue · → Favorites", "↓ Inicio · ↑ Biblioteca · ← Cola · → Favoritos"),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            )
        }
        SnackbarHost(
            snackbar,
            Modifier
                .align(Alignment.TopCenter)
                .systemBarsPadding()
                .padding(top = 48.dp),
        )
    }

    playlistDialog?.let { adding ->
        AddToPlaylistDialog(listOf(adding), onAdded = { notifyAdded(adding, it) }) { playlistDialog = null }
    }
    lyricsEditor?.let { editing ->
        LyricsEditorDialog(
            song = editing,
            vm = vm,
            onDismiss = { lyricsEditor = null },
            onSaved = {
                lyricsEditor = null
                lyricsReload++
                showLyrics = true
            },
        )
    }
    tagEditor?.let { editing -> TagEditorDialog(editing) { tagEditor = null } }
}

/**
 * Botón con emoji de gato (😺 más / 😾 menos en las mezclas del día).
 * Cada toque suma un nivel (hasta 5): el gato crece, se ilumina más y muestra ×N.
 * Pulsación larga = regresar a normal.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CatButton(emoji: String, level: Int, never: Boolean = false, onLongClick: () -> Unit, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val strength = level / TasteStore.MAX.toFloat()
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (level > 0) scheme.primary.copy(alpha = 0.15f + 0.35f * strength) else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(emoji, fontSize = (20 + 6 * strength).sp)
        if (level > 1 || never) {
            Text(
                if (never) "∅" else "×$level",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = scheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(scheme.primary)
                    .padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun TechInfoRow(song: Song) {
    val context = LocalContext.current
    val info by produceState<TrackTechInfo?>(null, song.id) { value = TrackInfoReader.read(context, song) }
    Row(
        Modifier
            .fillMaxWidth()
            .height(26.dp),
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

/** Indicador del modo Hi-Fi: cómo sale el audio realmente. */
@Composable
private fun HifiRow() {
    val out by OutputInfo.state.collectAsState()
    Column(Modifier.fillMaxWidth()) {
        Text(
            t("Hi-Fi · Output: ", "Hi-Fi · Salida: ") + out.label().ifEmpty { t("waiting for audio…", "esperando audio…") },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        out.bitPerfect?.let {
            Text(
                (if (out.bitPerfectActive) "✓ " else "• ") + it,
                style = MaterialTheme.typography.labelSmall,
                color = if (out.bitPerfectActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Botón rápido de playlist. Un toque añade a la última playlist usada; mantener presionado abre la lista.
 * Con palomita y en color = la canción ya está en esa playlist.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickPlaylistButton(target: String?, inTarget: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = if (target == null) t("Choose playlist", "Elegir playlist") else t("Add to “$target”", "Añadir a «$target»"),
                onLongClickLabel = t("Choose playlist", "Elegir playlist"),
                onLongClick = onLongClick,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (inTarget) Icons.AutoMirrored.Rounded.PlaylistAddCheck else Icons.AutoMirrored.Rounded.PlaylistAdd,
            contentDescription = if (inTarget && target != null) t("Already in “$target”", "Ya está en «$target»") else t("Add to playlist", "Añadir a playlist"),
            tint = if (inTarget) scheme.primary else scheme.onSurfaceVariant,
        )
    }
}

/** Letra sincronizada (.lrc): resalta la línea actual; tocar una línea salta a ese momento. */
@Composable
private fun LyricsView(song: Song, positionMs: Long, reloadKey: Int, onSeek: (Long) -> Unit, onAdd: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var canRead by remember { mutableStateOf(LyricsLoader.canReadFiles()) }
    var permKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val now = LyricsLoader.canReadFiles()
            if (now != canRead) {
                canRead = now
                permKey++
            }
        }
    }

    val lyrics by produceState<Lyrics?>(null, song.id, reloadKey, permKey) { value = LyricsLoader.load(song) }
    val scheme = MaterialTheme.colorScheme

    when {
        !canRead -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                t("To read and save .lrc lyrics next to your songs, Stellar needs file access.", "Para leer y guardar letras .lrc junto a tus canciones, Stellar necesita acceso a los archivos."),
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
            }) { Text(t("Allow access", "Permitir acceso")) }
        }

        lyrics == null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                t("This song has no lyrics.", "Esta canción no tiene letra."),
                textAlign = TextAlign.Center,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onAdd) { Text(t("Add lyrics", "Agregar letra")) }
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
                item {
                    OutlinedButton(onClick = onAdd, modifier = Modifier.padding(top = 16.dp)) { Text(t("Edit lyrics", "Editar letra")) }
                }
            }
        }
    }
}
