package eu.alessandroylongo.lettore.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset

/**
 * Icone a pixel, coerenti con PP NeueBit, che non contiene i simboli di
 * riproduzione. Ogni icona è una griglia di celle piene.
 */
@Immutable
class PixelShape(val width: Int, val height: Int, val cells: List<IntOffset>)

object PixelShapes {
    private val triangleWidths = intArrayOf(1, 2, 3, 4, 3, 2, 1)

    private fun triangle(x0: Int, pointingLeft: Boolean): List<IntOffset> = buildList {
        triangleWidths.forEachIndexed { y, width ->
            repeat(width) { i -> add(IntOffset(if (pointingLeft) x0 + 3 - i else x0 + i, y)) }
        }
    }

    private fun bar(x: Int): List<IntOffset> = List(7) { y -> IntOffset(x, y) }

    val Play = PixelShape(4, 7, triangle(0, pointingLeft = false))
    val Pause = PixelShape(5, 7, bar(0) + bar(1) + bar(3) + bar(4))
    val Next = PixelShape(10, 7, triangle(0, false) + triangle(4, false) + bar(9))
    val Previous = PixelShape(10, 7, bar(0) + triangle(2, true) + triangle(6, true))

    /** Batteria con quattro tacche: contorno 11×7, polo a destra; in carica, un fulmine sul polo. */
    fun battery(percent: Int, charging: Boolean = false): PixelShape {
        val notches = ((percent + 12) / 25).coerceIn(0, 4)
        val cells = buildList {
            for (x in 0..10) {
                add(IntOffset(x, 0))
                add(IntOffset(x, 6))
            }
            for (y in 1..5) {
                add(IntOffset(0, y))
                add(IntOffset(10, y))
            }
            for (y in 2..4) add(IntOffset(11, y))
            repeat(notches) { n ->
                val x = 2 + n * 2
                for (y in 2..4) add(IntOffset(x, y))
            }
            if (charging) {
                // Fulmine a pixel accanto al polo.
                listOf(15 to 0, 14 to 1, 14 to 2, 13 to 3, 14 to 3, 15 to 3, 14 to 4, 13 to 5, 13 to 6)
                    .forEach { (x, y) -> add(IntOffset(x, y)) }
            }
        }
        return PixelShape(if (charging) 16 else 12, 7, cells)
    }
}

@Composable
fun PixelIcon(shape: PixelShape, color: Color, pixel: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(pixel * shape.width, pixel * shape.height)) {
        val side = size.width / shape.width
        shape.cells.forEach { cell ->
            drawRect(color, topLeft = Offset(cell.x * side, cell.y * side), size = Size(side, side))
        }
    }
}
