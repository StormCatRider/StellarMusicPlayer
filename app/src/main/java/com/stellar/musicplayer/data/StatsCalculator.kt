package com.stellar.musicplayer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

enum class StatsPeriod(val label: String) { WEEK("Semana"), MONTH("Mes"), YEAR("Año"), ALL("Siempre") }

data class StatsSummary(
    val totalMs: Long = 0,
    val plays: Int = 0,
    val activeDays: Int = 0,
    val streak: Int = 0,
    /** Minutos escuchados por hora del día (0..23). */
    val hours: LongArray = LongArray(24),
    val topSongs: List<Pair<Song, Int>> = emptyList(),
    val topArtists: List<Pair<String, Long>> = emptyList(),
    val topAlbums: List<Pair<Album, Long>> = emptyList(),
    val topGenres: List<Pair<String, Long>> = emptyList(),
    val discoveries: List<Song> = emptyList(),
) {
    val minutes: Long get() = totalMs / 60_000
    val favoriteHour: Int? get() = hours.indices.maxByOrNull { hours[it] }?.takeIf { hours[it] > 0 }
}

object StatsCalculator {

    fun range(period: StatsPeriod, year: Int = LocalDate.now().year): Pair<Long, Long> {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        fun ms(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = ms(today.plusDays(1))
        return when (period) {
            StatsPeriod.WEEK -> ms(today.minusDays(6)) to end
            StatsPeriod.MONTH -> ms(today.minusDays(29)) to end
            StatsPeriod.YEAR -> ms(LocalDate.of(year, 1, 1)) to ms(LocalDate.of(year + 1, 1, 1))
            StatsPeriod.ALL -> 0L to end
        }
    }

    suspend fun compute(from: Long, to: Long): StatsSummary = withContext(Dispatchers.IO) {
        val events = StatsDb.events(from, to).filter { !it.skipped }
        if (events.isEmpty()) return@withContext StatsSummary()
        val lib = MusicRepository.library.value
        val hours = LongArray(24)
        val days = HashSet<Long>()
        val songPlays = HashMap<String, Int>()
        val songMs = HashMap<String, Long>()
        for (e in events) {
            hours[StatsDb.hourOf(e.ts)] += e.listenedMs / 60_000
            days += StatsDb.dayOf(e.ts)
            songPlays[e.path] = (songPlays[e.path] ?: 0) + 1
            songMs[e.path] = (songMs[e.path] ?: 0L) + e.listenedMs
        }

        // Racha: días seguidos hasta hoy (o hasta el último día del periodo)
        val lastDay = minOf(LocalDate.now().toEpochDay(), StatsDb.dayOf(to - 1))
        var streak = 0
        var d = lastDay
        while (d in days) { streak++; d-- }

        val songOf = { path: String -> MusicRepository.songByPath(path) }
        val topSongs = songPlays.entries.sortedByDescending { it.value }.mapNotNull { (p, n) -> songOf(p)?.let { it to n } }.take(10)

        val artistMs = HashMap<String, Long>()
        val genreMs = HashMap<String, Long>()
        val albumMs = HashMap<Long, Long>()
        for ((p, ms) in songMs) {
            val s = songOf(p) ?: continue
            artistMs[s.artist] = (artistMs[s.artist] ?: 0L) + ms
            if (s.genre != "Sin género") genreMs[s.genre] = (genreMs[s.genre] ?: 0L) + ms
            albumMs[s.albumId] = (albumMs[s.albumId] ?: 0L) + ms
        }
        val albumsById = lib.albums.associateBy { it.id }

        val firsts = StatsDb.firstPlays()
        val discoveries = firsts.filter { it.value in from until to }
            .keys.mapNotNull { songOf(it) }

        StatsSummary(
            totalMs = events.sumOf { it.listenedMs },
            plays = events.size,
            activeDays = days.size,
            streak = streak,
            hours = hours,
            topSongs = topSongs,
            topArtists = artistMs.entries.sortedByDescending { it.value }.take(10).map { it.key to it.value },
            topAlbums = albumMs.entries.sortedByDescending { it.value }.mapNotNull { (id, ms) -> albumsById[id]?.let { it to ms } }.take(10),
            topGenres = genreMs.entries.sortedByDescending { it.value }.take(8).map { it.key to it.value },
            discoveries = discoveries,
        )
    }

    /** "Personalidad" según la hora favorita (para el Wrapped). */
    fun catPersonality(hour: Int?): Pair<String, String> = when (hour) {
        null -> "Gato curioso" to "Apenas empiezas tu historia musical"
        in 5..10 -> "Gato madrugador" to "La música te acompaña desde temprano"
        in 11..17 -> "Gato de tarde" to "Tus mejores horas son a media tarde"
        in 18..21 -> "Gato del atardecer" to "Cierras el día con tu música"
        else -> "Gato nocturno" to "Cuando todos duermen, tú escuchas"
    }
}
