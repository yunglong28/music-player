package eu.alessandroylongo.lettore.ui.idle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.alessandroylongo.lettore.R
import eu.alessandroylongo.lettore.playback.PlayerUiState
import eu.alessandroylongo.lettore.ui.components.PixelShapes
import eu.alessandroylongo.lettore.ui.components.SilverIconButton
import eu.alessandroylongo.lettore.ui.components.StatusStrip
import eu.alessandroylongo.lettore.ui.theme.Metrics
import eu.alessandroylongo.lettore.ui.theme.Palette
import eu.alessandroylongo.lettore.ui.theme.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.sin

private const val FRAME_MS = 50L // 20 fotogrammi al secondo: fluido e leggero

/** Comandi disponibili dalla schermata di riposo, senza tornare all'app. */
class IdleControls(
    val onPrevious: () -> Unit,
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onWake: () -> Unit,
)

/**
 * Schermata di riposo, mostrata anche sopra il blocco: sullo sfondo carta dell'app,
 * la copertina ricomposta dai suoi colori in pixel sparsi; sotto, titolo, avanzamento
 * e i comandi di riproduzione. Un tocco fuori dai comandi riporta all'app.
 */
@Composable
fun IdleScreen(state: PlayerUiState, cover: ImageBitmap?, controls: IdleControls) {
    val background = Palette.Screen
    val cells by produceState(emptyList<PixelCell>(), cover, state.key) {
        value = withContext(Dispatchers.Default) {
            val seed = state.key?.hashCode() ?: 0
            val colors = cover?.let { coverColors(it.asAndroidBitmap(), PIXEL_GRID) }
                ?: discColors(PIXEL_GRID, seed, background.toArgb())
            sparseCells(colors, PIXEL_GRID, background = background.toArgb(), seed = seed)
        }
    }
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(cells) {
        val start = System.nanoTime()
        while (isActive) {
            time = (System.nanoTime() - start) / 1e9f
            delay(FRAME_MS)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(background)
            .pointerInput(Unit) { detectTapGestures { controls.onWake() } }
            .safeDrawingPadding(),
    ) {
        StatusStrip(title = stringResource(R.string.menu_now_playing), leading = null, onLeading = {})

        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 28.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            val side = min(maxWidth.value, maxHeight.value).dp
            Canvas(Modifier.size(side)) {
                val cell = size.width / PIXEL_GRID
                // Deriva lentissima, contro il segno sul pannello AMOLED.
                val drift = cell * 0.8f
                val origin = Offset(drift * sin(time / 41f), drift * sin(time / 53f + 1.3f))
                for (pixel in cells) {
                    val age = time - pixel.birth
                    if (age <= 0f) continue
                    val fadeIn = min(1f, age / 0.8f)
                    val pulse = 0.75f + 0.25f * sin(time * pixel.speed + pixel.phase)
                    drawRect(
                        color = Color(pixel.color).copy(alpha = fadeIn * pulse),
                        topLeft = origin + Offset(pixel.x * cell, pixel.y * cell),
                        size = Size(cell * 0.82f, cell * 0.82f),
                    )
                }
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText(
                state.title,
                style = Type.Title.copy(textAlign = TextAlign.Center),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                listOf(state.artist, state.album).filter { it.isNotBlank() }.joinToString(" · "),
                style = Type.Meta.copy(textAlign = TextAlign.Center),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(14.dp))
            val fraction = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
            Box(Modifier.fillMaxWidth().height(Metrics.ProgressHeight).background(Palette.Groove)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(Palette.Selection))
            }
            Row(
                Modifier.padding(vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SilverIconButton(PixelShapes.Previous, 56.dp, Metrics.IconPixelLarge, controls.onPrevious)
                SilverIconButton(
                    if (state.isPlaying) PixelShapes.Pause else PixelShapes.Play,
                    68.dp,
                    Metrics.IconPixelLarge,
                    controls.onPlayPause,
                )
                SilverIconButton(PixelShapes.Next, 56.dp, Metrics.IconPixelLarge, controls.onNext)
            }
            BasicText(
                stringResource(R.string.idle_hint),
                modifier = Modifier.padding(bottom = 20.dp),
                style = Type.Meta.copy(color = Palette.InkFaint),
            )
        }
    }
}
