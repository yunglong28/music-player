package eu.alessandroylongo.lettore.ui.idle

import android.graphics.Bitmap
import android.graphics.Paint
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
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

private const val FRAME_MS = 66L // 15 fotogrammi al secondo: migliaia di punti restano leggeri

/** Passaggi dell'onda di luce al secondo: uno ogni otto secondi circa. */
private const val WAVE_SPEED = 0.12f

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
            val colors = cover?.let { coverColors(it.asAndroidBitmap(), DOT_COLUMNS, DOT_ROWS) }
                ?: discColors(DOT_COLUMNS, seed, background.toArgb(), DOT_ROWS)
            sparseCells(colors, DOT_COLUMNS, DOT_ROWS, background = background.toArgb(), seed = seed)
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
            val cache = remember(cells) { DotCache() }
            val assembledAt = remember(cells) { (cells.maxOfOrNull { it.birth } ?: 0f) + 0.4f }
            Canvas(Modifier.size(side)) {
                val step = size.width / DOT_COLUMNS
                val rowStep = size.height / DOT_ROWS
                val radius = step * DOT_DIAMETER / 2
                // Deriva lentissima, contro il segno sul pannello AMOLED.
                val drift = step * 0.8f
                val origin = Offset(drift * sin(time / 41f), drift * sin(time / 53f + 1.3f))

                // Punti tutti comparsi: un'immagine sola e una banda di luce che scorre.
                // Ridisegnare migliaia di punti a ogni fotogramma è troppo per il Galaxy A6.
                if (time >= assembledAt && cells.isNotEmpty()) {
                    val image = cache.get(cells, size.width.toInt(), size.height.toInt(), step, rowStep, radius)
                    drawImage(image, topLeft = origin)
                    val travel = (time * WAVE_SPEED) % 1f
                    val center = (travel * 1.6f - 0.3f) * size.width
                    drawRect(
                        Brush.horizontalGradient(
                            0f to Color.Transparent,
                            0.5f to background.copy(alpha = 0.28f),
                            1f to Color.Transparent,
                            startX = center - size.width * 0.3f,
                            endX = center + size.width * 0.3f,
                        ),
                    )
                    return@Canvas
                }

                for (dot in cells) {
                    val age = time - dot.birth
                    if (age <= 0f) continue
                    // Comparsa: il punto nasce un po' più grande e si assesta, come battuto dalla testina.
                    val settle = min(1f, age / 0.35f)
                    val fadeIn = min(1f, age / 0.25f)
                    // Onda di luce che attraversa l'immagine da sinistra a destra, lenta.
                    val wave = sin(6.2832f * (time * WAVE_SPEED - dot.x.toFloat() / DOT_COLUMNS) + dot.phase * 0.15f)
                    val shimmer = 0.78f + 0.22f * wave
                    drawCircle(
                        color = Color(dot.color).copy(alpha = fadeIn * shimmer),
                        radius = radius * (1.6f - 0.6f * settle),
                        center = origin + Offset((dot.x + 0.5f) * step, (dot.y + 0.5f) * rowStep),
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

/** Immagine dei punti già comparsi, ricreata solo se cambia la copertina o la misura. */
private class DotCache {
    private var image: ImageBitmap? = null
    private var width = 0
    private var height = 0

    fun get(cells: List<PixelCell>, width: Int, height: Int, step: Float, rowStep: Float, radius: Float): ImageBitmap {
        image?.let { if (width == this.width && height == this.height) return it }
        val bitmap = Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (dot in cells) {
            paint.color = dot.color
            canvas.drawCircle((dot.x + 0.5f) * step, (dot.y + 0.5f) * rowStep, radius, paint)
        }
        return bitmap.asImageBitmap().also {
            image = it
            this.width = width
            this.height = height
        }
    }
}
