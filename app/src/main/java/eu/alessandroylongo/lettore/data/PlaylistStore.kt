package eu.alessandroylongo.lettore.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.util.UUID

@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val trackKeys: List<String> = emptyList(),
)

/** Playlist create sul telefono, salvate in un file JSON privato dell'app. */
class PlaylistStore(context: Context, private val scope: CoroutineScope) {

    private val file = JsonFile(File(context.filesDir, "playlists.json"), ListSerializer(Playlist.serializer()))

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    init {
        scope.launch { _playlists.value = file.read().orEmpty() }
    }

    fun create(name: String, trackKeys: List<String> = emptyList()): Playlist {
        val playlist = Playlist(UUID.randomUUID().toString(), name.trim(), trackKeys)
        mutate { it + playlist }
        return playlist
    }

    fun add(playlistId: String, trackKeys: List<String>) = mutate { PlaylistOps.add(it, playlistId, trackKeys) }

    fun removeAt(playlistId: String, index: Int) = mutate { PlaylistOps.removeAt(it, playlistId, index) }

    fun delete(playlistId: String) = mutate { PlaylistOps.delete(it, playlistId) }

    private fun mutate(transform: (List<Playlist>) -> List<Playlist>) {
        _playlists.update(transform)
        val snapshot = _playlists.value
        scope.launch { file.write(snapshot) }
    }
}

/** Trasformazioni pure sulle playlist: separate dal salvataggio per poterle testare. */
internal object PlaylistOps {
    fun add(list: List<Playlist>, playlistId: String, trackKeys: List<String>): List<Playlist> =
        list.map { if (it.id == playlistId) it.copy(trackKeys = it.trackKeys + trackKeys) else it }

    fun removeAt(list: List<Playlist>, playlistId: String, index: Int): List<Playlist> =
        list.map { playlist ->
            if (playlist.id != playlistId || index !in playlist.trackKeys.indices) {
                playlist
            } else {
                playlist.copy(trackKeys = playlist.trackKeys.filterIndexed { i, _ -> i != index })
            }
        }

    fun delete(list: List<Playlist>, playlistId: String): List<Playlist> = list.filterNot { it.id == playlistId }

    /** Brani presenti in libreria, ciascuno con la sua posizione nella playlist salvata. */
    fun resolve(playlist: Playlist, byKey: Map<String, Track>): List<IndexedValue<Track>> =
        playlist.trackKeys.mapIndexedNotNull { index, key -> byKey[key]?.let { IndexedValue(index, it) } }
}
