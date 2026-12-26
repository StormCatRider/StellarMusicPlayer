package com.stellar.musicplayer.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File

/** Calidad del archivo. HIRES también es sin pérdida: es el mismo criterio del sello dorado. */
enum class AudioQuality { LOSSY, LOSSLESS, HIRES }

/** Filtro Hi-Fi de la búsqueda y de la Biblioteca. */
enum class HifiFilter {
    /** Todo lo sin pérdida, también en calidad CD (incluye Hi-Res). */
    LOSSLESS,

    /** Solo lo que lleva el sello Hi-Res. */
    HIRES;

    fun accepts(q: AudioQuality?): Boolean = when (this) {
        LOSSLESS -> q == AudioQuality.LOSSLESS || q == AudioQuality.HIRES
        HIRES -> q == AudioQuality.HIRES
    }
}

/**
 * Sabe la calidad de cada canción, para poder filtrarlas. MediaStore no da los bits ni los kHz,
 * así que hay que abrir cada archivo. Para que no se sienta:
 * - Empieza hasta que se usa el filtro por primera vez ([start]).
 * - Los formatos que siempre son con pérdida (MP3, OGG…) no se abren.
 * - El resultado se guarda en disco: después solo se revisan las canciones nuevas o modificadas.
 */
object AudioQualityIndex {

    /** [done] de [total] archivos revisados en esta vuelta. */
    data class State(val byId: Map<Long, AudioQuality> = emptyMap(), val done: Int = 0, val total: Int = 0) {
        val working: Boolean get() = done < total
    }

    private class Entry(val size: Long, val quality: AudioQuality)

    /** Formatos que pueden ser sin pérdida (M4A puede traer ALAC o AAC). */
    private val candidates = setOf("FLAC", "OGA", "WAV", "WAVE", "ALAC", "M4A", "M4B", "MP4", "CAF", "AIFF", "AIF", "DSF", "DFF")
    private const val CHUNK = 8

    private lateinit var app: Context
    private lateinit var file: File
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    /** Ruta → calidad ya leída. Solo la toca la corrutina de [start]. */
    private val known = HashMap<String, Entry>()

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    fun init(context: Context) {
        app = context.applicationContext
        file = File(app.filesDir, "audio_quality.txt")
    }

    /** Llamar al mostrar el filtro. Después se mantiene al día solo si cambia la biblioteca. */
    fun start() {
        if (job != null) return
        job = scope.launch {
            load()
            MusicRepository.library.collectLatest { index(it.songs) }
        }
    }

    private suspend fun index(songs: List<Song>) {
        val result = HashMap<Long, AudioQuality>(songs.size)
        val pending = ArrayList<Song>()
        for (s in songs) {
            val saved = known[s.path]
            when {
                s.extension !in candidates -> result[s.id] = AudioQuality.LOSSY
                saved != null && saved.size == s.sizeBytes -> result[s.id] = saved.quality
                else -> pending += s
            }
        }
        _state.value = State(HashMap(result), 0, pending.size)
        if (pending.isEmpty()) return
        try {
            var done = 0
            for (chunk in pending.chunked(CHUNK)) {
                val read = coroutineScope { chunk.map { async { it to qualityOf(it) } }.awaitAll() }
                for ((s, q) in read) {
                    known[s.path] = Entry(s.sizeBytes, q)
                    result[s.id] = q
                }
                done += chunk.size
                _state.value = State(HashMap(result), done, pending.size)
                // Por si se cierra la app a la mitad
                if (done % (CHUNK * 25) == 0) save()
            }
        } finally {
            save()
        }
    }

    private suspend fun qualityOf(song: Song): AudioQuality {
        val info = TrackInfoReader.read(app, song)
        return when {
            info.isHiRes -> AudioQuality.HIRES
            info.lossless -> AudioQuality.LOSSLESS
            else -> AudioQuality.LOSSY
        }
    }

    /** Una línea por canción: calidad, tamaño y ruta, separados por tabulador. */
    private fun save() {
        runCatching {
            val tmp = File(file.path + ".tmp")
            tmp.bufferedWriter().use { w ->
                for ((path, e) in known) if ('\n' !in path) w.write("${e.quality.name}\t${e.size}\t$path\n")
            }
            tmp.renameTo(file)
        }
    }

    private fun load() {
        runCatching {
            if (file.exists()) file.forEachLine { line ->
                val p = line.split('\t', limit = 3)
                val quality = AudioQuality.entries.firstOrNull { it.name == p[0] }
                val size = p.getOrNull(1)?.toLongOrNull()
                if (p.size == 3 && quality != null && size != null) known[p[2]] = Entry(size, quality)
            }
        }
    }
}
