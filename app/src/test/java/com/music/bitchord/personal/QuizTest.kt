package com.music.bitchord.personal

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class QuizTest {
    private fun played(n: Int, plays: Int = 3) = PlayedSong(
        song = Song(videoId = "v$n", title = "Song $n", artist = "Artist ${n % 7}", thumbnailUrl = null),
        ms = 1000, plays = plays, lastPlayed = 0, days = emptyMap(),
    )

    @Test
    fun asksTenDifferentSongsWithOneRightAnswerEach() {
        repeat(30) { seed ->
            val quiz = Quiz.make(List(40, ::played), Random(seed))!!
            assertEquals(10, quiz.map { it.answer.videoId }.toSet().size)
            quiz.forEach { question ->
                assertEquals(4, question.choices.map { it.title }.toSet().size)
                assertEquals(1, question.choices.count { it.videoId == question.answer.videoId })
                assertTrue(question.choices.any { it !== question.answer && it.artist == question.answer.artist })
            }
        }
    }

    @Test
    fun wantsEnoughToAskAbout() {
        assertEquals(null, Quiz.make(List(19, ::played)))
        assertEquals(null, Quiz.make(List(60) { played(it, plays = 1) }))
    }

    @Test
    fun aQuickAnswerIsWorthMore() {
        assertEquals(1000, Quiz.points(true, 0))
        assertEquals(500, Quiz.points(true, 60_000))
        assertEquals(0, Quiz.points(false, 0))
    }
}
