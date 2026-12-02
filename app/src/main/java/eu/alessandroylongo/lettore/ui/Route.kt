package eu.alessandroylongo.lettore.ui

import kotlinx.serialization.Serializable

/**
 * Le schermate del lettore. La navigazione è una pila: indietro, la freccia in alto
 * o lo scorrimento verso il basso in riproduzione risalgono di un livello.
 * Serializzabile, così la pila sopravvive quando Android chiude l'app per liberare memoria.
 */
@Serializable
sealed class Route {
    /** Copertine a scorrimento orizzontale: la pagina con cui si apre il Lettore. */
    @Serializable data object CoverFlow : Route()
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
    @Serializable data object Queue : Route()
    @Serializable data object ShuffleRules : Route()

    /** Sezioni principali, raggiungibili dal menu laterale: mostrano ☰ invece di ‹. */
    val isSection: Boolean
        get() = this == CoverFlow || this == Artists || this == Albums || this == Songs || this == Playlists || this == Queue || this == ShuffleRules
}

/** Brano dentro una playlist salvata: serve per offrire "Rimuovi dalla playlist". */
data class PlaylistPosition(val playlistId: String, val index: Int)

sealed interface DialogState {
    /** Menu di un brano o di un album: riproduci dopo, in coda, playlist. */
    data class Actions(
        val title: String,
        val trackKeys: List<String>,
        val inPlaylist: PlaylistPosition? = null,
    ) : DialogState

    data class QueueActions(val queueIndex: Int, val title: String) : DialogState
    data class NewPlaylist(val pendingKeys: List<String>) : DialogState
    data class DeletePlaylist(val playlistId: String, val name: String) : DialogState
}
