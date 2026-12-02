package eu.alessandroylongo.lettore.data

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import java.text.Collator
import java.util.Locale

@Immutable
data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val albumArtist: String,
    val album: String,
    val albumId: Long,
    val discNumber: Int,
    val trackNumber: Int,
    val durationMs: Long,
    /** 0 se il tag manca. */
    val year: Int = 0,
) {
    /**
     * Chiave stabile del brano. Gli id di MediaStore cambiano se la scheda SD
     * viene riformattata o la musica ricopiata: playlist e stato di ripresa
     * usano questa chiave, che dipende solo dai tag.
     */
    val key: String = trackKey(albumArtist, album, discNumber, title)

    /** Calcolato al bisogno: tiene la libreria leggera e testabile senza Android. */
    val uri: Uri get() = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
}

internal fun trackKey(albumArtist: String, album: String, disc: Int, title: String): String =
    listOf(albumArtist, album, disc.toString(), title)
        .joinToString(separator = "\u001F") { it.trim().lowercase(Locale.ROOT) }

@Immutable
data class Album(
    val id: Long,
    val title: String,
    val artist: String,
    val tracks: List<Track>,
) {
    val year: Int = tracks.maxOfOrNull { it.year } ?: 0
    val durationMs: Long = tracks.sumOf { it.durationMs }
}

@Immutable
data class Artist(
    val name: String,
    val albums: List<Album>,
) {
    val tracks: List<Track> = albums.flatMap { it.tracks }
}

/** Libreria in memoria, raggruppata e indicizzata una volta sola dopo la lettura. */
@Immutable
class Library(tracks: List<Track>) {
    private val collator = Collator.getInstance(Locale.ITALIAN).apply { strength = Collator.PRIMARY }
    private val byName = Comparator<String> { a, b -> collator.compare(a, b) }

    val songs: List<Track> = tracks.sortedWith(compareBy(byName) { it.title })

    val byKey: Map<String, Track> = tracks.associateBy { it.key }

    val albums: List<Album> = tracks
        .groupBy { it.albumId }
        .map { (id, albumTracks) ->
            val ordered = albumTracks.sortedWith(
                compareBy<Track>({ it.discNumber }, { it.trackNumber }).thenBy(byName) { it.title },
            )
            val first = ordered.first()
            Album(id = id, title = first.album, artist = first.albumArtist, tracks = ordered)
        }
        .sortedWith(compareBy(byName) { it.title })

    val artists: List<Artist> = albums
        .groupBy { it.artist }
        .map { (name, artistAlbums) -> Artist(name, artistAlbums) }
        .sortedWith(compareBy(byName) { it.name })

    /** Ordine delle copertine: per artista, poi per titolo, come sui vecchi iPod. */
    val albumsByArtist: List<Album> = albums.sortedWith(compareBy<Album, String>(byName) { it.artist }.thenBy(byName) { it.title })

    private val albumsById: Map<Long, Album> = albums.associateBy { it.id }
    private val artistsByName: Map<String, Artist> = artists.associateBy { it.name }

    fun album(id: Long): Album? = albumsById[id]

    fun artist(name: String): Artist? = artistsByName[name]

    val isEmpty: Boolean get() = songs.isEmpty()
}
