package com.stellar.musicplayer.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.stellar.musicplayer.data.Song

/** Convierte una canción en MediaItem. El mediaId es el id de MediaStore. */
fun Song.toMediaItem(mediaId: String = id.toString()): MediaItem =
    MediaItem.Builder()
        .setMediaId(mediaId)
        .setUri(uri)
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setAlbumArtist(albumArtist)
                .setGenre(genre)
                .setTrackNumber(trackInDisc)
                .setDiscNumber(disc)
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .build()
        )
        .build()

/** Los ids pueden venir como "album:5|123" (Android Auto) o "123" (la app). */
fun MediaItem.songId(): Long? = mediaId.substringAfterLast('|').toLongOrNull()
