package eu.alessandroylongo.lettore.ui.idle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SparsePixelsTest {

    private val grid = 32

    @Test
    fun `black areas stay off, bright areas light up sparsely`() {
        // Metà sinistra nera, metà destra bianca.
        val luma = FloatArray(grid * grid) { i -> if (i % grid < grid / 2) 0f else 1f }
        val cells = sparseCells(luma, grid, density = 0.5f, seed = 7)
        assertTrue(cells.all { it.x >= grid / 2 })
        val brightCells = grid * grid / 2
        assertTrue("sparsa: circa metà delle celle chiare", cells.size in (brightCells * 0.35).toInt()..(brightCells * 0.65).toInt())
    }

    @Test
    fun `same seed gives the same picture`() {
        val luma = discLuma(grid, seed = 3)
        assertEquals(sparseCells(luma, grid, seed = 3), sparseCells(luma, grid, seed = 3))
    }

    @Test
    fun `dark covers are normalized and still show a shape`() {
        val luma = FloatArray(grid * grid) { i -> if (i % grid < grid / 2) 0.02f else 0.12f }
        assertTrue(sparseCells(luma, grid, seed = 1).isNotEmpty())
    }

    @Test
    fun `pixels assemble within the given time`() {
        val cells = sparseCells(discLuma(grid, 5), grid, seed = 5, assembleSeconds = 3f)
        assertTrue(cells.all { it.birth in 0f..3f })
    }
}
