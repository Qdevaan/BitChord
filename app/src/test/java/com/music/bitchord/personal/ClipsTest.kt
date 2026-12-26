package com.music.bitchord.personal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipsTest {
    private val talk = Video("talk", "A long talk", "Someone", length = "1:00:00")
    private val song = Video("song", "A song (Official Video)", "Someone", length = "3:00")

    @Test
    fun onlyWhatIsntMusicIsKeptApart() {
        val book = ClipBook().with(listOf(talk, song))
        assertEquals(setOf("talk"), book.clips.keys)
    }

    @Test
    fun theListenersWordStands() {
        val music = ClipBook().with(listOf(talk)).counted(talk, asMusic = true)
        assertTrue(music.with(listOf(talk)).clips.isEmpty())
        val apart = music.counted(talk, asMusic = false)
        assertTrue("talk" in apart.clips)
        assertFalse("talk" in apart.music)
    }

    @Test
    fun theOldestClipsMakeRoom() {
        val many = (0 until 1_600).map { talk.copy(id = "v$it") }
        val book = ClipBook().with(many)
        assertEquals(1_500, book.clips.size)
        assertFalse("v0" in book.clips)
        assertTrue("v1599" in book.clips)
    }

    @Test
    fun searchesAreRememberedOnce() {
        val book = ClipBook().searched("rome").searched("bread").searched(" Rome ").searched("")
        assertEquals(listOf("Rome", "bread"), book.searches)
    }

    @Test
    fun aVideoKeepsTheTimeItWasFirstSeenWith() {
        val old = talk.copy(posted = 100)
        val book = ClipBook().following(FollowedChannel("UC", "Someone", videos = listOf(old)), true)
        val now = book.refreshed("UC", listOf(talk.copy(id = "new", posted = 500), talk.copy(posted = 90)))
        assertEquals(listOf("new" to 500L, "talk" to 100L), now.newest.map { it.id to it.posted })
        // One that is no longer followed doesn't come back.
        assertTrue(now.following(FollowedChannel("UC", ""), false).refreshed("UC", listOf(talk)).channels.isEmpty())
    }

    @Test
    fun goesOnWhereALongVideoWasLeft() {
        val minute = 60_000L
        assertEquals(10 * minute - 3_000, ClipMark(10 * minute, 60 * minute, 0).resume)
        assertNull("too short", ClipMark(2 * minute, 4 * minute, 0).resume)
        assertNull("barely begun", ClipMark(20_000, 60 * minute, 0).resume)
        assertNull("all but over", ClipMark(58 * minute, 60 * minute, 0).resume)
        assertEquals(0f, ClipMark(5, 0, 0).part)
    }

    @Test
    fun theLastHeardComesFirst() {
        val minute = 60_000L
        val book = ClipBook().with(listOf(talk, talk.copy(id = "b"), talk.copy(id = "done")))
        val marks = ClipMarks()
            .with("talk", ClipMark(10 * minute, 60 * minute, at = 1))
            .with("b", ClipMark(10 * minute, 60 * minute, at = 2))
            .with("done", ClipMark(60 * minute, 60 * minute, at = 3))
            .with("unknown", ClipMark(10 * minute, 60 * minute, at = 4))
        assertEquals(listOf("b", "talk"), Clips.unfinished(book, marks).map { it.first.id })
        val full = (0 until 250).fold(ClipMarks()) { all, i -> all.with("v$i", ClipMark(1, 2, at = i.toLong())) }
        assertEquals(200, full.marks.size)
        assertFalse("v0" in full.marks)
    }
}
