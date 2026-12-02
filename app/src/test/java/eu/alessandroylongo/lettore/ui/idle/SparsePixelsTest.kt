package eu.alessandroylongo.lettore.ui.idle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SparsePixelsTest {

    private val grid = 40
    private val black = 0xFF000000.toInt()
    private val red = 0xFFE03020.toInt()
    private val white = 0xFFFFFFFF.toInt()

    @Test
    fun `pixels keep the cover colour and black stays off`() {
        // Metà sinistra nera, metà destra rossa.
        val colors = IntArray(grid * grid) { i -> if (i % grid < grid / 2) black else red }
        val cells = sparseCells(colors, grid, seed = 7)
        assertTrue(cells.isNotEmpty())
        assertTrue(cells.all { it.x >= grid / 2 && it.color == red })
    }

    @Test
    fun `bright areas are dense but still sparse`() {
        val colors = IntArray(grid * grid) { white }
        val cells = sparseCells(colors, grid, density = 0.88f, seed = 3)
        val ratio = cells.size.toFloat() / (grid * grid)
        assertTrue("circa l'88% delle celle: $ratio", ratio in 0.8f..0.95f)
    }

    @Test
    fun `brighter areas get more pixels than darker ones`() {
        val dim = 0xFF303030.toInt()
        val colors = IntArray(grid * grid) { i -> if (i % grid < grid / 2) dim else white }
        val cells = sparseCells(colors, grid, seed = 11)
        val left = cells.count { it.x < grid / 2 }
        val right = cells.size - left
        assertTrue("chiaro $right, scuro $left", right > left * 2)
    }

    @Test
    fun `same seed gives the same picture`() {
        val colors = discColors(grid, seed = 3)
        assertEquals(sparseCells(colors, grid, seed = 3), sparseCells(colors, grid, seed = 3))
    }

    @Test
    fun `pixels assemble within the given time`() {
        val cells = sparseCells(discColors(grid, 5), grid, seed = 5, assembleSeconds = 4f)
        assertTrue(cells.all { it.birth in 0f..4f })
    }

    @Test
    fun `uniform black cover stays dark`() {
        assertTrue(sparseCells(IntArray(grid * grid) { black }, grid, seed = 2).isEmpty())
    }
}
