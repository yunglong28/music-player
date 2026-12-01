package eu.alessandroylongo.lettore.ui.screens

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import eu.alessandroylongo.lettore.R
import eu.alessandroylongo.lettore.data.Track
import eu.alessandroylongo.lettore.ui.components.MenuRow

/** Voce di menu generica: testo e destinazione. */
data class MenuEntry(
    val label: String,
    val secondary: String? = null,
    val onLongClick: (() -> Unit)? = null,
    val onClick: () -> Unit,
)

@Composable
fun MenuList(entries: List<MenuEntry>) {
    LazyColumn {
        itemsIndexed(entries, key = { index, entry -> "$index:${entry.label}" }) { _, entry ->
            MenuRow(
                text = entry.label,
                secondary = entry.secondary,
                onLongClick = entry.onLongClick,
                onClick = entry.onClick,
            )
        }
    }
}

/**
 * Elenco di brani. In cima c'è "Casuale" per ascoltare l'elenco in ordine sparso.
 * Tenere premuto un brano apre il menu secondario (aggiungi o rimuovi).
 */
@Composable
fun TrackList(
    tracks: List<Track>,
    showArtist: Boolean,
    onPlay: (index: Int) -> Unit,
    onShuffle: () -> Unit,
    onLongPress: (index: Int, track: Track) -> Unit,
) {
    val shuffleLabel = stringResource(R.string.menu_shuffle)
    LazyColumn {
        if (tracks.size > 1) {
            item(key = "shuffle") {
                MenuRow(text = shuffleLabel, trailing = null, onClick = onShuffle)
            }
        }
        // Chiave stabile: in una playlist lo stesso brano può comparire più volte.
        itemsIndexed(tracks, key = { index, track -> "${track.id}:$index" }) { index, track ->
            MenuRow(
                text = track.title,
                secondary = if (showArtist) track.artist else null,
                trailing = null,
                onLongClick = { onLongPress(index, track) },
                onClick = { onPlay(index) },
            )
        }
    }
}
