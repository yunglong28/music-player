package eu.alessandroylongo.lettore.playback

import org.junit.Assert.assertArrayEquals
import org.junit.Test

class QueueOrderTest {

    // Coda casuale di 5 brani suonata nell'ordine 3, 0, 4, 1, 2; il brano corrente è il 0.
    private val shuffled = listOf(3, 0, 4, 1, 2)

    @Test
    fun `play next lands right after the current track`() {
        // Due brani aggiunti in fondo alla lista (indici 5 e 6), da suonare subito dopo lo 0.
        val order = reorderAfterInsert(shuffled, insertAt = 5, count = 2, anchor = 0)
        assertArrayEquals(intArrayOf(3, 0, 5, 6, 4, 1, 2), order)
    }

    @Test
    fun `add to queue lands at the end of the play order`() {
        val order = reorderAfterInsert(shuffled, insertAt = 5, count = 1, anchor = 2)
        assertArrayEquals(intArrayOf(3, 0, 4, 1, 2, 5), order)
    }

    @Test
    fun `indices after the insertion point shift`() {
        val order = reorderAfterInsert(listOf(0, 1, 2), insertAt = 1, count = 2, anchor = 0)
        assertArrayEquals(intArrayOf(0, 1, 2, 3, 4), order)
    }

    @Test
    fun `missing anchor appends`() {
        val order = reorderAfterInsert(listOf(1, 0), insertAt = 2, count = 1, anchor = null)
        assertArrayEquals(intArrayOf(1, 0, 2), order)
    }
}
