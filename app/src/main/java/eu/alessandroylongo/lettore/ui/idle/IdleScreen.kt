package eu.alessandroylongo.lettore.ui.idle

import android.graphics.Bitmap
import android.os.Build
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val GRID = 32
private const val FRAME_MS = 50L // 20 fotogrammi al secondo: fluido e leggero

/**
 * Schermata di riposo: nero, con la copertina ricomposta da pixel bianchi sparsi.
 * Sullo schermo AMOLED del Galaxy A6 i pixel neri sono spenti, quindi consuma poco;
 * il disegno si sposta lentamente per non segnare il pannello.
 */
@Composable
fun IdleScreen(cover: ImageBitmap?, key: String?, title: String, artist: String, onWake: () -> Unit) {
    val cells by produceState(emptyList<PixelCell>(), cover, key) {
        value = withContext(Dispatchers.Default) {
            val seed = key?.hashCode() ?: 0
            val luma = cover?.let { lumaGrid(it.asAndroidBitmap()) } ?: discLuma(GRID, seed)
            sparseCells(luma, GRID, seed = seed)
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
            val cell = side / GRID
            // Deriva lentissima, qualche pixel in ogni direzione, contro il burn-in.
            val drift = cell * 1.5f
            val origin = Offset(
                (size.width - side) / 2 + drift * sin(time / 41f),
                (size.height - side) / 2.6f + drift * sin(time / 53f + 1.3f),
            )
            for (pixel in cells) {
                val age = time - pixel.birth
                if (age <= 0f) continue
                val fadeIn = min(1f, age / 0.6f)
                val pulse = 0.35f + 0.65f * max(0f, sin(time * pixel.speed + pixel.phase))
                drawRect(
                    color = Color.White.copy(alpha = fadeIn * pulse),
                    topLeft = origin + Offset(pixel.x * cell, pixel.y * cell),
                    size = Size(cell * 0.78f, cell * 0.78f),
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

/** Luminosità media per cella, da una copertina ridotta alla griglia. */
private fun lumaGrid(source: Bitmap): FloatArray {
    // Le copertine possono arrivare come bitmap hardware, non leggibili pixel per pixel.
    val isHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE
    val software = if (isHardware) source.copy(Bitmap.Config.ARGB_8888, false) else source
    val small = Bitmap.createScaledBitmap(software, GRID, GRID, true)
    val pixels = IntArray(GRID * GRID)
    small.getPixels(pixels, 0, GRID, 0, 0, GRID, GRID)
    return FloatArray(pixels.size) { i ->
        val c = pixels[i]
        val r = (c shr 16 and 0xFF) / 255f
        val g = (c shr 8 and 0xFF) / 255f
        val b = (c and 0xFF) / 255f
        0.2126f * r + 0.7152f * g + 0.0722f * b
    }
}
