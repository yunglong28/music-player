package eu.alessandroylongo.lettore.ui.idle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.alessandroylongo.lettore.R
import eu.alessandroylongo.lettore.ui.theme.Palette
import eu.alessandroylongo.lettore.ui.theme.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.sin

private const val FRAME_MS = 50L // 20 fotogrammi al secondo: fluido e leggero

/**
 * Schermata di riposo: nero, con la copertina ricomposta dai suoi colori in pixel sparsi.
 * Sullo schermo AMOLED del Galaxy A6 i pixel neri sono spenti, quindi consuma poco;
 * il disegno si sposta lentamente per non segnare il pannello.
 */
@Composable
fun IdleScreen(cover: ImageBitmap?, key: String?, title: String, artist: String, onWake: () -> Unit) {
    val cells by produceState(emptyList<PixelCell>(), cover, key) {
        value = withContext(Dispatchers.Default) {
            val seed = key?.hashCode() ?: 0
            val colors = cover?.let { coverColors(it.asAndroidBitmap(), PIXEL_GRID) } ?: discColors(PIXEL_GRID, seed)
            sparseCells(colors, PIXEL_GRID, seed = seed)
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

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) { detectTapGestures { onWake() } },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val side = min(size.width, size.height) * 0.78f
            val cell = side / PIXEL_GRID
            // Deriva lentissima, qualche pixel in ogni direzione, contro il burn-in.
            val drift = cell * 1.5f
            val origin = Offset(
                (size.width - side) / 2 + drift * sin(time / 41f),
                (size.height - side) / 2.6f + drift * sin(time / 53f + 1.3f),
            )
            for (pixel in cells) {
                val age = time - pixel.birth
                if (age <= 0f) continue
                val fadeIn = min(1f, age / 0.8f)
                // Pulsazione leggera: l'immagine resta leggibile.
                val pulse = 0.7f + 0.3f * sin(time * pixel.speed + pixel.phase)
                drawRect(
                    color = Color(pixel.color).copy(alpha = fadeIn * pulse),
                    topLeft = origin + Offset(pixel.x * cell, pixel.y * cell),
                    size = Size(cell * 0.82f, cell * 0.82f),
                )
            }
        }
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 48.dp, start = 24.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText(
                listOf(title, artist).filter { it.isNotBlank() }.joinToString(" · "),
                style = Type.Meta.copy(color = Palette.InkFaint, textAlign = TextAlign.Center),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(stringResource(R.string.idle_hint), style = Type.Meta.copy(color = Palette.InkSoft))
        }
    }
}
