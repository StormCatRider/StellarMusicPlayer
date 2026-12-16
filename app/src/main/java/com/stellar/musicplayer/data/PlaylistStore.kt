package com.stellar.musicplayer.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

/** Una playlist guarda rutas de archivo, igual que un .m3u. */
data class Playlist(val name: String, val paths: List<String>) {
    fun songs(): List<Song> = paths.mapNotNull { MusicRepository.songByPath(it) }
}

/**
 * Las playlists se guardan como archivos .m3u reales en la carpeta privada de la app,
 * así importar/exportar es directo.
 */
object PlaylistStore {
    private lateinit var dir: File
    private lateinit var prefs: SharedPreferences
    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists

    /** Nombre de la última playlist a la que se añadió algo: es la del botón rápido de la pantalla de canción. */
    private val _lastUsed = MutableStateFlow<String?>(null)
    val lastUsed: StateFlow<String?> = _lastUsed

    fun init(context: Context) {
        dir = File(context.filesDir, "playlists").apply { mkdirs() }
        prefs = context.getSharedPreferences("stellar_playlists", Context.MODE_PRIVATE)
        _lastUsed.value = prefs.getString("lastUsed", null)
        reload()
    }

    fun reload() {
        _playlists.value = (dir.listFiles { f -> f.extension.equals("m3u", true) } ?: emptyArray())
            .map { f -> Playlist(f.nameWithoutExtension, parseM3u(f.readText())) }
            .sortedBy { it.name.lowercase() }
    }

    private fun fileFor(name: String) = File(dir, sanitize(name) + ".m3u")

    fun sanitize(name: String): String =
        name.trim().replace(Regex("""[\\/:*?"<>|]"""), "_").ifEmpty { "Playlist" }

    fun create(name: String): Playlist {
        val p = Playlist(sanitize(name), emptyList())
        if (!fileFor(p.name).exists()) save(p)
        return p
    }

    fun save(playlist: Playlist) {
        fileFor(playlist.name).writeText(toM3u(playlist))
        reload()
    }

    fun delete(name: String) {
        fileFor(name).delete()
        reload()
    }

    fun addSongs(name: String, songs: List<Song>) {
        val current = _playlists.value.firstOrNull { it.name == name } ?: create(name)
        save(current.copy(paths = current.paths + songs.map { it.path }))
        _lastUsed.value = current.name
        prefs.edit().putString("lastUsed", current.name).apply()
    }

    /** Deshacer de "añadir": quita la última vez que aparece [song] en la playlist. */
    fun removeLast(name: String, song: Song) {
        val index = _playlists.value.firstOrNull { it.name == name }?.paths?.lastIndexOf(song.path) ?: return
        if (index >= 0) removeAt(name, index)
    }

    fun removeAt(name: String, index: Int) {
        val current = _playlists.value.firstOrNull { it.name == name } ?: return
        save(current.copy(paths = current.paths.toMutableList().apply { removeAt(index) }))
    }

    fun toM3u(playlist: Playlist): String = buildString {
        appendLine("#EXTM3U")
        playlist.paths.forEach { path ->
            val s = MusicRepository.songByPath(path)
            if (s != null) appendLine("#EXTINF:${s.durationMs / 1000},${s.artist} - ${s.title}")
            appendLine(path)
        }
    }

    fun parseM3u(text: String): List<String> = text.lineSequence()
        .map { it.trim().removePrefix("﻿") }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .toList()

    /** Importa un .m3u externo; empata cada línea con una canción del teléfono. */
    suspend fun importM3u(context: Context, uri: Uri, name: String): Int = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
        val songs = MusicRepository.library.value.songs
        val resolved = parseM3u(text).mapNotNull { entry -> resolveEntry(entry, songs) }
        save(Playlist(sanitize(name), resolved))
        resolved.size
    }

    private fun resolveEntry(entry: String, songs: List<Song>): String? {
        val normalized = entry.replace('\\', '/').removePrefix("file://")
        MusicRepository.songByPath(normalized)?.let { return it.path }
        val tail = normalized.trimStart('.', '/')
        songs.firstOrNull { it.path.endsWith("/$tail", ignoreCase = true) }?.let { return it.path }
        val fileName = tail.substringAfterLast('/')
        return songs.firstOrNull { it.path.substringAfterLast('/').equals(fileName, ignoreCase = true) }?.path
    }

    suspend fun exportM3u(context: Context, uri: Uri, playlist: Playlist) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter()?.use { it.write(toM3u(playlist)) }
    }
}
