package eu.alessandroylongo.lettore.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistOpsTest {

    private val a = Playlist(id = "a", name = "Notte", trackKeys = listOf("k1", "k2", "k1"))
    private val b = Playlist(id = "b", name = "Mattina")

    @Test
    fun `add appends only to the target playlist`() {
        val result = PlaylistOps.add(listOf(a, b), "b", listOf("k3"))
        assertEquals(listOf("k1", "k2", "k1"), result[0].trackKeys)
        assertEquals(listOf("k3"), result[1].trackKeys)
    }

    @Test
    fun `removeAt removes the exact occurrence`() {
        val result = PlaylistOps.removeAt(listOf(a), "a", 2)
        assertEquals(listOf("k1", "k2"), result[0].trackKeys)
    }

    @Test
    fun `removeAt ignores an index out of range`() {
        assertEquals(listOf(a), PlaylistOps.removeAt(listOf(a), "a", 7))
    }

    @Test
    fun `delete removes the playlist`() {
        assertEquals(listOf(b), PlaylistOps.delete(listOf(a, b), "a"))
    }

    @Test
    fun `resolve skips missing tracks and keeps stored positions`() {
        val track = Track(1, "T", "X", "X", "Y", 1, 0, 0, 0)
        val resolved = PlaylistOps.resolve(a, mapOf("k1" to track))
        assertEquals(listOf(0, 2), resolved.map { it.index })
    }
}
