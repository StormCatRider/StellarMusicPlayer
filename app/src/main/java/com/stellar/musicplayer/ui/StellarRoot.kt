package com.stellar.musicplayer.ui

import com.stellar.musicplayer.data.t
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.stellar.musicplayer.R
import com.stellar.musicplayer.data.Mix
import com.stellar.musicplayer.data.MusicRepository
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.playback.CarMode
import com.stellar.musicplayer.ui.car.CarModeScreen
import com.stellar.musicplayer.ui.components.LocalAdaptiveLight
import com.stellar.musicplayer.ui.components.LocalAudioPulse
import com.stellar.musicplayer.ui.components.rememberAdaptiveLight
import com.stellar.musicplayer.ui.components.rememberCharging
import com.stellar.musicplayer.ui.components.horizontalSwipe
import com.stellar.musicplayer.ui.components.rememberAudioPulse
import com.stellar.musicplayer.ui.components.rememberEdgeSwipe
import com.stellar.musicplayer.ui.favorites.FavoritesScreen
import com.stellar.musicplayer.ui.home.HomeScreen
import com.stellar.musicplayer.ui.home.MixScreen
import com.stellar.musicplayer.ui.library.LibraryScreen
import com.stellar.musicplayer.ui.player.PlayerScreen
import com.stellar.musicplayer.ui.queue.QueueScreen
import com.stellar.musicplayer.ui.search.SearchScreen
import com.stellar.musicplayer.ui.settings.SettingsScreen
import com.stellar.musicplayer.ui.sound.SoundScreen
import com.stellar.musicplayer.ui.stats.StatsScreen
import com.stellar.musicplayer.ui.stats.YearSummaryScreen

/**
 * La cruz, con Inicio al centro:
 *
 *                   SONIDO   (↓ estando arriba en Inicio)
 *   FAVORITOS (→)   INICIO   COLA (←)
 *                 BIBLIOTECA (↑ al llegar al final de Inicio)
 *
 * Para regresar se hace el movimiento contrario. El reproductor se abre
 * desde el mini reproductor y se cierra deslizando hacia abajo.
 */
enum class Pane { HOME, LIBRARY, SOUND, QUEUE, FAVORITES }

