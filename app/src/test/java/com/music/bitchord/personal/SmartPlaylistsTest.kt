package com.music.bitchord.personal

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class SmartPlaylistsTest {
    private val today = LocalDate.of(2026, 12, 26)

    private fun song(id: String) = Song(videoId = id, title = id, artist = "A $id", thumbnailUrl = null)

    private fun played(id: String, vararg days: Pair<LocalDate, Int>, parts: Map<Int, Int> = emptyMap()) =
        PlayedSong(
            song = song(id),
            ms = days.sumOf { it.second } * 200_000L,
            plays = days.sumOf { it.second },
            lastPlayed = days.maxOf { it.first }.toEpochDay(),
            days = days.toMap(),
            parts = parts,
        )

    private fun lists(vararg history: PlayedSong, book: SongBook = SongBook(), hour: Int = 9) =
        SmartPlaylists(history.toList(), book, today, hour)

    private fun ids(songs: List<Song>) = songs.map { it.videoId }

    @Test
    fun onRepeatCountsOnlyTheLastThirtyDays() {
        val lists = lists(
            played("old", today.minusDays(90) to 50),
            played("now", today.minusDays(2) to 3),
            played("more", today.minusDays(5) to 4),
            played("once", today to 1),
        )
        assertEquals(listOf("more", "now"), ids(lists.songs(SmartList.REPEAT)))
        assertEquals(listOf("old", "more", "now"), ids(lists.songs(SmartList.FAVOURITES)))
    }

    @Test
    fun forgottenSongsWereLovedAndLeft() {
        val lists = lists(
            played("left", today.minusDays(100) to 6),
            played("kept", today.minusDays(100) to 6, today.minusDays(3) to 1),
            played("minor", today.minusDays(100) to 1),
        )
        assertEquals(listOf("left"), ids(lists.songs(SmartList.FORGOTTEN)))
        assertEquals(emptyList<String>(), ids(lists.songs(SmartList.DISCOVERED)))
    }

    @Test
    fun onThisDayLooksBackWholeMonthsAndYears() {
        val lists = lists(
            played("year", LocalDate.of(2025, 12, 26) to 2),
            played("month", LocalDate.of(2026, 11, 27) to 1),
            played("other", LocalDate.of(2026, 10, 3) to 9),
        )
        assertEquals(listOf(1, 12), lists.memories().map { it.monthsAgo })
        assertEquals(listOf("month", "year"), ids(lists.songs(SmartList.ON_THIS_DAY)))
    }

    @Test
    fun theMixForNowFollowsTheTimeOfDay() {
        val history = arrayOf(
            played("dawn", today to 3, parts = mapOf(1 to 3)),
            played("dusk", today to 3, parts = mapOf(3 to 3)),
        )
        assertEquals(listOf("dawn"), ids(lists(*history, hour = 8).songs(SmartList.NOW)))
        assertEquals(listOf("dusk"), ids(lists(*history, hour = 20).songs(SmartList.NOW)))
        assertEquals(listOf(0, 1, 2, 3), listOf(0, 6, 12, 23).map(::dayPart))
    }

    @Test
    fun aRuleNeedsEveryConditionMet() {
        val book = SongBook()
            .edited(song("a"), 1) { it.copy(rating = 5, tags = listOf("gym")) }
            .edited(song("b"), 2) { it.copy(rating = 3, tags = listOf("gym")) }
            .edited(song("c"), 3) { it.copy(rating = 4) }
            .edited(song("d"), 4) { it.copy(rating = 5, tags = listOf("gym"), never = true) }
        val lists = lists(played("b", today to 9), book = book)
        val gym = SmartRule(id = "1", name = "Gym", tag = "gym", order = SmartOrder.RATING)
        assertEquals(listOf("a", "b"), ids(lists.songs(gym)))
        assertEquals(listOf("a"), ids(lists.songs(gym.copy(minRating = 4))))
        assertEquals(listOf("b"), ids(lists.songs(gym.copy(minPlays = 2))))
        assertEquals(listOf("a"), ids(lists.songs(gym.copy(restedDays = 10))))
        assertEquals(listOf("a", "c"), ids(lists.songs(SmartList.TOP_RATED)).sorted())
    }

    @Test
    fun aPageIsFoundByItsId() {
        val rules = SmartRules(listOf(SmartRule(id = "7", name = "Mine")))
        val lists = lists(played("a", today to 3))
        assertEquals(listOf("a"), lists.songsOf(SmartPlaylists.browseId(SmartList.REPEAT), rules)?.let(::ids))
        assertEquals(listOf("a"), lists.songsOf(SmartPlaylists.browseId(rules.rules[0]), rules)?.let(::ids))
        assertEquals(null, lists.songsOf("local:smart:rule:gone", rules))
        assertEquals("a:b", SmartPlaylists.tagOf(SmartPlaylists.tagBrowseId("a:b")))
    }
}
