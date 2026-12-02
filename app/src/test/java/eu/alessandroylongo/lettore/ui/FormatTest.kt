package eu.alessandroylongo.lettore.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {

    @Test
    fun `minutes and seconds`() {
        assertEquals("3:07", formatTime(187_000))
    }

    @Test
    fun `hours when needed`() {
        assertEquals("1:02:45", formatTime(3_765_000))
    }

    @Test
    fun `negative values clamp to zero`() {
        assertEquals("0:00", formatTime(-500))
    }

    @Test
    fun `album duration in minutes and hours`() {
        assertEquals("42 min", formatDuration(42 * 60_000L))
        assertEquals("1 h 12 min", formatDuration(72 * 60_000L))
    }
}
