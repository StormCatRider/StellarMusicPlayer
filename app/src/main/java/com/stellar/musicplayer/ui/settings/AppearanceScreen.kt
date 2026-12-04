package com.stellar.musicplayer.ui.settings

import com.stellar.musicplayer.data.t
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.stellar.musicplayer.R
import com.stellar.musicplayer.data.CoverColor
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.data.Song
import com.stellar.musicplayer.ui.PlayerViewModel
import com.stellar.musicplayer.ui.components.Artwork
import com.stellar.musicplayer.ui.components.LocalAdaptiveLight
import com.stellar.musicplayer.ui.components.LocalAudioPulse
import com.stellar.musicplayer.ui.components.adaptiveHalo
import com.stellar.musicplayer.ui.components.adaptiveOn
import com.stellar.musicplayer.ui.components.musicBackground
import com.stellar.musicplayer.ui.components.rememberAdaptiveLightFor
import com.stellar.musicplayer.ui.components.rememberCoverInfo
import com.stellar.musicplayer.ui.components.rememberCoverInfoFor
import com.stellar.musicplayer.ui.components.rememberGlowTint
import com.stellar.musicplayer.ui.components.rememberPreviewPulse
import com.stellar.musicplayer.ui.components.rememberScreenCorners
import com.stellar.musicplayer.ui.player.VinylDisc
import com.stellar.musicplayer.ui.theme.LocalStellarPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Aspecto (se abre desde Ajustes): portada y color, fondo animado y luz,
 * con una vista previa en miniatura arriba que cambia al mover los ajustes.
 */
@Composable
fun AppearanceScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val vm: PlayerViewModel = viewModel()
    val state by vm.state.collectAsState()
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, t("Back", "Volver")) }
            Text(t("Appearance", "Aspecto"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        // Vista previa fija arriba
        Box(Modifier.fillMaxWidth().padding(bottom = 8.dp), contentAlignment = Alignment.Center) {
            AppearancePreview(state.song)
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(Modifier.padding(16.dp)) { AppearanceSettings() }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * Mini teléfono con la canción actual (o una portada de ejemplo si no suena nada).
 * Si la música está en pausa, la luz "respira" sola para que se vea el efecto.
 */
@Composable
private fun AppearancePreview(song: Song?) {
    val settings by SettingsStore.state.collectAsState()
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val density = LocalDensity.current
    val isDark = LocalStellarPalette.current.isDark

    val screenW = config.screenWidthDp.toFloat().coerceAtLeast(200f)
    val ratio = (config.screenHeightDp / screenW).coerceIn(1.6f, 2.3f)
    val w = 132.dp
    val h = w * ratio
    val scale = w.value / screenW
    val real = rememberScreenCorners().get()
    val cornersPx = FloatArray(4) { (real[it] * scale).coerceAtLeast(with(density) { 10.dp.toPx() }) }
    val cornerDp = with(density) { cornersPx.max().toDp() }

    val example = remember { BitmapFactory.decodeResource(context.resources, R.drawable.stellar_vinyl_cat) }
    val useExample = song == null
    val exampleLight = rememberAdaptiveLightFor(if (useExample) example else null)
    val exampleInfo = rememberCoverInfoFor(example)
    val songInfo = rememberCoverInfo(song)
    val coverInfo = if (useExample) exampleInfo else songInfo
    val tint = coverInfo?.tint
    val demo = rememberPreviewPulse(LocalAudioPulse.current)
    val light = if (useExample) exampleLight else LocalAdaptiveLight.current

    CompositionLocalProvider(LocalAudioPulse provides demo, LocalAdaptiveLight provides light) {
        val shape = RoundedCornerShape(cornerDp)
        val glowTint = rememberGlowTint(tint)
        val halo = if (settings.colorVividness != "sober" && glowTint != null) glowTint else Color.Black
        Box(
            Modifier
                .size(w, h)
                .clip(shape)
                .border(1.dp, MaterialTheme.colorScheme.outline, shape)
                .musicBackground(tint, scale = scale, cornersPx = cornersPx, info = coverInfo)
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(t("Now playing", "Reproduciendo"), fontSize = 7.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                val artMod = Modifier.fillMaxWidth().aspectRatio(1f)
                if (settings.coverStyle == "vinyl") {
                    VinylDisc(song, isPlaying = true, tint = tint, modifier = artMod)
                } else {
                    val decorated = artMod.then(
                        if (settings.adaptiveOn() && settings.glowHalo) Modifier.adaptiveHalo(6.dp, scale)
                        else Modifier.shadow(8.dp, RoundedCornerShape(5.dp), ambientColor = halo, spotColor = halo)
                    )
                    if (song != null) {
                        Artwork(song, decorated, sizePx = 256, corner = 5.dp)
                    } else {
                        Image(
                            example.asImageBitmap(), null,
                            contentScale = ContentScale.Crop,
                            modifier = decorated.clip(RoundedCornerShape(5.dp)),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    song?.title ?: t("Sample song", "Canción de ejemplo"),
                    fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    song?.artist ?: t("Nothing playing", "Nada sonando"),
                    fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.SkipPrevious, null, Modifier.size(14.dp))
                    Box(
                        Modifier.size(24.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Pause, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onPrimary)
                    }
                    Icon(Icons.Rounded.SkipNext, null, Modifier.size(14.dp))
                }
                Spacer(Modifier.weight(0.4f))
            }
        }
    }
}