@Composable
fun StellarRoot(vm: PlayerViewModel, carRequested: Boolean, onCarRequestHandled: () -> Unit) {
    val settings by SettingsStore.state.collectAsState()
    val carActive by CarMode.active.collectAsState()
    var pane by rememberSaveable { mutableStateOf(Pane.HOME) }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showStats by rememberSaveable { mutableStateOf(false) }
    var showYearSummary by rememberSaveable { mutableStateOf(false) }
    var manualCar by rememberSaveable { mutableStateOf(false) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var openMix by remember { mutableStateOf<Mix?>(null) }
    /** Si la pantalla actual se abrió desde la canción, el gesto contrario regresa a la canción. */
    var returnToPlayer by rememberSaveable { mutableStateOf(false) }
    val showCar = carActive || manualCar
    // Búsqueda y mix viven encima de Inicio: si desde la canción se va a Cola, Favoritos, etc.,
    // se esconden (sin cerrarse) y al regresar siguen como estaban.
    val atHome = pane == Pane.HOME
    val searchState = rememberSaveableStateHolder()
    val closeSearch = { showSearch = false; searchState.removeState("search") }

    LaunchedEffect(carRequested) {
        if (carRequested) {
            manualCar = true
            onCarRequestHandled()
        }
    }

    // Atrás: el que esté encima se cierra primero (los últimos registrados tienen prioridad)
    fun backFromPane() {
        pane = Pane.HOME
        if (returnToPlayer) {
            returnToPlayer = false
            showPlayer = true
        }
    }

    BackHandler(enabled = pane != Pane.HOME) { backFromPane() }
    BackHandler(enabled = openMix != null && atHome) { openMix = null }
    BackHandler(enabled = showSearch && atHome) { closeSearch() }
    BackHandler(enabled = showPlayer) { showPlayer = false }
    BackHandler(enabled = showStats) { showStats = false }
    BackHandler(enabled = showSettings) { showSettings = false }
    BackHandler(enabled = showYearSummary) { showYearSummary = false }
    BackHandler(enabled = showCar) { manualCar = false; CarMode.exit() }

    val playerState by vm.state.collectAsState()
    val charging = rememberCharging()
    val pulse = rememberAudioPulse(
        settings.animatedBg && !settings.hifiMode && (!settings.glowOnlyCharging || charging),
        playerState.isPlaying,
    )
    val adaptiveLight = rememberAdaptiveLight(playerState.song)
    val openPlayer = { returnToPlayer = false; showPlayer = true }

    DonationPrompt()

    CompositionLocalProvider(LocalAudioPulse provides pulse, LocalAdaptiveLight provides adaptiveLight) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            AnimatedContent(targetState = pane, transitionSpec = { paneTransition() }, label = "pane") { p ->
                val toHome = { backFromPane() }
                when (p) {
                    Pane.HOME -> HomeScreen(
                        vm = vm,
                        onNavigate = { returnToPlayer = false; pane = it },
                        onOpenPlayer = openPlayer,
                        onOpenSettings = { showSettings = true },
                        onOpenStats = { showStats = true },
                        onOpenYearSummary = { showYearSummary = true },
                        onOpenCar = { manualCar = true },
                        onOpenMix = { openMix = it },
                        onOpenSearch = { showSearch = true },
                    )
                    Pane.LIBRARY -> LibraryScreen(vm, isTop = !showPlayer && !showCar, onBack = toHome, onOpenPlayer = openPlayer)
                    Pane.SOUND -> Box(Modifier.nestedScroll(rememberEdgeSwipe(onPushUpAtBottom = toHome))) {
                        SoundScreen(vm, onBack = toHome, onOpenPlayer = openPlayer)
                    }
                    Pane.QUEUE -> Box(Modifier.horizontalSwipe(onSwipeRight = toHome)) {
                        QueueScreen(vm, onBack = toHome, onOpenPlayer = openPlayer)
                    }
                    Pane.FAVORITES -> Box(Modifier.horizontalSwipe(onSwipeLeft = toHome)) {
                        FavoritesScreen(vm, onBack = toHome, onOpenPlayer = openPlayer)
                    }
                }
            }

            Overlay(openMix != null && atHome, slideInHorizontally { it } + fadeIn(), slideOutHorizontally { it } + fadeOut()) {
                openMix?.let { mix -> MixScreen(mix, vm, onBack = { openMix = null }, onOpenPlayer = openPlayer) }
            }
            Overlay(showSearch && atHome, slideInHorizontally { it } + fadeIn(), slideOutHorizontally { it } + fadeOut()) {
                searchState.SaveableStateProvider("search") {
                    SearchScreen(vm, isTop = atHome && !showPlayer && !showCar, onBack = closeSearch, onOpenPlayer = openPlayer)
                }
            }
            Overlay(showPlayer, slideInVertically { it }, slideOutVertically { it }) {
                PlayerScreen(
                    vm,
                    // ↓ siempre lleva a Inicio
                    onClose = { returnToPlayer = false; showPlayer = false; pane = Pane.HOME },
                    // ← Cola · → Favoritos · ↑ Biblioteca · botón Sonido; al regresar vuelve a la canción
                    onNavigate = { target -> returnToPlayer = true; pane = target; showPlayer = false },
                )
            }
            Overlay(showStats, slideInHorizontally { it } + fadeIn(), slideOutHorizontally { it } + fadeOut()) {
                StatsScreen(onBack = { showStats = false }, onOpenYearSummary = { showYearSummary = true })
            }
            Overlay(showSettings, slideInHorizontally { it } + fadeIn(), slideOutHorizontally { it } + fadeOut()) {
                SettingsScreen(onBack = { showSettings = false })
            }
            Overlay(showYearSummary, fadeIn(), fadeOut()) {
                YearSummaryScreen(onClose = { showYearSummary = false })
            }
            Overlay(showCar, fadeIn(), fadeOut()) {
                CarModeScreen(vm, onExit = { manualCar = false; CarMode.exit() })
            }
        }
    }
}

