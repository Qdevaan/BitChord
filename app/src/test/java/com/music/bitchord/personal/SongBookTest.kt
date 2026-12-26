package com.music.bitchord.personal

import com.music.bitchord.data.model.ArtistRef
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

class SongBookTest {
    private fun song(id: String, title: String = id, artist: String = "A", explicit: Boolean? = null) =
        Song(videoId = id, title = title, artist = artist, thumbnailUrl = null, isExplicit = explicit)

    @Test
    fun aNoteThatSaysNothingIsDropped() {
        val rated = SongBook().edited(song("1"), 10) { it.copy(rating = 5) }
        assertEquals(5, rated.notes["1"]?.rating)
        assertEquals(10L, rated.notes["1"]?.changed)
        assertEquals(true, rated.edited(song("1"), 11) { it.copy(rating = 0) }.notes.isEmpty())
    }

    @Test
    fun neverPlayAlsoCoversTheSameSongUnderAnotherId() {
        val book = SongBook().edited(song("1", "Hello", "Adele"), 0) { it.copy(never = true) }
        val gate = SongGate(book, now = 0)
        assertEquals(false, gate.allows(song("1", "Hello", "Adele")))
        assertEquals(false, gate.allows(song("2", "hello ", "ADELE")))
        assertEquals(true, gate.allows(song("3", "Hello (Live)", "Adele")))
        assertEquals(true, gate.allows(song("4", "Hello", "Lionel Richie")))
    }

    @Test
    fun aSnoozeRunsOut() {
        val book = SongBook().edited(song("1"), 0) { it.copy(snoozedUntil = 100) }
        assertEquals(false, SongGate(book, now = 99).allows(song("1")))
        assertEquals(true, SongGate(book, now = 100).allows(song("1")))
    }

    @Test
    fun aBlockedArtistIsFoundInAnyCredit() {
        val gate = SongGate(SongBook().withArtistBlocked("Drake", true), now = 0)
        assertEquals(false, gate.allows(song("1", artist = "Drake")))
        assertEquals(false, gate.allows(song("2", artist = "Future & Drake")))
        assertEquals(false, gate.allows(song("3", artist = "Rihanna feat. Drake")))
        assertEquals(true, gate.allows(song("4", artist = "Nick Drake")))
        val linked = song("5", artist = "Various").copy(artists = listOf(ArtistRef("Drake")))
        assertEquals(false, gate.allows(linked))
    }

    @Test
    fun anArtistWithAnAmpersandCanBeBlocked() {
        val book = SongBook().withArtistBlocked("Simon & Garfunkel", true)
        assertEquals(false, SongGate(book, 0).allows(song("1", artist = "Simon & Garfunkel")))
        assertEquals(true, SongGate(book, 0).allows(song("2", artist = "Paul Simon")))
        assertEquals(true, book.withArtistBlocked("simon & garfunkel", false).blockedArtists.isEmpty())
    }

    @Test
    fun explicitSongsAreHiddenOnlyWhenAsked() {
        assertEquals(true, SongGate(SongBook(), 0).allows(song("1", explicit = true)))
        val gate = SongGate(SongBook(), 0, hideExplicit = true)
        assertEquals(false, gate.allows(song("1", explicit = true)))
        assertEquals(true, gate.allows(song("2", explicit = null)))
    }

    @Test
    fun duplicatesAreFoundByIdAndByName() {
        val list = listOf(
            song("1", "Halo", "Beyoncé"),
            song("2", "Halo (Official Video)", "Beyoncé"),
            song("3", "Halo (Live)", "Beyoncé"),
            song("4", "Halo", "Someone Else"),
            song("1", "Halo", "Beyoncé"),
        )
        assertEquals(listOf(DuplicateGroup(0, listOf(1, 4))), findDuplicates(list))
    }

    @Test
    fun aPlaylistIsInOneFolderAtMost() {
        val folders = PlaylistFolders().created("a", "Gym").created("b", "Home")
        val moved = folders.placed("VL1", "a").placed("VL1", "b")
        assertEquals("b", moved.folderOf("VL1")?.id)
        assertEquals(emptyList<String>(), moved.folders.first().playlists)
        assertEquals(null, moved.placed("VL1", null).folderOf("VL1"))
        assertEquals(null, moved.removed("b").folderOf("VL1"))
    }
}
