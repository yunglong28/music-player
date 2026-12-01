package eu.alessandroylongo.lettore.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import eu.alessandroylongo.lettore.R
import eu.alessandroylongo.lettore.playback.PlayerUiState
import eu.alessandroylongo.lettore.ui.components.Message
import eu.alessandroylongo.lettore.ui.formatTime
import eu.alessandroylongo.lettore.ui.theme.Metrics
import eu.alessandroylongo.lettore.ui.theme.Palette
import eu.alessandroylongo.lettore.ui.theme.Type

/** Se false, la schermata mostra solo testo. Decisione aperta: vedi README. */
const val SHOW_ARTWORK = true

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NowPlayingScreen(
    state: PlayerUiState,
    loadArtwork: suspend (String) -> ImageBitmap?,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onAddToPlaylist: (String) -> Unit,
) {
    if (!state.hasMedia) {
        Message(stringResource(R.string.nothing_playing))
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(Metrics.BodyPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            stringResource(R.string.position_of, state.index + 1, state.count),
            style = Type.Meta,
            modifier = Modifier.fillMaxWidth(),
        )

        if (SHOW_ARTWORK) {
            var artwork by remember(state.key) { mutableStateOf<ImageBitmap?>(null) }
            LaunchedEffect(state.key) {
                artwork = state.key?.let { loadArtwork(it) }
            }
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier
                    .size(Metrics.Artwork)
                    .background(Palette.Groove),
            ) {
                artwork?.let {
                    Image(it, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        // Tenere premuto il titolo aggiunge il brano a una playlist.
        BasicText(
            state.title,
            modifier = Modifier.combinedClickable(
                onClick = {},
                onLongClick = { state.key?.let(onAddToPlaylist) },
            ),
            style = Type.Title.copy(textAlign = TextAlign.Center),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        BasicText(state.artist, style = Type.Meta.copy(textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(
            state.album,
            style = Type.Meta.copy(color = Palette.InkFaint, textAlign = TextAlign.Center),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(Modifier.weight(1f))

        ProgressBar(state.positionMs, state.durationMs, onSeek)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            BasicText(formatTime(state.positionMs), style = Type.Meta, modifier = Modifier.weight(1f))
            BasicText("-" + formatTime((state.durationMs - state.positionMs).coerceAtLeast(0)), style = Type.Meta)
        }

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            BasicText(
                stringResource(if (state.shuffle) R.string.shuffle_on else R.string.shuffle_off),
                style = Type.Meta,
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onToggleShuffle)
                    .padding(vertical = 6.dp),
            )
            BasicText(
                stringResource(
                    when (state.repeatMode) {
                        Player.REPEAT_MODE_ALL -> R.string.repeat_all
                        Player.REPEAT_MODE_ONE -> R.string.repeat_one
                        else -> R.string.repeat_off
                    },
                ),
                style = Type.Meta.copy(textAlign = TextAlign.End),
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onCycleRepeat)
                    .padding(vertical = 6.dp),
            )
        }
    }
}

/** Barra di avanzamento piatta: un tocco salta al punto corrispondente. */
@Composable
private fun ProgressBar(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit) {
    val fraction = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Box(
        Modifier
            .fillMaxWidth()
            .height(Metrics.ProgressHeight)
            .background(Palette.Groove)
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    if (durationMs > 0 && size.width > 0) {
                        onSeek((offset.x / size.width * durationMs).toLong())
                    }
                }
            },
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction)
                .background(Palette.Selection),
        )
    }
}