/** Capa a pantalla completa que bloquea los gestos de lo que está abajo. */
@Composable
private fun Overlay(visible: Boolean, enter: EnterTransition, exit: ExitTransition, content: @Composable () -> Unit) {
    AnimatedVisibility(visible = visible, enter = enter, exit = exit) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {}
        ) { content() }
    }
}

/** Cada pantalla entra desde el lado opuesto al deslizamiento. */
private fun AnimatedContentTransitionScope<Pane>.paneTransition(): ContentTransform {
    val opening = targetState != Pane.HOME
    val side = if (opening) targetState else initialState
    val spec = tween<IntOffset>(320, easing = FastOutSlowInEasing)
    val fade = tween<Float>(320)
    return when (side) {
        // Biblioteca vive "abajo"
        Pane.LIBRARY -> if (opening)
            (slideInVertically(spec) { it } + fadeIn(fade)) togetherWith (slideOutVertically(spec) { -it / 3 } + fadeOut(fade))
        else (slideInVertically(spec) { -it / 3 } + fadeIn(fade)) togetherWith (slideOutVertically(spec) { it } + fadeOut(fade))
        // Sonido vive "arriba"
        Pane.SOUND -> if (opening)
            (slideInVertically(spec) { -it } + fadeIn(fade)) togetherWith (slideOutVertically(spec) { it / 3 } + fadeOut(fade))
        else (slideInVertically(spec) { it / 3 } + fadeIn(fade)) togetherWith (slideOutVertically(spec) { -it } + fadeOut(fade))
        // Cola vive a la "derecha"
        Pane.QUEUE -> if (opening)
            (slideInHorizontally(spec) { it } + fadeIn(fade)) togetherWith (slideOutHorizontally(spec) { -it / 3 } + fadeOut(fade))
        else (slideInHorizontally(spec) { -it / 3 } + fadeIn(fade)) togetherWith (slideOutHorizontally(spec) { it } + fadeOut(fade))
        // Favoritos vive a la "izquierda"
        Pane.FAVORITES -> if (opening)
            (slideInHorizontally(spec) { -it } + fadeIn(fade)) togetherWith (slideOutHorizontally(spec) { it / 3 } + fadeOut(fade))
        else (slideInHorizontally(spec) { it / 3 } + fadeIn(fade)) togetherWith (slideOutHorizontally(spec) { -it } + fadeOut(fade))
        Pane.HOME -> fadeIn(fade) togetherWith fadeOut(fade)
    }
}

/** Pide permisos de música (y notificaciones en Android 13+) antes de mostrar la app. */
@Composable
fun PermissionGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val audioPerm = MusicRepository.audioPermission()
    val perms = remember {
        if (Build.VERSION.SDK_INT >= 33) arrayOf(audioPerm, Manifest.permission.POST_NOTIFICATIONS) else arrayOf(audioPerm)
    }
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, audioPerm) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        granted = res[audioPerm] == true ||
            ContextCompat.checkSelfPermission(context, audioPerm) == PackageManager.PERMISSION_GRANTED
    }

    LaunchedEffect(granted) {
        if (granted) MusicRepository.ensureLoaded() else launcher.launch(perms)
    }

    if (granted) content() else Welcome(onGrant = { launcher.launch(perms) })
}

@Composable
private fun Welcome(onGrant: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painterResource(R.drawable.stellar_vinyl_cat),
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(32.dp)),
        )
        Spacer(Modifier.height(28.dp))
        Text("Stellar Music Player", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            t("Your music, no internet needed. To get started, let Stellar read the audio files on your phone.", "Tu música, sin internet. Para empezar, permite que Stellar lea los audios de tu teléfono."),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onGrant) { Text(t("Allow access to music", "Permitir acceso a la música")) }
    }
}
