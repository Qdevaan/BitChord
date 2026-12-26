package com.music.bitchord.personal

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AllSongsTest {
    private fun song(id: String, title: String, artist: String, uri: String? = null) =
        Song(videoId = id, title = title, artist = artist, thumbnailUrl = null, durationText = null, localUri = uri)

    private fun played(song: Song, plays: Int, last: Long) = PlayedSong(song, 1000L, plays, last, emptyMap())

    private val all = AllSongs(
        sources = mapOf(
            SongPlace.LIKED to listOf(song("a", "Zebra", "Beta"), song("b", "(apple)", "Alpha")),
            SongPlace.DOWNLOADED to listOf(song("a", "Zebra", "Beta", "file:a")),
        ),
        history = listOf(played(song("a", "Zebra", "Beta"), 3, 50), played(song("c", "Mango", "Alpha"), 5, 10), played(song("d", "Once", "X"), 1, 99)),
        book = SongBook(mapOf("b" to SongNote("b", "(apple)", "Alpha", rating = 5))),
    )

    @Test
    fun everySongOnceWithAllItsPlaces() {
        assertEquals(setOf("a", "b", "c"), all.songs.map { it.song.videoId }.toSet())
        val zebra = all.songs.first { it.song.videoId == "a" }
        assertEquals(setOf(SongPlace.LIKED, SongPlace.DOWNLOADED, SongPlace.PLAYED), zebra.places)
        assertEquals("file:a", zebra.song.localUri)
        assertTrue(SongPlace.DEVICE !in all.places)
    }

    @Test
    fun sortsAndFilters() {
        fun ids(place: SongPlace?, words: String, sort: SongSort) = all.pick(place, words, sort).joinToString("") { it.song.videoId }
        assertEquals("bca", ids(null, "", SongSort.TITLE))
        assertEquals("bca", ids(null, "", SongSort.ARTIST))
        assertEquals("cab", ids(null, "", SongSort.MOST_PLAYED))
        assertEquals("acb", ids(null, "", SongSort.LAST_PLAYED))
        assertEquals("bca", ids(null, "", SongSort.RATING))
        assertEquals("a", ids(SongPlace.DOWNLOADED, "", SongSort.TITLE))
        assertEquals("c", ids(null, "alpha MAN", SongSort.TITLE))
    }
}
