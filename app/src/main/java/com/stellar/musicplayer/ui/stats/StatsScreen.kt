package com.stellar.musicplayer.ui.stats

import com.stellar.musicplayer.data.t
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stellar.musicplayer.data.StatsCalculator
import com.stellar.musicplayer.data.StatsDb
import com.stellar.musicplayer.data.StatsPeriod
import com.stellar.musicplayer.data.StatsSummary
import com.stellar.musicplayer.ui.components.Artwork
import com.stellar.musicplayer.ui.components.EmptyMessage
import com.stellar.musicplayer.ui.components.SelectableChip

/** Estadísticas: tiempo, racha, horas, tops y descubrimientos. */
@Composable
fun StatsScreen(onBack: () -> Unit, onOpenYearSummary: () -> Unit) {
    var period by rememberSaveable { mutableStateOf(StatsPeriod.MONTH) }
    val version by StatsDb.version.collectAsState()
    val stats by produceState(StatsSummary(), period, version) {
        val (from, to) = StatsCalculator.range(period)
        value = StatsCalculator.compute(from, to)
    }
    val scheme = MaterialTheme.colorScheme

    Column(
        Modifier
            .fillMaxSize()
            .background(scheme.background)
            .systemBarsPadding()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, t("Back", "Volver")) }
            Text(t("Stats", "Estadísticas"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        }
        TabRow(selectedTabIndex = period.ordinal) {
            StatsPeriod.entries.forEach { p ->
                Tab(selected = period == p, onClick = { period = p }, text = { Text(p.label) })
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
            item {
                Button(onClick = onOpenYearSummary, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, null)
                    Spacer(Modifier.width(8.dp))
                    Text(t("See my year in music", "Ver mi año en música"))
                }
            }
            if (stats.plays == 0) {
                item { EmptyMessage(t("No plays in this period yet. Put on some music!", "Aún no hay reproducciones en este periodo. ¡Pon algo de música!")) }
                return@LazyColumn
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigNumber("${stats.minutes}", "minutos", Modifier.weight(1f))
                    BigNumber("${stats.plays}", "reproducciones", Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigNumber("${stats.activeDays}", t("days with music", "días con música"), Modifier.weight(1f))
                    BigNumber("${stats.streak} 🔥", t("days in a row", "días seguidos"), Modifier.weight(1f))
                }
            }
            item {
                Title(t("When do you listen?", "¿A qué hora escuchas?"))
                HourChart(stats.hours)
                stats.favoriteHour?.let {
                    Text(
                        t("Your favorite hour: ${it}:00 · ${StatsCalculator.catPersonality(it).first}", "Tu hora favorita: ${it}:00 · ${StatsCalculator.catPersonality(it).first}"),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            item { Title(t("Top songs", "Top canciones")) }
            items(stats.topSongs.size) { i ->
                val (song, n) = stats.topSongs[i]
                RankRow(i + 1, song.title, t("${song.artist} · $n plays", "${song.artist} · $n veces")) {
                    Artwork(song, Modifier.size(44.dp), sizePx = 160, corner = 6.dp)
                }
            }
            item { Title(t("Top artists", "Top artistas")) }
            items(stats.topArtists.size) { i ->
                val (name, ms) = stats.topArtists[i]
                RankRow(i + 1, name, "${ms / 60_000} min")
            }
            item { Title(t("Top albums", "Top álbumes")) }
            items(stats.topAlbums.size) { i ->
                val (album, ms) = stats.topAlbums[i]
                RankRow(i + 1, album.title, "${album.artist} · ${ms / 60_000} min") {
                    Artwork(album.songs.firstOrNull(), Modifier.size(44.dp), sizePx = 160, corner = 6.dp)
                }
            }
            if (stats.topGenres.isNotEmpty()) {
                item {
                    Title(t("Your genres", "Tus géneros"))
                    val max = stats.topGenres.first().second.coerceAtLeast(1)
                    stats.topGenres.forEach { (g, ms) -> GenreBar(g, ms.toFloat() / max, "${ms / 60_000} min") }
                }
            }
            item {
                Title(t("Discoveries", "Descubrimientos"))
                Text(
                    t("${stats.discoveries.size} songs you heard for the first time", "${stats.discoveries.size} canciones que escuchaste por primera vez"),
                    color = scheme.onSurfaceVariant,
                )
                stats.discoveries.take(5).forEach {
                    Text("• ${it.title} — ${it.artist}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun Title(text: String) {
    Text(
        text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun BigNumber(value: String, label: String, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(14.dp)
    ) {
        Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HourChart(hours: LongArray) {
    val color = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    val max = (hours.maxOrNull() ?: 0L).coerceAtLeast(1L)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(110.dp)
    ) {
        val gap = 3.dp.toPx()
        val w = (size.width - gap * 23) / 24
        hours.forEachIndexed { i, v ->
            val h = size.height * (v.toFloat() / max)
            val x = i * (w + gap)
            drawRoundRect(track, Offset(x, 0f), Size(w, size.height), CornerRadius(w / 2))
            if (h > 0) drawRoundRect(color, Offset(x, size.height - h), Size(w, h), CornerRadius(w / 2))
        }
    }
    Row(Modifier.fillMaxWidth()) {
        listOf("0h", "6h", "12h", "18h", "23h").forEachIndexed { i, l ->
            Text(l, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (i < 4) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun RankRow(rank: Int, title: String, subtitle: String, leading: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "$rank", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(32.dp),
        )
        if (leading != null) {
            leading()
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun GenreBar(name: String, fraction: Float, label: String) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Row {
            Text(name, modifier = Modifier.weight(1f))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                    .height(8.dp)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}
