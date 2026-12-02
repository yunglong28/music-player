package eu.alessandroylongo.lettore.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ShuffleRulesTest {

    private val day = 24 * 60 * 60 * 1000L
    private val now = 100 * day
    private val keys = listOf("a", "b", "c", "d", "e", "f")

    private fun order(current: Int? = null, excluded: Set<String> = emptySet(), lastPlayed: Map<String, Long> = emptyMap()) =
        ruleShuffleOrder(keys, current, excluded, lastPlayed, now, recentMs = 7 * day, random = Random(1)).toList()

    @Test
    fun `result is a permutation of all tracks`() {
        assertEquals(keys.indices.toSet(), order().toSet())
        assertEquals(keys.size, order().size)
    }

    @Test
    fun `current track stays first`() {
        assertEquals(3, order(current = 3).first())
    }

    @Test
    fun `excluded tracks go last`() {
        val result = order(excluded = setOf("a", "c"))
        assertEquals(setOf(0, 2), result.takeLast(2).toSet())
    }

    @Test
    fun `recently played go after fresh ones, oldest first`() {
        val result = order(lastPlayed = mapOf("b" to now - day, "e" to now - 3 * day, "f" to now - 30 * day))
        // b ed e ascoltati negli ultimi 7 giorni: in fondo, prima e (più vecchio) poi b.
        assertEquals(listOf(4, 1), result.takeLast(2))
        // f è stato ascoltato un mese fa: conta come non recente.
        assertTrue(result.indexOf(5) < result.indexOf(4))
    }

    @Test
    fun `excluded beat recent`() {
        val result = order(excluded = setOf("b"), lastPlayed = mapOf("b" to now - day, "c" to now - day))
        assertEquals(listOf(2, 1), result.takeLast(2))
    }
}
