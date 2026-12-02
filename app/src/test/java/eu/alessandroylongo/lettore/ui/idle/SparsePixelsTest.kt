package eu.alessandroylongo.lettore.ui.idle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SparsePixelsTest {

    private val grid = 40
    private val black = 0xFF000000.toInt()
    private val paper = 0xFFF6F5F1.toInt()
    private val red = 0xFFE03020.toInt()
    private val white = 0xFFFFFFFF.toInt()

    @Test
    fun `pixels keep the cover colour and areas equal to the background stay off`() {
        val colors = IntArray(grid * grid) { i -> if (i % grid < grid / 2) black else red }
        val cells = sparseCells(colors, grid, background = black, seed = 7)
        assertTrue(cells.isNotEmpty())
        assertTrue(cells.all { it.x >= grid / 2 && it.color == red })
    }

    @Test
    fun `on paper, white areas vanish and dark areas print densely`() {
        val colors = IntArray(grid * grid) { i -> if (i % grid < grid / 2) white else black }
        val cells = sparseCells(colors, grid, background = paper, seed = 4)
        assertTrue(cells.all { it.color == black })
        val ratio = cells.size.toFloat() / (grid * grid / 2)
        assertTrue("circa l'88% delle celle nere: $ratio", ratio in 0.8f..0.95f)
    }

    @Test
    fun `stronger contrast gets more pixels`() {
        val dim = 0xFF303030.toInt()
        val colors = IntArray(grid * grid) { i -> if (i % grid < grid / 2) dim else white }
        val cells = sparseCells(colors, grid, background = black, seed = 11)
        val left = cells.count { it.x < grid / 2 }
        val right = cells.size - left
        assertTrue("forte $right, debole $left", right > left * 1.5)
    }

    @Test
    fun `cover identical to the background draws nothing`() {
        assertTrue(sparseCells(IntArray(grid * grid) { paper }, grid, background = paper, seed = 2).isEmpty())
    }

    @Test
    fun `same seed gives the same picture`() {
        val colors = discColors(grid, seed = 3, background = paper)
        assertEquals(sparseCells(colors, grid, background = paper, seed = 3), sparseCells(colors, grid, background = paper, seed = 3))
    }

    @Test
    fun `fallback disc leaves the background empty`() {
        val cells = sparseCells(discColors(grid, 5, background = paper), grid, background = paper, seed = 5)
        assertTrue(cells.isNotEmpty())
        assertTrue(cells.all { it.birth in 0f..4f })
        // Gli angoli sono fuori dal disco: restano carta.
        assertTrue(cells.none { (it.x == 0 && it.y == 0) || (it.x == grid - 1 && it.y == grid - 1) })
    }

    @Test
    fun `dots appear from left to right like a print head`() {
        val colors = IntArray(grid * grid) { black }
        val cells = sparseCells(colors, grid, background = paper, seed = 9, assembleSeconds = 2f)
        val left = cells.filter { it.x < 5 }.map { it.birth }.average()
        val right = cells.filter { it.x >= grid - 5 }.map { it.birth }.average()
        assertTrue("sinistra $left, destra $right", left < 0.5 && right > 1.3)
    }

    @Test
    fun `dot matrix grid has more rows than columns`() {
        assertTrue(DOT_ROWS > DOT_COLUMNS)
        val colors = IntArray(DOT_COLUMNS * DOT_ROWS) { black }
        val cells = sparseCells(colors, DOT_COLUMNS, DOT_ROWS, background = paper, seed = 1)
        assertTrue(cells.any { it.y == DOT_ROWS - 1 })
    }
}
