package eu.alessandroylongo.lettore.ui.idle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import eu.alessandroylongo.lettore.ui.theme.Palette
import kotlin.math.ceil
import kotlin.random.Random

/**
 * Velo a quadretti per il passaggio fra app e schermata di riposo: a [progress] 0 non c'è,
 * a 1 copre tutto. Ogni quadretto ha una soglia casuale, quindi lo schermo si riempie
 * e si svuota a pixel sparsi, come la copertina.
 */
@Composable
fun PixelVeil(progress: Float) {
    val thresholds = remember { FloatArray(4096) { Random(it * 31 + 7).nextFloat() } }
    Canvas(Modifier.fillMaxSize()) {
        val cell = 22.dp.toPx()
        val columns = ceil(size.width / cell).toInt()
        val rows = ceil(size.height / cell).toInt()
        for (y in 0 until rows) {
            for (x in 0 until columns) {
                val i = (y * columns + x) % thresholds.size
                if (thresholds[i] < progress) {
                    // Due grigi dell'app alternati: la trama resta discreta.
                    val color = if ((x + y) % 3 == 0) Palette.Groove else Palette.Body
                    drawRect(color, topLeft = Offset(x * cell, y * cell), size = Size(cell + 0.5f, cell + 0.5f))
                }
            }
        }
    }
}
