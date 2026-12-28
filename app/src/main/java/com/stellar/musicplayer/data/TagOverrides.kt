package com.stellar.musicplayer.data

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Etiquetas editadas que Android todavía no refleja.
 *
 * La biblioteca sale del índice de música de Android (MediaStore), y a veces Android no vuelve a
 * leer un archivo aunque haya cambiado. En ese caso Stellar recuerda aquí lo que se escribió y lo
 * muestra en lugar del dato viejo. Solo vale mientras el archivo siga igual (tamaño y fecha): si
 * otra app lo modifica después, manda otra vez lo que diga Android.
 */
object TagOverrides {
    data class Tags(
        val title: String, val artist: String, val album: String, val albumArtist: String,
        val genre: String, val year: Int, val track: Int,
        val size: Long = 0, val modified: Long = 0,
    )

    private lateinit var file: File
    @Volatile private var byPath: Map<String, Tags> = emptyMap()

    fun init(context: Context) {
        file = File(context.filesDir, "tag_overrides.json")
        byPath = runCatching {
            if (!file.exists()) return@runCatching emptyMap()
            val json = JSONObject(file.readText())
            json.keys().asSequence().associateWith { path ->
                val o = json.getJSONObject(path)
                Tags(
                    o.getString("title"), o.getString("artist"), o.getString("album"), o.getString("albumArtist"),
                    o.getString("genre"), o.getInt("year"), o.getInt("track"), o.getLong("size"), o.getLong("modified"),
                )
            }
        }.getOrDefault(emptyMap())
    }

    @Synchronized
    fun put(path: String, tags: Tags) {
        val f = File(path)
        write(byPath + (path to tags.copy(size = f.length(), modified = f.lastModified())))
    }

    @Synchronized
    fun remove(path: String) {
        if (path in byPath) write(byPath - path)
    }

    private fun write(new: Map<String, Tags>) {
        byPath = new
        runCatching {
            val json = JSONObject()
            for ((path, o) in new) json.put(
                path,
                JSONObject().put("title", o.title).put("artist", o.artist).put("album", o.album)
                    .put("albumArtist", o.albumArtist).put("genre", o.genre).put("year", o.year)
                    .put("track", o.track).put("size", o.size).put("modified", o.modified),
            )
            file.writeText(json.toString())
        }
    }

    /** Pone los datos recordados encima de lo que dio Android. */
    fun apply(songs: List<Song>): List<Song> {
        val all = byPath
        if (all.isEmpty()) return songs
        // Álbumes que ya existen, para que la canción caiga en el correcto
        val albumIds = HashMap<Pair<String, String>, Long>()
        for (s in songs) if (s.path !in all) albumIds.putIfAbsent(s.album to s.albumArtist, s.albumId)
        return songs.map { s ->
            val o = all[s.path] ?: return@map s
            val f = File(s.path)
            if (f.length() != o.size || f.lastModified() != o.modified) return@map s
            val edited = edited(s, o)
            if (edited.album == s.album && edited.albumArtist == s.albumArtist) return@map edited
            val key = edited.album to edited.albumArtist
            // Álbum nuevo: id propio negativo, para no chocar con los de Android
            edited.copy(albumId = albumIds.getOrPut(key) { -1L - (key.hashCode().toLong() and 0xFFFFFFFFL) })
        }
    }

    /** Cómo debe verse [s] con las etiquetas [o]. Título, artista o álbum vacíos dejan lo que diga Android. */
    fun edited(s: Song, o: Tags): Song {
        val artist = o.artist.ifBlank { s.artist }
        return s.copy(
            title = o.title.ifBlank { s.title },
            artist = artist,
            album = o.album.ifBlank { s.album },
            albumArtist = o.albumArtist.ifBlank { artist },
            genre = o.genre.ifBlank { t("No genre", "Sin género") },
            year = o.year,
            // MediaStore guarda disco * 1000 + pista: se conserva el disco
            track = if (s.track >= 1000) s.track / 1000 * 1000 + o.track else o.track,
        )
    }
}
