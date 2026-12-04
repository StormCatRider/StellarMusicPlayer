package com.stellar.musicplayer.ui.stats

import com.stellar.musicplayer.data.t
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.stellar.musicplayer.R
import com.stellar.musicplayer.ui.theme.themedLogo
import com.stellar.musicplayer.data.StatsCalculator
import com.stellar.musicplayer.data.StatsPeriod
import com.stellar.musicplayer.data.StatsSummary
import com.stellar.musicplayer.ui.components.Artwork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

private val gradients = listOf(
    listOf(Color(0xFF3A1D5C), Color(0xFF0D0221)),
    listOf(Color(0xFFFF2A6D), Color(0xFF3A0A2A)),
    listOf(Color(0xFF05D9E8), Color(0xFF032A3A)),
    listOf(Color(0xFFFFB000), Color(0xFF3A2200)),
    listOf(Color(0xFF7BC47F), Color(0xFF0E2A12)),
    listOf(Color(0xFF7C9CFF), Color(0xFF0A1230)),
    listOf(Color(0xFFFF8C42), Color(0xFF2A1008)),
    listOf(Color(0xFFC3B1FF), Color(0xFF1A0B3B)),
)

/** Wrapped anual en historias: tocar a los lados para avanzar/retroceder. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WrappedScreen(onClose: () -> Unit) {
    val year = LocalDate.now().year
    val stats by produceState<StatsSummary?>(null) {
        val (from, to) = StatsCalculator.range(StatsPeriod.YEAR, year)
        value = StatsCalculator.compute(from, to)
    }
    val s = stats
    val pages = 7
    val pager = rememberPagerState { pages }
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }

    // Avance automático cada 6 s (excepto en la última).
    // Se basa en la página ya asentada y la animación corre fuera del efecto,
    // así no se cancela a medio camino (antes se quedaba a la mitad).
    LaunchedEffect(pager.settledPage, s) {
        progress.snapTo(0f)
        if (s == null || pager.settledPage == pages - 1) return@LaunchedEffect
        progress.animateTo(1f, tween(6000))
        val next = pager.settledPage + 1
        scope.launch { pager.animateScrollToPage(next) }
    }

    fun goTo(page: Int) {
        if (pager.isScrollInProgress) return
        scope.launch { pager.animateScrollToPage(page.coerceIn(0, pages - 1)) }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(gradients[pager.currentPage % gradients.size]))
    ) {
        if (s == null) {
            Text(t("Getting your Wrapped ready…", "Preparando tu Wrapped…"), color = Color.White, modifier = Modifier.align(Alignment.Center))
        } else {
            HorizontalPager(
                state = pager,
                userScrollEnabled = false,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            if (offset.x < size.width / 3f) goTo(pager.settledPage - 1) else goTo(pager.settledPage + 1)
                        }
                    },
            ) { page ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .systemBarsPadding()
                        .padding(top = 48.dp, start = 24.dp, end = 24.dp, bottom = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    when (page) {
                        0 -> IntroPage(year)
                        1 -> MinutesPage(s)
                        2 -> TopArtistPage(s)
                        3 -> TopSongsPage(s)
                        4 -> GenresPage(s)
                        5 -> PersonalityPage(s)
                        else -> SummaryPage(s, year)
                    }
                }
            }
        }

        // Barras de progreso tipo historias + cerrar
        Column(Modifier.systemBarsPadding().padding(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(pages) { i ->
                    LinearProgressIndicator(
                        progress = {
                            when {
                                i < pager.settledPage -> 1f
                                i == pager.settledPage -> if (i == pages - 1) 1f else progress.value
                                else -> 0f
                            }
                        },
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.3f),
                        modifier = Modifier.weight(1f).height(3.dp),
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, t("Close", "Cerrar"), tint = Color.White) }
            }
        }
    }
}

@Composable
private fun White(text: String, size: Int, weight: FontWeight = FontWeight.Normal, alpha: Float = 1f) {
    Text(
        text, color = Color.White.copy(alpha = alpha), fontSize = size.sp, fontWeight = weight,
        textAlign = TextAlign.Center, lineHeight = (size * 1.15f).sp,
    )
}

@Composable
private fun IntroPage(year: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            painterResource(R.drawable.stellar_vinyl_cat), null,
            modifier = Modifier.fillMaxWidth(0.7f).aspectRatio(1f).clip(RoundedCornerShape(28.dp)),
        )
        Spacer(Modifier.height(24.dp))
        White(t("Your $year", "Tu $year"), 40, FontWeight.Black)
        White(t("on Stellar", "en Stellar"), 24)
        Spacer(Modifier.height(12.dp))
        White(t("Tap on the right to continue", "Toca a la derecha para seguir"), 14, alpha = 0.7f)
    }
}

@Composable
private fun MinutesPage(s: StatsSummary) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) { anim.animateTo(s.minutes.toFloat(), tween(2200)) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        White(t("This year you listened to", "Este año escuchaste"), 22)
        White("${anim.value.toLong()}", 72, FontWeight.Black)
        White(t("minutes of music", "minutos de música"), 22)
        Spacer(Modifier.height(16.dp))
        White(t("That's ${s.minutes / 60} hours, across ${s.activeDays} different days", "Eso es ${s.minutes / 60} horas, en ${s.activeDays} días distintos"), 16, alpha = 0.8f)
    }
}

@Composable
private fun TopArtistPage(s: StatsSummary) {
    val artist = s.topArtists.firstOrNull()
    val song = s.topSongs.firstOrNull { it.first.artist == artist?.first }?.first ?: s.topSongs.firstOrNull()?.first
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        White(t("Your artist of the year", "Tu artista del año"), 22)
        Spacer(Modifier.height(16.dp))
        Artwork(song, Modifier.size(220.dp), sizePx = 512, corner = 110.dp)
        Spacer(Modifier.height(16.dp))
        White(artist?.first ?: "—", 36, FontWeight.Black)
        artist?.let { White(t("${it.second / 60_000} minutes together", "${it.second / 60_000} minutos juntos"), 18, alpha = 0.85f) }
    }
}

@Composable
private fun TopSongsPage(s: StatsSummary) {
    Column(Modifier.fillMaxWidth()) {
        White(t("Your top songs", "Tus canciones top"), 28, FontWeight.Black)
        Spacer(Modifier.height(20.dp))
        s.topSongs.take(5).forEachIndexed { i, (song, n) ->
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(40.dp))
                Artwork(song, Modifier.size(56.dp), sizePx = 192, corner = 8.dp)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(song.title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t("${song.artist} · $n plays", "${song.artist} · $n veces"), color = Color.White.copy(alpha = 0.75f), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun GenresPage(s: StatsSummary) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        White(t("Your number one genre", "Tu género número uno"), 22)
        Spacer(Modifier.height(12.dp))
        White(s.topGenres.firstOrNull()?.first ?: t("A bit of everything", "Un poco de todo"), 44, FontWeight.Black)
        Spacer(Modifier.height(20.dp))
        s.topGenres.drop(1).take(4).forEach { (g, _) -> White(g, 20, alpha = 0.85f) }
        Spacer(Modifier.height(20.dp))
        White(t("And you discovered ${s.discoveries.size} new songs", "Y descubriste ${s.discoveries.size} canciones nuevas"), 18, FontWeight.Bold)
    }
}

@Composable
private fun PersonalityPage(s: StatsSummary) {
    val (name, desc) = StatsCalculator.catPersonality(s.favoriteHour)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        White(t("Your music personality", "Tu personalidad musical"), 22)
        Spacer(Modifier.height(16.dp))
        Image(painterResource(themedLogo()), null, modifier = Modifier.size(140.dp).clip(RoundedCornerShape(32.dp)))
        Spacer(Modifier.height(16.dp))
        White(name, 40, FontWeight.Black)
        White(desc, 18, alpha = 0.85f)
        s.favoriteHour?.let { White(t("Your favorite hour: $it:00", "Tu hora favorita: $it:00"), 16, alpha = 0.7f) }
        Spacer(Modifier.height(8.dp))
        White(t("Latest streak: ${s.streak} days in a row 🔥", "Racha más reciente: ${s.streak} días seguidos 🔥"), 16, alpha = 0.85f)
    }
}

/** Tarjeta final que se puede compartir como imagen. */
@Composable
private fun SummaryPage(s: StatsSummary, year: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier
                .drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                }
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF3A1D5C), Color(0xFF0D0221), Color(0xFF05303A))))
                .padding(20.dp)
                .fillMaxWidth(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(themedLogo()), null, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
                Text(t("  My $year on Stellar", "  Mi $year en Stellar"), color = Color.White, fontWeight = FontWeight.Black, fontSize = 20.sp)
            }
            Spacer(Modifier.height(16.dp))
            Row {
                Column(Modifier.weight(1f)) {
                    Label(t("Top artists", "Top artistas"))
                    s.topArtists.take(5).forEachIndexed { i, (a, _) -> Item("${i + 1}. $a") }
                }
                Column(Modifier.weight(1f)) {
                    Label(t("Top songs", "Top canciones"))
                    s.topSongs.take(5).forEachIndexed { i, (song, _) -> Item("${i + 1}. ${song.title}") }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row {
                Column(Modifier.weight(1f)) {
                    Label(t("Minutes", "Minutos"))
                    Text("${s.minutes}", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
                }
                Column(Modifier.weight(1f)) {
                    Label(t("Top genre", "Género top"))
                    Text(s.topGenres.firstOrNull()?.first ?: "—", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Button(onClick = {
            scope.launch {
                val bmp = layer.toImageBitmap().asAndroidBitmap()
                shareBitmap(context, bmp)
            }
        }) {
            Icon(Icons.Rounded.Share, null)
            Spacer(Modifier.width(8.dp))
            Text(t("Share", "Compartir"))
        }
    }
}

@Composable
private fun Label(t: String) = Text(t, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)

@Composable
private fun Item(t: String) = Text(t, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

private suspend fun shareBitmap(context: Context, bmp: Bitmap) {
    val file = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        File(dir, "stellar_wrapped.png").also { f -> f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri("wrapped", uri)
    runCatching { context.startActivity(Intent.createChooser(send, t("Share my Wrapped", "Compartir mi Wrapped"))) }
        .onFailure { Toast.makeText(context, t("Couldn't share", "No se pudo compartir"), Toast.LENGTH_SHORT).show() }
}
