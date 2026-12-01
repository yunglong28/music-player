package eu.alessandroylongo.lettore.data

import org.junit.Assert.assertEquals
import org.junit.Test

class TagFallbackTest {

    @Test
    fun `artist and album come from the two folders above the file`() {
        val names = foldersFromPath("/storage/emulated/0/Music/Lettore/Cindy Lee/Diamond Jubilee/01 Diamond Jubilee.wav")
        assertEquals(FolderNames("Cindy Lee", "Diamond Jubilee"), names)
    }

    @Test
    fun `short or missing paths give nothing`() {
        assertEquals(FolderNames(null, null), foldersFromPath("song.mp3"))
        assertEquals(FolderNames(null, null), foldersFromPath(null))
    }

    @Test
    fun `leading number becomes the track number`() {
        assertEquals(2 to "Near Dark", splitTrackNumber("02 Near Dark", 0))
        assertEquals(11 to "Ghosts", splitTrackNumber("11 - Ghosts", 0))
    }

    @Test
    fun `tagged track number wins and title stays intact`() {
        assertEquals(3 to "99 Problems", splitTrackNumber("99 Problems", 3))
    }

    @Test
    fun `titles without a number are unchanged`() {
        assertEquals(0 to "Archangel", splitTrackNumber("Archangel", 0))
    }
}
