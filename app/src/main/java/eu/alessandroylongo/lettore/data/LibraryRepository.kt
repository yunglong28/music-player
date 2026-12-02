package eu.alessandroylongo.lettore.data

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import eu.alessandroylongo.lettore.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Legge la musica dall'indice di sistema (MediaStore): memoria interna e scheda SD. */
class LibraryRepository(private val context: Context) {

    private val _library = MutableStateFlow<Library?>(null)
    val library: StateFlow<Library?> = _library.asStateFlow()

    private val mutex = Mutex()

    /** Rilegge l'indice. Senza permesso lascia la libreria com'è. */
    suspend fun refresh() {
        mutex.withLock {
            // Lettura e ordinamento fuori dal thread dell'interfaccia: con migliaia
            // di brani il raggruppamento non deve mai bloccare lo scorrimento.
            val library = withContext(Dispatchers.IO) { runCatching { Library(query()) }.getOrNull() } ?: return
            _library.value = library
        }
    }

    private var observing = false

    /**
     * Si aggiorna da solo quando il sistema indicizza file nuovi, per esempio
     * dopo una copia dal computer. Le notifiche arrivano a raffica durante una
     * copia: si rilegge una volta sola, quando si calmano.
     */
    @OptIn(FlowPreview::class)
    fun observe(scope: CoroutineScope) {
        if (observing) return
        observing = true
        val changes = Channel<Unit>(Channel.CONFLATED)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                changes.trySend(Unit)
            }
        }
        context.contentResolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            /* notifyForDescendants = */ true,
            observer,
        )
        scope.launch {
            changes.receiveAsFlow().debounce(REFRESH_DEBOUNCE_MS).collect { refresh() }
        }
    }

    suspend fun ensureLoaded(): Library? {
        if (_library.value == null) refresh()
        return _library.value
    }

    private fun query(): List<Track> {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val hasAlbumArtist = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.YEAR)
            if (hasAlbumArtist) add(ALBUM_ARTIST)
            add(DATA)
        }.toTypedArray()

        val unknownArtist = context.getString(R.string.unknown_artist)
        val unknownAlbum = context.getString(R.string.unknown_album)
        val tracks = mutableListOf<Track>()

        context.contentResolver.query(
            collection,
            projection,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            null,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
            val albumArtistCol = if (hasAlbumArtist) cursor.getColumnIndex(ALBUM_ARTIST) else -1
            val dataCol = cursor.getColumnIndex(DATA)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                // File senza tag (WAV, rip vecchi): nomi ricavati da Artista/Album/NN Titolo.
                val folders = foldersFromPath(if (dataCol >= 0) cursor.getString(dataCol) else null)
                val tagArtist = cursor.getString(artistCol).clean()
                val artist = tagArtist ?: folders.artist ?: unknownArtist
                val albumArtist = (if (albumArtistCol >= 0) cursor.getString(albumArtistCol).clean() else null) ?: artist
                // MediaStore codifica disco e traccia insieme: 2005 = disco 2, traccia 5.
                val rawTrack = cursor.getInt(trackCol)
                val rawTitle = cursor.getString(titleCol).clean() ?: "#$id"
                // Solo per file senza tag: "99 Luftballons" con i tag resta com'è.
                val title = if (tagArtist == null) splitTrackNumber(rawTitle, rawTrack % 1000) else rawTrack % 1000 to rawTitle
                tracks += Track(
                    id = id,
                    title = title.second,
                    artist = artist,
                    albumArtist = albumArtist,
                    album = cursor.getString(albumCol).clean() ?: folders.album ?: unknownAlbum,
                    albumId = cursor.getLong(albumIdCol),
                    discNumber = rawTrack / 1000,
                    trackNumber = title.first,
                    durationMs = cursor.getLong(durationCol),
                    year = cursor.getInt(yearCol),
                )
            }
        }
        return tracks
    }

    private fun String?.clean(): String? =
        this?.trim()?.takeIf { it.isNotEmpty() && it != MediaStore.UNKNOWN_STRING }

    private companion object {
        const val ALBUM_ARTIST = "album_artist"

        /** Percorso del file: deprecato da Android 10 ma ancora compilato, serve solo come riserva. */
        const val DATA = "_data"
        const val REFRESH_DEBOUNCE_MS = 2_000L
    }
}
