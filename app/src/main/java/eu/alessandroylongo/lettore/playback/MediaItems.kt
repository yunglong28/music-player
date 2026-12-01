package eu.alessandroylongo.lettore.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import eu.alessandroylongo.lettore.data.ArtworkLoader
import eu.alessandroylongo.lettore.data.Track

/** Il mediaId è la chiave stabile del brano: serve a ritrovarlo dopo un riavvio. */
fun Track.toMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(key)
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setAlbumArtist(albumArtist)
                .setTrackNumber(trackNumber)
                .setDiscNumber(discNumber)
                .setArtworkUri(ArtworkLoader.albumArtUri(albumId))
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .build(),
        )
        .build()
