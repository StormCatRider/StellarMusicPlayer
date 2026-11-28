package com.stellar.musicplayer.ui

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.stellar.musicplayer.R
import com.stellar.musicplayer.data.MusicRepository
import com.stellar.musicplayer.ui.favorites.FavoritesScreen
import com.stellar.musicplayer.ui.library.LibraryScreen
import com.stellar.musicplayer.ui.player.PlayerScreen
import com.stellar.musicplayer.ui.queue.QueueScreen
import com.stellar.musicplayer.ui.settings.SettingsScreen
import com.stellar.musicplayer.ui.sound.SoundScreen

/**
 * Las 5 pantallas en cruz, como el Walkman:
 *
 *                 SONIDO (↓)
 *  FAVORITOS (→)  REPRODUCTOR  COLA (←)
 *                 BIBLIOTECA (↑)
 */
enum class Pane { PLAYER, LIBRARY, SOUND, QUEUE, FAVORITES }

@Composable
fun StellarRoot(vm: PlayerViewModel) {
    var pane by rememberSaveable { mutableStateOf(Pane.PLAYER) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = pane != Pane.PLAYER && !showSettings) { pane = Pane.PLAYER }
    BackHandler(enabled = showSettings) { showSettings = false }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AnimatedContent(
            targetState = pane,
            transitionSpec = { paneTransition() },
            label = "pane",
        ) { p ->
            val toPlayer = { pane = Pane.PLAYER }
            when (p) {
                Pane.PLAYER -> PlayerScreen(vm, onNavigate = { pane = it }, onOpenSettings = { showSettings = true })
                Pane.LIBRARY -> LibraryScreen(vm, onBack = toPlayer)
                Pane.SOUND -> SoundScreen(vm, onBack = toPlayer)
                Pane.QUEUE -> QueueScreen(vm, onBack = toPlayer)
                Pane.FAVORITES -> FavoritesScreen(vm, onBack = toPlayer)
            }
        }
        AnimatedVisibility(
            visible = showSettings,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
        ) {
            // Bloquea gestos para que no lleguen al reproductor de abajo
            Box(Modifier.fillMaxSize().pointerInput(Unit) {}) {
                SettingsScreen(onBack = { showSettings = false })
            }
        }
    }
}

/** Cada pantalla entra desde el lado opuesto al deslizamiento. */
private fun AnimatedContentTransitionScope<Pane>.paneTransition(): ContentTransform {
    val opening = targetState != Pane.PLAYER
    val side = if (opening) targetState else initialState
    val spec = tween<IntOffset>(320, easing = FastOutSlowInEasing)
    val fade = tween<Float>(320)
    return when (side) {
        // Biblioteca vive "abajo": al abrir sube desde abajo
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
        Pane.PLAYER -> fadeIn(fade) togetherWith fadeOut(fade)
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
            "Tu música, sin internet. Para empezar, permite que Stellar lea los audios de tu teléfono.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onGrant) { Text("Permitir acceso a la música") }
    }
}
