package eu.alessandroylongo.lettore.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import eu.alessandroylongo.lettore.data.ArtworkLoader
import eu.alessandroylongo.lettore.data.Library
import eu.alessandroylongo.lettore.data.Playlist
import eu.alessandroylongo.lettore.data.PlaylistOps
import eu.alessandroylongo.lettore.data.Track
import eu.alessandroylongo.lettore.graph
import eu.alessandroylongo.lettore.playback.PlayerConnection
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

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

    init {
        // Libreria cambiata: una copertina prima assente può esserci ora.
        viewModelScope.launch { library.collect { graph.artwork.forgetMissing() } }
    }

    // --- Navigazione ---

    fun push(route: Route) {
        stack.add(route)
        persistStack()
    }

    /**
     * Dal menu laterale: la sezione diventa il livello principale, sopra le copertine.
     * Indietro da una sezione riporta alle copertine.
     */
    fun openSection(route: Route) {
        stack.clear()
        stack.add(Route.CoverFlow)
        if (route != Route.CoverFlow) stack.add(route)
        persistStack()
    }

    /** Posizione nelle copertine, conservata tornando alla pagina iniziale. */
    var coverFlowIndex by mutableIntStateOf(savedState.get<Int>(COVER_KEY) ?: 0)
        private set

    fun onCoverFlowIndex(index: Int) {
        coverFlowIndex = index
        savedState[COVER_KEY] = index
    }

    /** Torna indietro di un livello. Dalla pagina iniziale non si esce. */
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
            ?: listOf(Route.CoverFlow)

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

    suspend fun artwork(track: Track, size: ArtworkLoader.Size): ImageBitmap? = graph.artwork.load(track, size)

    fun track(key: String?): Track? = key?.let { library.value?.byKey?.get(it) }

    /** Album e artista del brano in riproduzione, per i collegamenti nella schermata. */
    fun openAlbumOf(key: String?) {
        val track = track(key) ?: return
        push(Route.AlbumTracks(track.albumId))
    }

    fun openArtistOf(key: String?) {
        val track = track(key) ?: return
        push(Route.ArtistAlbums(track.albumArtist))
    }

    // --- Riproduzione ---

    fun play(tracks: List<Track>, index: Int) {
        if (tracks.isEmpty()) return
        player.play(tracks, index)
        showNowPlaying()
    }

    fun shuffle(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        player.playShuffled(tracks)
        showNowPlaying()
    }

    // --- Regole di Casuale ---

    val shuffleRules = graph.shuffle.data

    /**
     * Esclude un brano da Casuale, o lo rimette. Se è il brano in ascolto e Casuale è attivo,
     * passa subito al successivo: "non lo voglio più" vale anche adesso.
     */
    fun setShuffleExcluded(key: String, excluded: Boolean) {
        graph.shuffle.setExcluded(key, excluded)
        dialog = null
        val now = player.state.value
        if (excluded && now.key == key && now.shuffle) player.next()
    }

    fun playNext(keys: List<String>) {
        player.playNext(keys.mapNotNull(::track))
        dialog = null
    }

    fun addToQueue(keys: List<String>) {
        player.addToQueue(keys.mapNotNull(::track))
        dialog = null
    }

    fun requestActions(title: String, tracks: List<Track>, inPlaylist: PlaylistPosition? = null) {
        if (tracks.isNotEmpty()) dialog = DialogState.Actions(title, tracks.map { it.key }, inPlaylist)
    }

    fun requestQueueActions(queueIndex: Int, title: String) {
        dialog = DialogState.QueueActions(queueIndex, title)
    }

    fun removeFromQueue(queueIndex: Int) {
        player.removeFromQueue(queueIndex)
        dialog = null
    }

    // --- Playlist ---

    /** Dal menu azioni: sceglie la playlist nella schermata dedicata. */
    fun choosePlaylist(keys: List<String>) {
        dialog = null
        push(Route.AddToPlaylist(keys))
    }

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
        const val COVER_KEY = "coverflow"
        val json = Json { ignoreUnknownKeys = true }
        val stackSerializer = ListSerializer(Route.serializer())
    }
}
