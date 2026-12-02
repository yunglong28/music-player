package eu.alessandroylongo.lettore.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import eu.alessandroylongo.lettore.R
import eu.alessandroylongo.lettore.data.ArtworkLoader
import eu.alessandroylongo.lettore.data.Track
import eu.alessandroylongo.lettore.playback.PlayerUiState
import eu.alessandroylongo.lettore.playback.QueueEntry
import eu.alessandroylongo.lettore.ui.components.Cover
import eu.alessandroylongo.lettore.ui.components.Message
import eu.alessandroylongo.lettore.ui.theme.Metrics
import eu.alessandroylongo.lettore.ui.theme.Palette
import eu.alessandroylongo.lettore.ui.theme.Type
import kotlin.math.roundToInt

class QueueActions(
    val onSkipTo: (queueIndex: Int) -> Unit,
    val onMore: (QueueEntry) -> Unit,
    /** Sposta il brano dalla posizione [from] alla posizione [to] dell'elenco "Prossimi". */
    val onMove: (from: QueueEntry, to: QueueEntry) -> Unit,
)

/**
 * Coda: il brano in corso e i prossimi nell'ordine reale di ascolto.
 * Tocco per saltare a un brano, "≡" da trascinare per riordinare, "⋯" per rimuovere.
 * Con Casuale attivo il riordino è disattivato: l'ordine lo decide il caso.
 */
@Composable
fun QueueScreen(state: PlayerUiState, current: Track?, lookup: (String) -> Track?, actions: QueueActions) {
    if (!state.hasMedia) {
        Message(stringResource(R.string.nothing_playing))
        return
    }
    val canReorder = !state.shuffle
    var dragging by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var rowHeight by remember { mutableIntStateOf(1) }

    LazyColumn {
        item(key = "now-label") { SectionLabel(stringResource(R.string.queue_now)) }
        item(key = "now") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Metrics.RowPaddingH, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(current, ArtworkLoader.Size.Small, Modifier.size(Metrics.MiniCover))
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    BasicText(state.title, style = Type.Row.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(state.artist, style = Type.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        item(key = "next-label") {
            Column {
                SectionLabel(stringResource(R.string.queue_next))
                if (!canReorder && state.upNext.size > 1) {
                    BasicText(
                        stringResource(R.string.queue_shuffle_note),
                        modifier = Modifier.padding(horizontal = Metrics.RowPaddingH, vertical = 4.dp),
                        style = Type.Meta.copy(color = Palette.InkFaint),
                    )
                }
            }
        }
        itemsIndexed(state.upNext, key = { _, entry -> "q${entry.index}:${entry.key}" }) { position, entry ->
            val isDragged = position == dragging
            Row(
                Modifier
                    .fillMaxWidth()
                    .onSizeChanged { rowHeight = it.height.coerceAtLeast(1) }
                    .zIndex(if (isDragged) 1f else 0f)
                    .graphicsLayer { translationY = if (isDragged) dragOffset else 0f }
                    .background(if (isDragged) Palette.Body else Palette.Screen)
                    .clickable(role = Role.Button) { actions.onSkipTo(entry.index) }
                    .padding(start = Metrics.RowPaddingH),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(lookup(entry.key), ArtworkLoader.Size.Small, Modifier.size(40.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = Metrics.RowPaddingV)) {
                    BasicText(entry.title, style = Type.Row, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(entry.artist, style = Type.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Handle("⋯") { actions.onMore(entry) }
                if (canReorder) {
                    Box(
                        Modifier
                            .width(Metrics.HeaderSide)
                            .padding(vertical = 14.dp)
                            .pointerInput(state.upNext) {
                                detectDragGestures(
                                    onDragStart = {
                                        dragging = position
                                        dragOffset = 0f
                                    },
                                    onDragEnd = {
                                        val shift = (dragOffset / rowHeight).roundToInt()
                                        val target = (position + shift).coerceIn(0, state.upNext.lastIndex)
                                        if (target != position) actions.onMove(entry, state.upNext[target])
                                        dragging = -1
                                        dragOffset = 0f
                                    },
                                    onDragCancel = {
                                        dragging = -1
                                        dragOffset = 0f
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragOffset += amount.y
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText("≡", style = Type.Row.copy(color = Palette.InkSoft))
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    BasicText(
        text,
        modifier = Modifier.padding(start = Metrics.RowPaddingH, top = 16.dp, bottom = 4.dp),
        style = Type.Header,
    )
}

@Composable
private fun Handle(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .width(Metrics.HeaderSide)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = Type.Row.copy(color = Palette.InkSoft))
    }
}
