package eu.alessandroylongo.lettore.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import eu.alessandroylongo.lettore.data.Album
import eu.alessandroylongo.lettore.data.ArtworkLoader
import eu.alessandroylongo.lettore.ui.components.Cover
import eu.alessandroylongo.lettore.ui.theme.Type
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

/** Quante copertine disegnare per lato: oltre, sono fuori schermo. */
private const val VISIBLE_SIDE = 4

/**
 * Copertine a scorrimento orizzontale, come sui vecchi iPod: la copertina centrale
 * di fronte, le altre ruotate in prospettiva e sovrapposte, con il riflesso sotto.
 * Si trascina con il dito, si ferma con inerzia sulla copertina più vicina.
 * Tocco sulla centrale: apre l'album; su una laterale: la porta al centro.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CoverFlow(
    albums: List<Album>,
    initialIndex: Int,
    onIndexChange: (Int) -> Unit,
    onOpen: (Album) -> Unit,
    onMore: (Album) -> Unit,
) {
    if (albums.isEmpty()) return
    val scope = rememberCoroutineScope()
    val position = remember(albums) { Animatable(initialIndex.coerceIn(0, albums.lastIndex).toFloat()) }
    val reportIndex by rememberUpdatedState(onIndexChange)
    LaunchedEffect(position) {
        snapshotFlow { position.value.roundToInt().coerceIn(0, albums.lastIndex) }.collect { reportIndex(it) }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val coverSide: Dp = min(maxWidth.value * 0.56f, maxHeight.value * 0.48f).dp
        val sidePx = with(LocalDensity.current) { coverSide.toPx() }
        // Un passo del dito pari a metà copertina sposta di un album.
        val stepPx = sidePx * 0.5f

        fun settle(target: Float) = scope.launch {
            position.animateTo(
                target.roundToInt().coerceIn(0, albums.lastIndex).toFloat(),
                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
            )
        }

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(albums) {
                    val tracker = VelocityTracker()
                    detectHorizontalDragGestures(
                        onDragStart = { tracker.resetTracking() },
                        onDragEnd = {
                            val velocity = tracker.calculateVelocity().x
                            // Inerzia: la velocità del lancio decide quante copertine scorrono.
                            settle(position.value - velocity / stepPx * 0.25f)
                        },
                        onDragCancel = { settle(position.value) },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            scope.launch {
                                position.snapTo((position.value - dragAmount / stepPx).coerceIn(-0.4f, albums.lastIndex + 0.4f))
                            }
                        },
                    )
                },
        ) {
            val center = position.value
            val first = (center.roundToInt() - VISIBLE_SIDE).coerceAtLeast(0)
            val last = (center.roundToInt() + VISIBLE_SIDE).coerceAtMost(albums.lastIndex)
            for (index in first..last) {
                val album = albums[index]
                val distance = index - center
                val near = min(abs(distance), 1f)
                // Fino a un passo dal centro la copertina gira; oltre, le laterali si impilano strette.
                val shift = sign(distance) * (near * 0.62f + (abs(distance) - near) * 0.26f) * sidePx
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 28.dp)
                        .zIndex(-abs(distance))
                        .graphicsLayer {
                            translationX = shift
                            rotationY = -sign(distance) * near * 62f
                            scaleX = 1f - near * 0.12f
                            scaleY = 1f - near * 0.12f
                            cameraDistance = 9f * density
                        }
                        .combinedClickable(
                            role = Role.Button,
                            onLongClick = { if (index == center.roundToInt()) onMore(album) },
                            onClick = { if (index == center.roundToInt()) onOpen(album) else settle(index.toFloat()) },
                        ),
                ) {
                    Column {
                        Cover(album.tracks.firstOrNull(), ArtworkLoader.Size.Small, Modifier.size(coverSide))
                        Reflection(album, coverSide)
                    }
                }
            }

            val current = albums[center.roundToInt().coerceIn(0, albums.lastIndex)]
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = 28.dp + coverSide * 1.38f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BasicText(
                    current.title,
                    style = Type.Title.copy(textAlign = TextAlign.Center),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                BasicText(current.artist, style = Type.Meta.copy(textAlign = TextAlign.Center), maxLines = 1)
            }
        }
    }
}

/** Riflesso della copertina sul "pavimento": capovolto, sfumato, solo la fascia più vicina. */
@Composable
private fun Reflection(album: Album, side: Dp) {
    Box(
        Modifier
            .width(side)
            .height(side * 0.4f)
            .clipToBounds(),
    ) {
        Cover(
            album.tracks.firstOrNull(),
            ArtworkLoader.Size.Small,
            Modifier
                .wrapContentSize(align = Alignment.TopCenter, unbounded = true)
                .requiredSize(side)
                .graphicsLayer {
                    scaleY = -1f
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    // Coordinate prima del capovolgimento: il fondo diventa l'attacco del riflesso.
                    drawRect(
                        Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.28f)),
                        blendMode = BlendMode.DstIn,
                    )
                },
        )
    }
}
