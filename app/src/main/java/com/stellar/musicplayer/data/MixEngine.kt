package com.stellar.musicplayer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.ln
import kotlin.math.pow
import kotlin.random.Random

data class Mix(
    val id: String,
    val title: String,
    val subtitle: String,
    val songs: List<Song>,
    /** Para elegir el color de la tarjeta. */
    val hue: Float,
    /** "¿Por qué esta canción?": razón corta por id de canción (se muestra si está activado en Ajustes). */
    val reasons: Map<Long, String> = emptyMap(),
)

/**
 * Mezclas del día: se generan una vez al día (misma semilla todo el día, cambian a medianoche).
 * Pesan: reproducciones, saltos, favoritos y los botones 😺 / 😾.
 */
object MixEngine {
    private var cacheKey: String? = null
    private var cache: List<Mix> = emptyList()

    private const val DAY_MS = 86_400_000L

    suspend fun mixes(force: Boolean = false): List<Mix> = withContext(Dispatchers.Default) {
        val lib = MusicRepository.library.value
        val today = LocalDate.now().toEpochDay()
        val key = "$today:${lib.songs.size}:${TasteStore.prefsFlow.value.hashCode()}:${I18n.spanish}"
        if (!force && key == cacheKey) return@withContext cache
        val result = build(lib, today)
        cacheKey = key
        cache = result
        result
    }

    private fun build(lib: Library, today: Long): List<Mix> {
        val songs = lib.songs
        if (songs.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val stats = StatsDb.aggregates()
        val taste = TasteStore.prefsFlow.value
        val favs = SettingsStore.state.value.favorites

        fun weight(s: Song): Double {
            val pref = taste[s.path] ?: TasteStore.NORMAL
            if (pref <= TasteStore.NEVER) return 0.0
            var w = 1.0
            stats[s.path]?.let { a ->
                w += ln(1.0 + a.plays) * 0.8
                val total = a.plays + a.skips
                if (total >= 3) w *= 1.0 - 0.7 * a.skips.toDouble() / total
                if (now - a.lastPlayed < 2 * DAY_MS) w *= 0.5 // no repetir lo de ayer
            }
            if (s.path in favs) w *= 1.8
            w *= TasteStore.multiplier(pref)
            return w.coerceAtLeast(0.0)
        }

        /** Razón principal por la que [s] está en un mix; [context] = razón propia del mix. */
        fun reason(s: Song, context: String?): String {
            val parts = ArrayList<String>(3)
            val pref = taste[s.path] ?: TasteStore.NORMAL
            if (pref > 0) parts += t("You gave it ${TasteStore.label(pref)}", "Le diste ${TasteStore.label(pref)}")
            if (s.path in favs) parts += t("It's in your favorites", "Está en tus favoritas")
            val a = stats[s.path]
            when {
                a == null -> parts += t("You've never heard it", "Nunca la has escuchado")
                now - a.lastPlayed > 45 * DAY_MS -> parts += t("You haven't heard it in ${(now - a.lastPlayed) / DAY_MS} days", "No la escuchas desde hace ${(now - a.lastPlayed) / DAY_MS} días")
                a.plays >= 5 -> parts += t("You've heard it ${a.plays} times", "La has escuchado ${a.plays} veces")
            }
            if (pref < 0) parts += t("You gave it ${TasteStore.label(pref)}, it'll show up less", "Le diste ${TasteStore.label(pref)}, saldrá poco")
            context?.let { parts.add(0, it) }
            return parts.take(2).joinToString(" · ").ifEmpty { t("Picked at random for variety", "Elegida al azar para variar") }
        }
        fun reasons(list: List<Song>, context: (Song) -> String? = { null }) =
            list.associate { it.id to reason(it, context(it)) }

        val mixes = ArrayList<Mix>()
        var n = 0
        fun rnd() = Random(today * 31 + (n++))

        // 1) Tu mezcla del día
        val daily = weightedSample(songs, 40, rnd(), ::weight)
        mixes += Mix(
            "daily", t("Your mix of the day", "Tu mezcla del día"), t("What you love + something new", "Lo que más te gusta + algo nuevo"),
            daily, 0.75f, reasons(daily),
        )

        // 2) Mixes por género (según tiempo escuchado o, si no hay historial, por cantidad)
        val genreScore = songs.groupBy { it.genre }
            .filterKeys { it != t("No genre", "Sin género") }
            .filterValues { it.size >= 8 }
            .mapValues { (_, list) -> list.sumOf { (stats[it.path]?.listenedMs ?: 0L) + 1_000L } }
        genreScore.entries.sortedByDescending { it.value }.take(3).forEachIndexed { i, (genre, _) ->
            val pool = songs.filter { it.genre == genre }
            val picked = weightedSample(pool, 30, rnd(), ::weight)
            if (picked.size >= 6) {
                mixes += Mix(
                    "genre:$genre", "Mix $genre", topArtists(picked), picked, (0.05f + i * 0.28f) % 1f,
                    reasons(picked) { t("It's $genre, one of your most played genres", "Es de $genre, uno de tus géneros más escuchados") },
                )
            }
        }

        // 3) Mix del artista que más escuchas
        if (stats.isNotEmpty()) {
            val topArtist = songs.groupBy { it.artist }
                .mapValues { (_, l) -> l.sumOf { stats[it.path]?.listenedMs ?: 0L } }
                .filterValues { it > 0 }
                .maxByOrNull { it.value }?.key
            if (topArtist != null) {
                val own = songs.filter { it.artist == topArtist }
                val genres = own.map { it.genre }.toSet()
                val similar = songs.filter { it.artist != topArtist && it.genre in genres }
                val picked = (weightedSample(own, 15, rnd(), ::weight) + weightedSample(similar, 15, rnd(), ::weight))
                    .shuffled(rnd())
                if (picked.size >= 6) mixes += Mix(
                    "artist:$topArtist", t("$topArtist Mix", "Mix de $topArtist"), t("And similar artists", "Y artistas parecidos"), picked, 0.55f,
                    reasons(picked) { s ->
                        if (s.artist == topArtist) t("$topArtist is your most played artist", "$topArtist es tu artista más escuchado")
                        else t("It's ${s.genre}, like $topArtist", "Es ${s.genre}, como $topArtist")
                    },
                )
            }
        }

        // 4) Redescubre: lo que no oyes hace tiempo o nunca has oído
        val old = songs.filter { s -> stats[s.path]?.let { now - it.lastPlayed > 45 * DAY_MS } == true }
        val never = songs.filter { it.path !in stats }
        val rediscoverPool = if (old.size >= 25) old else old + never
        val rediscover = weightedSample(rediscoverPool, 30, rnd(), ::weight)
        if (rediscover.size >= 6) {
            mixes += Mix("rediscover", t("Rediscover", "Redescubre"), t("Songs you had forgotten", "Canciones que tenías olvidadas"), rediscover, 0.35f, reasons(rediscover))
        }

        return mixes.take(6)
    }

    private fun topArtists(songs: List<Song>): String =
        songs.groupingBy { it.artist }.eachCount().entries.sortedByDescending { it.value }
            .take(3).joinToString(", ") { it.key }

    /** Muestreo ponderado sin reemplazo (Efraimidis–Spirakis). */
    private fun weightedSample(pool: List<Song>, k: Int, random: Random, weight: (Song) -> Double): List<Song> =
        pool.mapNotNull { s ->
            val w = weight(s)
            if (w <= 0.0) null else s to random.nextDouble().pow(1.0 / w)
        }.sortedByDescending { it.second }.take(k).map { it.first }
}
