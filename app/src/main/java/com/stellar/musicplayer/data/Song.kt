package com.stellar.musicplayer.data

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val albumArtist: String,
    val genre: String,
    val durationMs: Long,
    /** Valor de MediaStore: disco * 1000 + pista. */
    val track: Int,
    val year: Int,
    val path: String,
    val mimeType: String,
    val sizeBytes: Long,
    val dateAdded: Long,
) {
    val uri: Uri get() = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
    val folder: String get() = path.substringBeforeLast('/', "")
    val disc: Int get() = if (track >= 1000) track / 1000 else 1
    val trackInDisc: Int get() = if (track >= 1000) track % 1000 else track
    val extension: String get() = path.substringAfterLast('.', "").uppercase()
}

data class Album(
    val id: Long,
    val title: String,
    val artist: String,
    val year: Int,
    val songs: List<Song>,
)

data class Artist(val name: String, val songs: List<Song>) {
    val albumCount: Int get() = songs.map { it.albumId }.distinct().size
}

data class Genre(val name: String, val songs: List<Song>)

data class Library(
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val genres: List<Genre> = emptyList(),
) {
    val folders: Set<String> by lazy { songs.mapTo(HashSet()) { it.folder } }

    /** Carpeta raíz desde donde empieza el explorador (prefijo común). */
    val rootFolder: String by lazy {
        if (folders.isEmpty()) "/" else {
            val parts = folders.map { it.split('/') }
            val first = parts.first()
            var n = first.size
            for (p in parts) {
                var i = 0
                while (i < n && i < p.size && p[i] == first[i]) i++
                n = i
            }
            first.take(n).joinToString("/").ifEmpty { "/" }
        }
    }

    fun subfolders(dir: String): List<Pair<String, Int>> {
        val prefix = if (dir.endsWith("/")) dir else "$dir/"
        val children = LinkedHashSet<String>()
        for (f in folders) {
            if (f.startsWith(prefix)) {
                val next = f.removePrefix(prefix).substringBefore('/')
                if (next.isNotEmpty()) children += prefix + next
            }
        }
        return children.sortedBy { it.lowercase() }.map { child ->
            child to songs.count { it.folder == child || it.folder.startsWith("$child/") }
        }
    }

    fun songsInFolder(dir: String): List<Song> =
        songs.filter { it.folder == dir }.sortedBy { it.path.lowercase() }

    fun songsUnderFolder(dir: String): List<Song> =
        songs.filter { it.folder == dir || it.folder.startsWith("$dir/") }.sortedBy { it.path.lowercase() }
}

fun folderDisplayName(path: String): String {
    val name = path.trimEnd('/').substringAfterLast('/')
    return when {
        path == "/storage/emulated/0" -> t("Internal storage", "Memoria interna")
        path.startsWith("/storage/") && path.count { it == '/' } == 2 && name != "emulated" -> t("SD card ($name)", "Tarjeta SD ($name)")
        name.isEmpty() -> path
        else -> name
    }
}

fun formatDuration(ms: Long): String {
    if (ms <= 0) return "0:00"
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
