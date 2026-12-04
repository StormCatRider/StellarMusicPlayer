package com.stellar.musicplayer.playback

import com.stellar.musicplayer.data.t
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.stellar.musicplayer.data.MusicRepository
import com.stellar.musicplayer.data.PlaylistStore
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.data.Song
import com.stellar.musicplayer.data.folderDisplayName

/**
 * Árbol de navegación para Android Auto (y cualquier cliente MediaBrowser).
 * Ids: "root", "songs", "albums", "artists", "genres", "folders", "playlists", "favorites",
 * "album:<id>", "artist:<nombre>", "genre:<nombre>", "folder:<ruta>", "playlist:<nombre>".
 * Las canciones dentro de una categoría usan "<padre>|<songId>".
 */
object BrowseTree {
    const val ROOT = "root"
    private const val SONGS = "songs"
    private const val ALBUMS = "albums"
    private const val ARTISTS = "artists"
    private const val GENRES = "genres"
    private const val FOLDERS = "folders"
    private const val PLAYLISTS = "playlists"
    private const val FAVORITES = "favorites"

    private fun browsable(id: String, title: String, subtitle: String? = null, type: Int = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED) =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(type)
                    .build()
            ).build()

    fun root(): MediaItem = browsable(ROOT, "Stellar")

    private fun topLevel(): List<MediaItem> = listOf(
        browsable(FAVORITES, t("Favorites", "Favoritos")),
        browsable(PLAYLISTS, "Playlists", type = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
        browsable(ALBUMS, t("Albums", "Álbumes"), type = MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
        browsable(ARTISTS, t("Artists", "Artistas"), type = MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS),
        browsable(GENRES, t("Genres", "Géneros"), type = MediaMetadata.MEDIA_TYPE_FOLDER_GENRES),
        browsable(FOLDERS, t("Folders", "Carpetas")),
        browsable(SONGS, t("All songs", "Todas las canciones")),
    )

    fun item(id: String): MediaItem? {
        if (id == ROOT) return root()
        topLevel().firstOrNull { it.mediaId == id }?.let { return it }
        if ('|' in id || id.toLongOrNull() != null) {
            val song = MusicRepository.songById(id.substringAfterLast('|').toLongOrNull()) ?: return null
            return song.toMediaItem(id)
        }
        return children(parentOf(id)).firstOrNull { it.mediaId == id }
    }

    private fun parentOf(id: String): String = when {
        id.startsWith("album:") -> ALBUMS
        id.startsWith("artist:") -> ARTISTS
        id.startsWith("genre:") -> GENRES
        id.startsWith("folder:") -> FOLDERS
        id.startsWith("playlist:") -> PLAYLISTS
        else -> ROOT
    }

    fun children(parentId: String): List<MediaItem> {
        val lib = MusicRepository.library.value
        return when (parentId) {
            ROOT -> topLevel()
            ALBUMS -> lib.albums.map {
                browsable("album:${it.id}", it.title, it.artist, MediaMetadata.MEDIA_TYPE_ALBUM)
            }
            ARTISTS -> lib.artists.map {
                browsable("artist:${it.name}", it.name, t("${it.songs.size} songs", "${it.songs.size} canciones"), MediaMetadata.MEDIA_TYPE_ARTIST)
            }
            GENRES -> lib.genres.map {
                browsable("genre:${it.name}", it.name, t("${it.songs.size} songs", "${it.songs.size} canciones"), MediaMetadata.MEDIA_TYPE_GENRE)
            }
            FOLDERS -> lib.folders.sorted().map {
                browsable("folder:$it", folderDisplayName(it), it)
            }
            PLAYLISTS -> PlaylistStore.playlists.value.map {
                browsable("playlist:${it.name}", it.name, t("${it.paths.size} songs", "${it.paths.size} canciones"), MediaMetadata.MEDIA_TYPE_PLAYLIST)
            }
            else -> songsFor(parentId).map { it.toMediaItem("$parentId|${it.id}") }
        }
    }

    fun songsFor(parentId: String): List<Song> {
        val lib = MusicRepository.library.value
        return when {
            parentId == SONGS -> lib.songs
            parentId == FAVORITES -> SettingsStore.state.value.favorites.mapNotNull { MusicRepository.songByPath(it) }
                .sortedBy { it.title.lowercase() }
            parentId.startsWith("album:") -> lib.albums.firstOrNull { it.id.toString() == parentId.removePrefix("album:") }?.songs.orEmpty()
            parentId.startsWith("artist:") -> lib.artists.firstOrNull { it.name == parentId.removePrefix("artist:") }?.songs.orEmpty()
            parentId.startsWith("genre:") -> lib.genres.firstOrNull { it.name == parentId.removePrefix("genre:") }?.songs.orEmpty()
            parentId.startsWith("folder:") -> lib.songsInFolder(parentId.removePrefix("folder:"))
            parentId.startsWith("playlist:") -> PlaylistStore.playlists.value
                .firstOrNull { it.name == parentId.removePrefix("playlist:") }?.songs().orEmpty()
            else -> emptyList()
        }
    }

    /** Convierte cualquier MediaItem entrante en items reproducibles con URI. */
    fun resolve(item: MediaItem): List<MediaItem> {
        val id = item.mediaId
        item.songId()?.let { sid -> return listOfNotNull(MusicRepository.songById(sid)?.toMediaItem()) }
        return songsFor(id).map { it.toMediaItem() }
    }

    /**
     * Si Android Auto pide una sola canción dentro de un álbum/playlist,
     * se carga toda la categoría y empieza en esa canción.
     */
    fun expand(items: List<MediaItem>, startIndex: Int): Pair<List<MediaItem>, Int> {
        if (items.size == 1 && '|' in items[0].mediaId) {
            val parent = items[0].mediaId.substringBeforeLast('|')
            val songId = items[0].songId()
            val songs = songsFor(parent)
            if (songs.isNotEmpty()) {
                val idx = songs.indexOfFirst { it.id == songId }.coerceAtLeast(0)
                return songs.map { it.toMediaItem() } to idx
            }
        }
        return items.flatMap { resolve(it) } to startIndex.coerceAtLeast(0)
    }
}
