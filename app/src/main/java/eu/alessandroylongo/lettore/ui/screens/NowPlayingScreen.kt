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
import eu.alessandroylongo.lettore.ui.components.Edge
import eu.alessandroylongo.lettore.ui.components.IconButton
import eu.alessandroylongo.lettore.ui.components.Message
import eu.alessandroylongo.lettore.ui.components.SilverIconButton
import eu.alessandroylongo.lettore.ui.components.StatusStrip
import eu.alessandroylongo.lettore.ui.components.SilverTextButton
import eu.alessandroylongo.lettore.ui.components.PixelShapes
import eu.alessandroylongo.lettore.ui.formatTime
import eu.alessandroylongo.lettore.ui.theme.Metrics
import eu.alessandroylongo.lettore.ui.theme.Palette
import eu.alessandroylongo.lettore.ui.theme.Type
import kotlinx.coroutines.launch

/** Azioni della schermata di riproduzione. */
class NowPlayingActions(
    val onClose: () -> Unit,
    val onArtist: () -> Unit,
    val onAlbum: () -> Unit,
    val onMore: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onPrevious: () -> Unit,
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onToggleShuffle: () -> Unit,
    val onCycleRepeat: () -> Unit,
    /** Esclude (true) o rimette (false) il brano corrente in Casuale. */
    val onToggleExcluded: (Boolean) -> Unit,
)

/**
 * Riproduzione a tutto schermo: copertina a tutta larghezza, titolo, artista e album
 * cliccabili, avanzamento, comandi e prossimo brano. Si chiude con ⌄ o scorrendo verso il basso.
 */
@Composable
fun NowPlayingScreen(state: PlayerUiState, track: Track?, excluded: Boolean, actions: NowPlayingActions) {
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
        StatusStrip(title = stringResource(R.string.menu_now_playing), leading = "⌄", onLeading = actions.onClose)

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
            Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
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
        }

        // Barra di riproduzione fissa in fondo: avanzamento, comandi, Casuale e Ripeti.
        Column(
            Modifier
                .fillMaxWidth()
                .background(Palette.Body)
                .padding(horizontal = Metrics.BodyPadding, vertical = 8.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(Metrics.Hairline).background(Edge))
            ProgressBar(state.positionMs, state.durationMs, actions.onSeek)
            Row(Modifier.fillMaxWidth()) {
                BasicText(formatTime(state.positionMs), style = Type.Meta, modifier = Modifier.weight(1f))
                BasicText("-" + formatTime((state.durationMs - state.positionMs).coerceAtLeast(0)), style = Type.Meta)
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SilverIconButton(PixelShapes.Previous, 60.dp, Metrics.IconPixelLarge, actions.onPrevious)
                SilverIconButton(
                    if (state.isPlaying) PixelShapes.Pause else PixelShapes.Play,
                    76.dp,
                    Metrics.IconPixelTransport,
                    actions.onPlayPause,
                )
                SilverIconButton(PixelShapes.Next, 60.dp, Metrics.IconPixelLarge, actions.onNext)
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            ) {
                SilverTextButton(stringResource(R.string.mode_shuffle), actions.onToggleShuffle, active = state.shuffle, role = Role.Switch)
                SilverTextButton(
                    stringResource(if (state.repeatMode == Player.REPEAT_MODE_ONE) R.string.mode_repeat_one else R.string.mode_repeat),
                    actions.onCycleRepeat,
                    active = state.repeatMode != Player.REPEAT_MODE_OFF,
                    role = Role.Switch,
                )
                // "Non voglio più questo brano in Casuale".
                SilverTextButton(
                    stringResource(if (excluded) R.string.mode_excluded else R.string.mode_exclude),
                    { actions.onToggleExcluded(!excluded) },
                    active = excluded,
                    role = Role.Switch,
                )
            }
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
