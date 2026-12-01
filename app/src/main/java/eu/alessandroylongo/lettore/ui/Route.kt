package eu.alessandroylongo.lettore.ui

import kotlinx.serialization.Serializable

/**
 * Le schermate del lettore. La navigazione è una pila: Menu torna indietro di un livello.
 * Serializzabile, così la pila sopravvive quando Android chiude l'app per liberare memoria.
 */
@Serializable
sealed class Route {
    @Serializable data object Menu : Route()
    @Serializable data object Artists : Route()
    @Serializable data class ArtistAlbums(val artist: String) : Route()
    @Serializable data class ArtistTracks(val artist: String) : Route()
    @Serializable data object Albums : Route()
    @Serializable data class AlbumTracks(val albumId: Long) : Route()
    @Serializable data object Songs : Route()
    @Serializable data object Playlists : Route()
    @Serializable data class PlaylistTracks(val playlistId: String) : Route()
    @Serializable data class AddToPlaylist(val trackKeys: List<String>) : Route()
    @Serializable data object NowPlaying : Route()
}

sealed interface DialogState {
    data class NewPlaylist(val pendingKeys: List<String>) : DialogState
    data class DeletePlaylist(val playlistId: String, val name: String) : DialogState
    data class RemoveFromPlaylist(val playlistId: String, val index: Int, val title: String) : DialogState
}
