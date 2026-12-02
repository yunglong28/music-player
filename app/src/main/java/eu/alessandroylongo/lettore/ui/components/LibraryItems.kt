package eu.alessandroylongo.lettore.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.alessandroylongo.lettore.data.ArtworkLoader
import eu.alessandroylongo.lettore.data.Track
import eu.alessandroylongo.lettore.playback.PlayerUiState
import eu.alessandroylongo.lettore.ui.formatTime
import eu.alessandroylongo.lettore.ui.theme.Metrics
import eu.alessandroylongo.lettore.ui.theme.Palette
import eu.alessandroylongo.lettore.ui.theme.Type

/** Caricatore delle copertine, fornito una volta alla radice dell'interfaccia. */
val LocalArtwork = staticCompositionLocalOf<suspend (Track, ArtworkLoader.Size) -> ImageBitmap?> { { _, _ -> null } }

/** Copertina quadrata; finché non è caricata, o se manca, resta un riquadro grigio. */
@Composable
fun Cover(track: Track?, size: ArtworkLoader.Size, modifier: Modifier = Modifier) {
    val loader = LocalArtwork.current
    var image by remember(track?.albumId, size) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(track?.albumId, size) {
        image = track?.let { loader(it, size) }
    }
    Box(modifier.aspectRatio(1f).background(Palette.Groove)) {
        image?.let {
            Image(it, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

/**
 * Riga di brano: numero (negli album), titolo, artista (negli elenchi misti), durata,
 * e "⋯" per il menu azioni. Tenere premuto apre lo stesso menu.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRow(
    track: Track,
    number: Int?,
    showArtist: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val ink = if (pressed) Palette.OnSelection else Palette.Ink
    val soft = if (pressed) Palette.OnSelection else Palette.InkSoft
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (pressed) Palette.Selection else Color.Transparent)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onLongClick = onMore,
                onClick = onClick,
            )
            .padding(start = Metrics.RowPaddingH, top = Metrics.RowPaddingV, bottom = Metrics.RowPaddingV),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (number != null) {
            BasicText(
                if (isCurrent) "▸" else number.toString(),
                modifier = Modifier.width(36.dp),
                style = Type.Meta.copy(color = soft),
            )
        }
        Column(Modifier.weight(1f)) {
            BasicText(
                track.title,
                style = Type.Row.copy(color = ink, fontWeight = if (isCurrent || pressed) FontWeight.Bold else FontWeight.Normal),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (showArtist) {
                BasicText(track.artist, style = Type.Meta.copy(color = soft), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        BasicText(formatTime(track.durationMs), style = Type.Meta.copy(color = soft))
        Box(
            Modifier
                .width(Metrics.HeaderSide)
                .clickable(role = Role.Button, onClick = onMore)
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText("⋯", style = Type.Row.copy(color = soft))
        }
    }
}

/** Tessera della griglia: copertina grande, titolo e artista sotto. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumTile(cover: Track?, title: String, subtitle: String, onClick: () -> Unit, onLongClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .combinedClickable(role = Role.Button, onLongClick = onLongClick, onClick = onClick),
    ) {
        Cover(cover, ArtworkLoader.Size.Small, Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        BasicText(title, style = Type.Tile, maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(subtitle, style = Type.Tile.copy(color = Palette.InkSoft), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Striscia in basso con il brano in corso: tocco per aprire la riproduzione,
 * pulsanti per pausa e brano successivo. Una linea sottile mostra l'avanzamento.
 */
@Composable
fun MiniPlayer(
    state: PlayerUiState,
    track: Track?,
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().background(Palette.Body)) {
        val fraction = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
        Box(Modifier.fillMaxWidth().height(2.dp).background(Palette.Groove)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(Palette.Selection))
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(Metrics.MiniPlayerHeight)
                .clickable(role = Role.Button, onClick = onOpen)
                .padding(start = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(track, ArtworkLoader.Size.Small, Modifier.size(Metrics.MiniCover))
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                BasicText(state.title, style = Type.Tile, maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(state.artist, style = Type.Tile.copy(color = Palette.InkSoft), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onPlayPause) {
                PixelIcon(if (state.isPlaying) PixelShapes.Pause else PixelShapes.Play, Palette.Selection, Metrics.IconPixelLarge)
            }
            IconButton(onNext) { PixelIcon(PixelShapes.Next, Palette.Selection, Metrics.IconPixelLarge) }
        }
    }
}

/** Area di tocco quadrata da 56dp attorno a un'icona. */
@Composable
fun IconButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(Metrics.HeaderSide)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}
