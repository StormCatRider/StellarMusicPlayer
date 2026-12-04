package com.stellar.musicplayer.ui.player

import com.stellar.musicplayer.data.t
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.stellar.musicplayer.R
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.data.Song
import com.stellar.musicplayer.ui.components.Artwork
import com.stellar.musicplayer.ui.components.LocalAdaptiveLight
import com.stellar.musicplayer.ui.components.LocalAudioPulse
import com.stellar.musicplayer.ui.components.adaptiveOn
import com.stellar.musicplayer.ui.components.drawAdaptiveVinylHalo
import com.stellar.musicplayer.ui.theme.LocalStellarPalette
import androidx.compose.ui.graphics.BlendMode
import com.stellar.musicplayer.ui.components.glowColor
import com.stellar.musicplayer.ui.components.rememberGlowTint

/**
 * Portada en forma de vinilo: gira mientras suena, brilla con el color de la portada
 * y en pausa aparece el gatito de Stellar dormido encima.
 */
@Composable
fun VinylDisc(song: Song?, isPlaying: Boolean, tint: Color?, modifier: Modifier = Modifier) {
    val settings by SettingsStore.state.collectAsState()
    val pulse = LocalAudioPulse.current
    val light = LocalAdaptiveLight.current
    val primary = MaterialTheme.colorScheme.primary
    val level = settings.colorVividness
    val cover = rememberGlowTint(tint) ?: primary
    val animated = settings.animatedBg && !settings.hifiMode
    val adaptive = settings.adaptiveOn() && settings.glowHalo && light.ready
    val blend = if (LocalStellarPalette.current.isDark && level != "sober") BlendMode.Screen else BlendMode.SrcOver

    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { t ->
                if (last != 0L) angle = (angle + (t - last) / 1e9f * 90f) % 360f // 1 vuelta cada 4 s
                last = t
            }
        }
    }

    BoxWithConstraints(modifier.aspectRatio(1f)) {
        val boxWidth = maxWidth

        // Brillo detrás del disco, del color de la portada
        Canvas(Modifier.fillMaxSize()) {
            if (adaptive) {
                // Adaptativa: anillo de luz por zonas, fijo aunque el disco gire; en pausa se apaga
                drawAdaptiveVinylHalo(
                    light.zones(), pulse.race, settings.adaptiveLook == "led",
                    (pulse.intensity * settings.glowIntensity * pulse.play).coerceIn(0f, 1f),
                    size.minDimension / 2 * 0.9f, size.minDimension * (0.04f + 0.08f * settings.adaptiveSize),
                    size.minDimension * 0.012f, blend,
                )
                return@Canvas
            }
            val inten = if (animated) {
                (0.2f + 0.8f * pulse.intensity) * settings.glowIntensity
            } else when (level) { "neon" -> 0.6f; "vivid" -> 0.48f; else -> 0.35f }
            val c = if (animated) glowColor(settings.animatedColorMode, pulse, cover, primary, level) else cover
            drawCircle(
                Brush.radialGradient(
                    0.55f to c.copy(alpha = 0.9f * inten),
                    1f to Color.Transparent,
                    center = center,
                    radius = size.minDimension / 2,
                )
            )
        }

        // Disco
        Box(
            Modifier
                .fillMaxSize(0.9f)
                .align(Alignment.Center)
                .graphicsLayer { rotationZ = angle }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2
                drawCircle(Color(0xFF0E0E12), r)
                // Surcos
                var gr = r * 0.97f
                var i = 0
                while (gr > r * 0.45f) {
                    drawCircle(
                        Color.White.copy(alpha = if (i % 3 == 0) 0.07f else 0.03f),
                        gr, style = Stroke(width = 1.2f),
                    )
                    gr -= r * 0.025f
                    i++
                }
                // Reflejo de luz
                drawCircle(
                    Brush.sweepGradient(
                        listOf(
                            Color.Transparent, Color.White.copy(alpha = 0.10f), Color.Transparent,
                            Color.Transparent, Color.White.copy(alpha = 0.10f), Color.Transparent,
                        ),
                        center = center,
                    ),
                    r,
                )
                drawCircle(Color(0xFF1C1C22), r, style = Stroke(width = r * 0.02f))
            }
            // Etiqueta = portada
            Artwork(
                song,
                Modifier
                    .fillMaxSize(0.42f)
                    .align(Alignment.Center)
                    .clip(CircleShape),
                sizePx = 512,
                corner = 0.dp,
            )
            // Hoyo central
            Canvas(
                Modifier
                    .fillMaxSize(0.035f)
                    .align(Alignment.Center)
            ) {
                drawCircle(Color(0xFF0E0E12), center = Offset(size.width / 2, size.height / 2))
            }
        }

        // Gatito dormido en pausa
        AnimatedVisibility(
            visible = !isPlaying && song != null,
            enter = fadeIn() + slideInVertically { -it / 3 },
            exit = fadeOut() + slideOutVertically { -it / 3 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = -boxWidth * 0.04f),
        ) {
            Image(
                painterResource(R.drawable.stellar_sleeping_cat),
                contentDescription = t("Sleeping kitty", "Gatito dormido"),
                modifier = Modifier.fillMaxWidth(0.62f),
            )
        }
    }
}
