package com.music.bitchord.personal

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class MixTest {
    private val known = listOf("Ludovico Einaudi", "Daft Punk", "Sleep", "Einaudi", "Drake", "AC/DC", "Queen")

    private fun parse(text: String) = MixRequest.parse(text, known)

    @Test
    fun readsLengths() {
        assertEquals(45, parse("45 minutes of calm piano").minutes)
        assertEquals(90, parse("1.5 hours of jazz").minutes)
        assertEquals(60, parse("an hour of jazz").minutes)
        assertEquals(30, parse("half an hour of jazz").minutes)
        assertEquals(90, parse("1h 30m of jazz").minutes)
        assertEquals(70, parse("20 songs for running").minutes)
        assertEquals(60, parse("jazz").minutes)
    }

    @Test
    fun leavesTheMoodToSearchFor() {
        assertEquals("calm piano reading", parse("45 minutes of calm piano for reading").words)
        assertEquals("sleep", parse("sleep music").words)
        assertEquals(emptyList<String>(), parse("sleep music").artists)
        assertEquals("upbeat 80s", parse("upbeat 80s music for me").query)
        assertEquals(1980, parse("80s").decade)
        assertEquals(2000, parse("the 2000s").decade)
        assertEquals("00s", parse("2000s").query)
        assertEquals(1990, parse("90's hits").decade)
    }

    @Test
    fun findsArtistsAndTheOnesToLeaveOut() {
        val mix = parse("something like Daft Punk, but no Drake")
        assertEquals(listOf("Daft Punk"), mix.artists)
        assertEquals(listOf("Drake"), mix.without)
        assertEquals(null, mix.query)
        assertEquals(listOf("Ludovico Einaudi"), parse("songs by ludovico einaudi").artists)
        assertEquals(listOf("AC/DC"), parse("ac/dc for the gym").artists)
        assertEquals(listOf("Queen"), parse("songs by Queen").artists)
    }

    @Test
    fun hearsNewAndKnown() {
        assertEquals(0.1f, parse("new rock songs").familiar)
        assertEquals("rock", parse("new rock songs").words)
        assertEquals(0.9f, parse("rock i love").familiar)
        assertEquals(true, parse("clean hip hop").clean)
        assertEquals("hip hop", parse("clean hip hop").words)
    }

    private fun song(id: String, artist: String, length: String = "3:00") =
        Song(videoId = id, title = "T$id", artist = artist, thumbnailUrl = null, durationText = length)

    @Test
    fun fillsTheTimeFromBothSides() {
        val known = (1..40).map { song("k$it", "K${it % 9}") }
        val fresh = (1..40).map { song("f$it", "F${it % 9}") }
        val mix = assembleMix(known, fresh, 0.5f, 60) { true }
        assertEquals(20, mix.size)
        assertEquals(10, mix.count { it.videoId.startsWith("k") })
        assertEquals(18, assembleMix(known, fresh, 0.9f, 60) { true }.count { it.videoId.startsWith("k") })
        assertEquals(true, mix.windowed(4).all { four -> four.map { it.artist }.distinct().size == 4 })
    }

    @Test
    fun runsOutQuietlyAndSkipsWhatDoesNotFit() {
        val mix = assembleMix(
            known = listOf(song("1", "A"), song("1", "A"), song("2", "A", "58:00"), song("3", "B")),
            fresh = emptyList(),
            familiar = 0f,
            minutes = 60,
        ) { it.videoId != "3" }
        assertEquals(listOf("1"), mix.map { it.videoId })
    }

    @Test
    fun shuffleKeepsEverySongAndSpreadsArtists() {
        val songs = (0 until 60).map { it to "A${it % 6}" }
        repeat(50) { seed ->
            val order = SmartShuffle.order(songs, { it.second }, { false }, Random(seed))
            assertEquals(songs.toSet(), order.toSet())
            assertEquals(60, order.size)
            assertEquals(0, order.zipWithNext().count { (a, b) -> a.second == b.second })
        }
    }

    @Test
    fun songsHeardLatelyComeLast() {
        val songs = (0 until 40).map { it to "A$it" }
        val order = SmartShuffle.order(songs, { it.second }, { it.first < 10 }, Random(1))
        assertEquals(true, order.takeLast(10).all { it.first < 10 })
        // All but a few heard lately: nothing to hold them back for.
        assertEquals(40, SmartShuffle.order(songs, { it.second }, { it.first < 38 }, Random(1)).toSet().size)
    }
}
