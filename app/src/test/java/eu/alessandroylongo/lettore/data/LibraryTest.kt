package eu.alessandroylongo.lettore.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryTest {

    private fun track(
        id: Long,
        title: String,
        albumArtist: String = "Burial",
        album: String = "Untrue",
        albumId: Long = 1,
        disc: Int = 0,
        number: Int = 0,
    ) = Track(
        id = id,
        title = title,
        artist = albumArtist,
        albumArtist = albumArtist,
        album = album,
        albumId = albumId,
        discNumber = disc,
        trackNumber = number,
        durationMs = 1_000,
    )

    @Test
    fun `album tracks follow disc and track number`() {
        val library = Library(
            listOf(
                track(1, "C", disc = 2, number = 1),
                track(2, "A", disc = 1, number = 2),
                track(3, "B", disc = 1, number = 1),
            ),
        )
        assertEquals(listOf("B", "A", "C"), library.album(1)!!.tracks.map { it.title })
    }

    @Test
    fun `songs sort alphabetically ignoring case and accents`() {
        val library = Library(listOf(track(1, "zebra"), track(2, "Èlite"), track(3, "alba")))
        assertEquals(listOf("alba", "Èlite", "zebra"), library.songs.map { it.title })
    }

    @Test
    fun `artists group their albums`() {
        val library = Library(
            listOf(
                track(1, "Archangel", album = "Untrue", albumId = 1),
                track(2, "Distant Lights", album = "Burial", albumId = 2),
                track(3, "Windowlicker", albumArtist = "Aphex Twin", album = "Windowlicker", albumId = 3),
            ),
        )
        assertEquals(listOf("Aphex Twin", "Burial"), library.artists.map { it.name })
        assertEquals(2, library.artist("Burial")!!.albums.size)
        assertEquals(2, library.artist("Burial")!!.tracks.size)
        assertNull(library.artist("Nessuno"))
    }

    @Test
    fun `key ignores media store id, case and surrounding spaces`() {
        val first = track(1, "Archangel ")
        val recopied = track(99, "archangel", albumArtist = "BURIAL")
        assertEquals(first.key, recopied.key)
        assertTrue(Library(listOf(recopied)).byKey.containsKey(first.key))
    }

    @Test
    fun `empty library`() {
        assertTrue(Library(emptyList()).isEmpty)
    }
}
