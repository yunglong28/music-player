package eu.alessandroylongo.lettore.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import eu.alessandroylongo.lettore.data.Library
import eu.alessandroylongo.lettore.data.Playlist
import eu.alessandroylongo.lettore.data.PlaylistOps
import eu.alessandroylongo.lettore.data.Track
import eu.alessandroylongo.lettore.graph
import eu.alessandroylongo.lettore.playback.PlayerConnection
import eu.alessandroylongo.lettore.ui.theme.Metrics
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.random.Random

class MainViewModel(
    app: Application,
    private val savedState: SavedStateHandle,
) : AndroidViewModel(app) {

    private val graph = app.graph

    val library: StateFlow<Library?> = graph.library.library
    val playlists: StateFlow<List<Playlist>> = graph.playlists.playlists
    val player = PlayerConnection(app, viewModelScope)

    val stack = mutableStateListOf<Route>().apply { addAll(restoreStack()) }

    var hasPermission by mutableStateOf(false)
        private set

    var dialog by mutableStateOf<DialogState?>(null)
        private set

    // --- Navigazione ---

    fun push(route: Route) {
        stack.add(route)
        persistStack()
    }

    /** Torna indietro di un livello. Dal menu principale non si esce. */
    fun pop() {
        if (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
            persistStack()
        }
    }

    private fun restoreStack(): List<Route> =
        savedState.get<String>(STACK_KEY)
            ?.let { runCatching { json.decodeFromString(stackSerializer, it) }.getOrNull() }
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(Route.Menu)

    private fun persistStack() {
        savedState[STACK_KEY] = json.encodeToString(stackSerializer, stack.toList())
    }

    private fun showNowPlaying() {
        if (stack.lastOrNull() != Route.NowPlaying) push(Route.NowPlaying)
    }

    // --- Libreria ---

    fun onPermissionChecked(granted: Boolean) {
        hasPermission = granted
        if (granted) {
            graph.library.observe(graph.appScope)
            viewModelScope.launch { graph.library.refresh() }
        }
    }

    suspend fun artwork(key: String): ImageBitmap? {
        val track = library.value?.byKey?.get(key) ?: return null
        return graph.artwork.load(track, Metrics.ArtworkPx)
    }

    // --- Riproduzione ---

    fun play(tracks: List<Track>, index: Int) {
        if (tracks.isEmpty()) return
        player.play(tracks, index)
        showNowPlaying()
    }

    fun shuffle(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        player.play(tracks, Random.nextInt(tracks.size), shuffle = true)
        showNowPlaying()
    }

    // --- Playlist ---

    /** Brani della playlist presenti in libreria, con la loro posizione nella playlist salvata. */
    fun resolve(playlist: Playlist): List<IndexedValue<Track>> =
        PlaylistOps.resolve(playlist, library.value?.byKey.orEmpty())

    fun addToPlaylist(playlistId: String, keys: List<String>) {
        graph.playlists.add(playlistId, keys)
        pop()
    }

    fun requestNewPlaylist(pendingKeys: List<String>) {
        dialog = DialogState.NewPlaylist(pendingKeys)
    }

    fun createPlaylist(name: String, pendingKeys: List<String>) {
        if (name.isBlank()) return
        graph.playlists.create(name, pendingKeys)
        dialog = null
        if (stack.lastOrNull() is Route.AddToPlaylist) pop()
    }

    fun requestDeletePlaylist(playlist: Playlist) {
        dialog = DialogState.DeletePlaylist(playlist.id, playlist.name)
    }

    fun deletePlaylist(playlistId: String) {
        graph.playlists.delete(playlistId)
        dialog = null
    }

    fun requestRemoveFromPlaylist(playlistId: String, index: Int, title: String) {
        dialog = DialogState.RemoveFromPlaylist(playlistId, index, title)
    }

    fun removeFromPlaylist(playlistId: String, index: Int) {
        graph.playlists.removeAt(playlistId, index)
        dialog = null
    }

    fun dismissDialog() {
        dialog = null
    }

    override fun onCleared() {
        player.release()
    }

    private companion object {
        const val STACK_KEY = "stack"
        val json = Json { ignoreUnknownKeys = true }
        val stackSerializer = ListSerializer(Route.serializer())
    }
}
