package com.stellar.musicplayer.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Lee toda la música del teléfono desde MediaStore (100 % offline)
 * y arma álbumes, artistas, géneros y carpetas en memoria.
 */
object MusicRepository {

    private lateinit var app: Context
    private val mutex = Mutex()

    private val _library = MutableStateFlow(Library())
    val library: StateFlow<Library> = _library

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning

    /** Todas las canciones del teléfono, sin aplicar el filtro de carpetas. */
    @Volatile private var rawSongs: List<Song> = emptyList()
    @Volatile private var byId: Map<Long, Song> = emptyMap()
    @Volatile private var byPath: Map<String, Song> = emptyMap()
    @Volatile var loaded: Boolean = false
        private set

    fun init(context: Context) {
        app = context.applicationContext
        watchPhone()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var rescan: Job? = null

    /**
     * Vuelve a leer la música cuando cambia en el teléfono (canciones nuevas o borradas).
     * Espera a que pasen unos segundos sin cambios: al copiar un disco llegan muchos avisos seguidos.
     */
    private fun watchPhone() {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                if (!loaded) return
                rescan?.cancel()
                rescan = scope.launch {
                    delay(RESCAN_DELAY_MS)
                    // Aparte: si llega otro aviso, se cancela la espera pero no una lectura ya empezada
                    scope.launch { runCatching { scan() } }
                }
            }
        }
        runCatching { app.contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, observer) }
    }

    private const val RESCAN_DELAY_MS = 4_000L

    fun audioPermission(): String =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(app, audioPermission()) == PackageManager.PERMISSION_GRANTED

    fun songById(id: Long?): Song? = id?.let { byId[it] }
    fun songByPath(path: String): Song? = byPath[path]

    suspend fun ensureLoaded() {
        if (!loaded) scan()
    }

    suspend fun scan(): Library = mutex.withLock {
        if (!hasPermission()) return@withLock _library.value
        _scanning.value = true
        try {
            rawSongs = withContext(Dispatchers.IO) { querySongs() }
            val lib = applyFolderFilter()
            loaded = true
            lib
        } finally {
            _scanning.value = false
        }
    }

    /** Vuelve a filtrar con las carpetas excluidas sin re-escanear el teléfono. */
    suspend fun applyFolderFilter(): Library = withContext(Dispatchers.Default) {
        val excluded = SettingsStore.state.value.excludedFolders
        val songs = if (excluded.isEmpty()) rawSongs else rawSongs.filter { s ->
            excluded.none { ex -> s.folder == ex || s.folder.startsWith("$ex/") }
        }
        val lib = buildLibrary(songs)
        byId = songs.associateBy { it.id }
        byPath = songs.associateBy { it.path }
        _library.value = lib
        lib
    }

    /** Carpetas que contienen música (sin filtrar), con número de canciones directas. */
    fun allMusicFolders(): List<Pair<String, Int>> =
        rawSongs.groupingBy { it.folder }.eachCount().toList().sortedBy { it.first.lowercase() }

    private fun clean(value: String?, fallback: String): String =
        if (value.isNullOrBlank() || value == MediaStore.UNKNOWN_STRING) fallback else value

    private fun querySongs(): List<Song> {
        val minMs = SettingsStore.state.value.minDurationSec * 1000L
        val cols = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED,
        )
        if (Build.VERSION.SDK_INT >= 30) {
            cols += MediaStore.Audio.Media.ALBUM_ARTIST
            cols += MediaStore.Audio.Media.GENRE
        }
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ?"
        val genresLegacy = if (Build.VERSION.SDK_INT < 30) queryGenresLegacy() else emptyMap()
        val out = ArrayList<Song>()

        app.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            cols.toTypedArray(),
            selection,
            arrayOf(minMs.toString()),
            null
        )?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val iAlbum = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val iAlbumId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val iDur = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val iTrack = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val iYear = c.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
            val iData = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val iMime = c.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
            val iSize = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val iDate = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val iAlbumArtist = c.getColumnIndex("album_artist")
            val iGenre = c.getColumnIndex("genre")

            while (c.moveToNext()) {
                val id = c.getLong(iId)
                val path = c.getString(iData) ?: continue
                val artist = clean(c.getString(iArtist), t("Unknown artist", "Artista desconocido"))
                val albumArtist = if (iAlbumArtist >= 0) clean(c.getString(iAlbumArtist), artist) else artist
                val genre = if (iGenre >= 0) clean(c.getString(iGenre), t("No genre", "Sin género"))
                else genresLegacy[id] ?: t("No genre", "Sin género")
                out += Song(
                    id = id,
                    title = clean(c.getString(iTitle), path.substringAfterLast('/').substringBeforeLast('.')),
                    artist = artist,
                    album = clean(c.getString(iAlbum), t("Unknown album", "Álbum desconocido")),
                    albumId = c.getLong(iAlbumId),
                    albumArtist = albumArtist,
                    genre = genre,
                    durationMs = c.getLong(iDur),
                    track = c.getInt(iTrack),
                    year = c.getInt(iYear),
                    path = path,
                    mimeType = c.getString(iMime) ?: "",
                    sizeBytes = c.getLong(iSize),
                    dateAdded = c.getLong(iDate),
                )
            }
        }
        return TagOverrides.apply(out).sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    }

    /** Android 10 no tiene la columna GENRE: se consulta la tabla de géneros. */
    @Suppress("DEPRECATION")
    private fun queryGenresLegacy(): Map<Long, String> {
        val map = HashMap<Long, String>()
        runCatching {
            app.contentResolver.query(
                MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME),
                null, null, null
            )?.use { g ->
                while (g.moveToNext()) {
                    val genreId = g.getLong(0)
                    val name = g.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                    app.contentResolver.query(
                        MediaStore.Audio.Genres.Members.getContentUri("external", genreId),
                        arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID),
                        null, null, null
                    )?.use { m -> while (m.moveToNext()) map[m.getLong(0)] = name }
                }
            }
        }
        return map
    }

    private fun buildLibrary(songs: List<Song>): Library {
        val trackOrder = compareBy<Song>({ it.disc }, { it.trackInDisc }, { it.title.lowercase() })
        val albums = songs.groupBy { it.albumId }.map { (id, list) ->
            val sorted = list.sortedWith(trackOrder)
            Album(
                id = id,
                title = sorted.first().album,
                artist = sorted.groupingBy { it.albumArtist }.eachCount().maxByOrNull { it.value }?.key
                    ?: sorted.first().artist,
                year = sorted.maxOf { it.year },
                songs = sorted,
            )
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })

        val artists = songs.groupBy { it.artist }.map { (name, list) ->
            Artist(name, list.sortedWith(compareBy<Song>({ it.album.lowercase() }).then(trackOrder)))
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })

        val genres = songs.groupBy { it.genre }.map { (name, list) -> Genre(name, list) }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })

        return Library(songs, albums, artists, genres)
    }
}
