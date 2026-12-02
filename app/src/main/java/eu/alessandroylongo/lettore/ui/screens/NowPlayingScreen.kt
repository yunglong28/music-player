package eu.alessandroylongo.lettore.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import eu.alessandroylongo.lettore.R
import eu.alessandroylongo.lettore.data.ArtworkLoader
import eu.alessandroylongo.lettore.data.Track
import eu.alessandroylongo.lettore.playback.PlayerUiState
import eu.alessandroylongo.lettore.ui.components.Cover
import eu.alessandroylongo.lettore.ui.components.IconButton
import eu.alessandroylongo.lettore.ui.components.Message
import eu.alessandroylongo.lettore.ui.components.PixelIcon
import eu.alessandroylongo.lettore.ui.components.PixelShapes
import eu.alessandroylongo.lettore.ui.formatTime
import eu.alessandroylongo.lettore.ui.theme.Metrics
import eu.alessandroylongo.lettore.ui.theme.Palette
import eu.alessandroylongo.lettore.ui.theme.Type
import kotlinx.coroutines.launch

/** Azioni della schermata di riproduzione. */
class NowPlayingActions(
    val onClose: () -> Unit,
    val onQueue: () -> Unit,
    val onArtist: () -> Unit,
    val onAlbum: () -> Unit,
    val onMore: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onPrevious: () -> Unit,
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onToggleShuffle: () -> Unit,
    val onCycleRepeat: () -> Unit,
)

/**
 * Riproduzione a tutto schermo: copertina a tutta larghezza, titolo, artista e album
 * cliccabili, avanzamento, comandi e prossimo brano. Si chiude con ⌄ o scorrendo verso il basso.
 */
@Composable
fun NowPlayingScreen(state: PlayerUiState, track: Track?, actions: NowPlayingActions) {
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val closeThreshold = with(LocalDensity.current) { 140.dp.toPx() }

    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.Screen)
            .graphicsLayer { translationY = offset.value }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (offset.value > closeThreshold) actions.onClose() else offset.animateTo(0f)
                        }
                    },
                    onDragCancel = { scope.launch { offset.animateTo(0f) } },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        scope.launch { offset.snapTo((offset.value + dragAmount).coerceAtLeast(0f)) }
                    },
                )
            },
    ) {
        Row(Modifier.fillMaxWidth().height(Metrics.HeaderHeight), verticalAlignment = Alignment.CenterVertically) {
            IconButton(actions.onClose) { BasicText("⌄", style = Type.Title) }
            BasicText(
                stringResource(R.string.menu_now_playing),
                modifier = Modifier.weight(1f),
                style = Type.Header.copy(color = Palette.Ink, textAlign = TextAlign.Center),
            )
            IconButton(actions.onQueue) { BasicText("☰", style = Type.Row) }
        }

        if (!state.hasMedia) {
            Message(stringResource(R.string.nothing_playing))
            return@Column
        }

        Column(Modifier.weight(1f).padding(horizontal = Metrics.BodyPadding)) {
            // La copertina prende lo spazio che avanza, restando quadrata.
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Cover(track, ArtworkLoader.Size.Large, Modifier.size(minOf(maxWidth, maxHeight)))
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BasicText(state.title, style = Type.Title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row {
                        Link(state.artist, actions.onArtist)
                        BasicText(" · ", style = Type.Meta)
                        Link(state.album, actions.onAlbum, Modifier.weight(1f, fill = false))
                    }
                }
                IconButton(actions.onMore) { BasicText("⋯", style = Type.Row.copy(color = Palette.InkSoft)) }
            }
            Spacer(Modifier.height(12.dp))
            ProgressBar(state.positionMs, state.durationMs, actions.onSeek)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                BasicText(formatTime(state.positionMs), style = Type.Meta, modifier = Modifier.weight(1f))
                BasicText("-" + formatTime((state.durationMs - state.positionMs).coerceAtLeast(0)), style = Type.Meta)
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ModeToggle(stringResource(R.string.mode_shuffle), state.shuffle, actions.onToggleShuffle)
                IconButton(actions.onPrevious) { PixelIcon(PixelShapes.Previous, Palette.Selection, Metrics.IconPixelTransport) }
                IconButton(actions.onPlayPause) {
                    PixelIcon(if (state.isPlaying) PixelShapes.Pause else PixelShapes.Play, Palette.Selection, Metrics.IconPixelTransport)
                }
                IconButton(actions.onNext) { PixelIcon(PixelShapes.Next, Palette.Selection, Metrics.IconPixelTransport) }
                ModeToggle(
                    stringResource(if (state.repeatMode == Player.REPEAT_MODE_ONE) R.string.mode_repeat_one else R.string.mode_repeat),
                    state.repeatMode != Player.REPEAT_MODE_OFF,
                    actions.onCycleRepeat,
                )
            }
        }

        // Prossimo brano: tocco per aprire la coda.
        val next = state.upNext.firstOrNull()
        Row(
            Modifier
                .fillMaxWidth()
                .background(Palette.Body)
                .clickable(role = Role.Button, onClick = actions.onQueue)
                .padding(horizontal = Metrics.BodyPadding, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                if (next != null) stringResource(R.string.up_next, next.title) else stringResource(R.string.queue_end),
                modifier = Modifier.weight(1f),
                style = Type.Meta,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(stringResource(R.string.queue_open), style = Type.Meta.copy(color = Palette.Ink))
        }
    }
}

@Composable
private fun Link(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    BasicText(
        text,
        modifier = modifier.clickable(role = Role.Button, onClick = onClick),
        style = Type.Meta.copy(color = Palette.Ink, textDecoration = TextDecoration.Underline),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Interruttore testuale piccolo: pieno quando attivo. */
@Composable
private fun ModeToggle(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clickable(role = Role.Switch, onClick = onClick)
            .background(if (active) Palette.Selection else Palette.Screen)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        BasicText(label, style = Type.Meta.copy(color = if (active) Palette.OnSelection else Palette.InkFaint))
    }
}

/** Barra di avanzamento piatta: un tocco salta al punto corrispondente. */
@Composable
private fun ProgressBar(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit) {
    val fraction = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Box(
        Modifier
            .fillMaxWidth()
            .height(24.dp)
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    if (durationMs > 0 && size.width > 0) onSeek((offset.x / size.width * durationMs).toLong())
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxWidth().height(Metrics.ProgressHeight).background(Palette.Groove)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(Palette.Selection))
        }
    }
}
