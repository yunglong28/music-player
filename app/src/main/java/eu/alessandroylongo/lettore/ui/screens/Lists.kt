package eu.alessandroylongo.lettore.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.alessandroylongo.lettore.R
import eu.alessandroylongo.lettore.data.Album
import eu.alessandroylongo.lettore.data.ArtworkLoader
import eu.alessandroylongo.lettore.data.Track
import eu.alessandroylongo.lettore.ui.components.AlbumTile
import eu.alessandroylongo.lettore.ui.components.Cover
import eu.alessandroylongo.lettore.ui.components.MenuRow
import eu.alessandroylongo.lettore.ui.components.TrackRow
import eu.alessandroylongo.lettore.ui.formatDuration
import eu.alessandroylongo.lettore.ui.theme.Metrics
import eu.alessandroylongo.lettore.ui.theme.Palette
import eu.alessandroylongo.lettore.ui.theme.Type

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

/** Azioni comuni a tutti gli elenchi di brani. */
class TrackListActions(
    val onPlay: (index: Int) -> Unit,
    val onShuffle: () -> Unit,
    val onMore: (index: Int, track: Track) -> Unit,
)

/** Righe di brani dentro una LazyColumn, con "Casuale" in cima. */
fun LazyListScope.trackItems(
    tracks: List<Track>,
    numbered: Boolean,
    showArtist: Boolean,
    currentKey: String?,
    actions: TrackListActions,
    shuffleLabel: String,
) {
    if (tracks.size > 1) {
        item(key = "shuffle") {
            MenuRow(text = shuffleLabel, trailing = null, onClick = actions.onShuffle)
        }
    }
    // Chiave stabile: in una playlist lo stesso brano può comparire più volte.
    itemsIndexed(tracks, key = { index, track -> "${track.id}:$index" }) { index, track ->
        TrackRow(
            track = track,
            number = if (numbered) track.trackNumber.takeIf { it > 0 } ?: (index + 1) else null,
            showArtist = showArtist,
            isCurrent = track.key == currentKey,
            onClick = { actions.onPlay(index) },
            onMore = { actions.onMore(index, track) },
        )
    }
}

@Composable
fun TrackList(tracks: List<Track>, showArtist: Boolean, currentKey: String?, actions: TrackListActions) {
    val shuffle = stringResource(R.string.menu_shuffle)
    LazyColumn {
        trackItems(tracks, numbered = false, showArtist = showArtist, currentKey = currentKey, actions = actions, shuffleLabel = shuffle)
    }
}

/** Griglia di copertine a due colonne; [header] occupa tutta la larghezza in cima. */
@Composable
fun AlbumGrid(
    albums: List<Album>,
    showArtist: Boolean,
    onOpen: (Album) -> Unit,
    onMore: (Album) -> Unit,
    header: (@Composable () -> Unit)? = null,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(Metrics.BodyPadding),
        horizontalArrangement = Arrangement.spacedBy(Metrics.GridGap),
        verticalArrangement = Arrangement.spacedBy(Metrics.GridGap * 1.5f),
    ) {
        if (header != null) {
            item(span = { GridItemSpan(maxLineSpan) }) { header() }
        }
        items(albums, key = { it.id }) { album ->
            AlbumTile(
                cover = album.tracks.firstOrNull(),
                title = album.title,
                subtitle = if (showArtist) album.artist else album.year.takeIf { it > 0 }?.toString().orEmpty(),
                onClick = { onOpen(album) },
                onLongClick = { onMore(album) },
            )
        }
    }
}

/** Pagina album: copertina grande, titolo, artista cliccabile, poi i brani numerati. */
@Composable
fun AlbumScreen(
    album: Album,
    currentKey: String?,
    onArtist: () -> Unit,
    actions: TrackListActions,
) {
    val shuffle = stringResource(R.string.menu_shuffle)
    LazyColumn {
        item(key = "header") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp, bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Cover(album.tracks.firstOrNull(), ArtworkLoader.Size.Large, Modifier.fillMaxWidth(Metrics.AlbumCoverFraction))
                Spacer(Modifier.height(14.dp))
                BasicText(
                    album.title,
                    modifier = Modifier.padding(horizontal = Metrics.BodyPadding),
                    style = Type.Title.copy(textAlign = TextAlign.Center),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                BasicText(
                    album.artist,
                    modifier = Modifier
                        .clickable(role = Role.Button, onClick = onArtist)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    style = Type.Meta.copy(color = Palette.Ink, textDecoration = TextDecoration.Underline),
                )
                val details = listOfNotNull(
                    album.year.takeIf { it > 0 }?.toString(),
                    stringResource(R.string.track_count, album.tracks.size),
                    formatDuration(album.durationMs),
                )
                BasicText(details.joinToString(" · "), style = Type.Meta)
            }
        }
        trackItems(album.tracks, numbered = true, showArtist = false, currentKey = currentKey, actions = actions, shuffleLabel = shuffle)
    }
}
