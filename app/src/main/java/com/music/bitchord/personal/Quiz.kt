package com.music.bitchord.personal

import com.music.bitchord.data.model.Song
import kotlin.random.Random

/** One question of the music quiz: a clip of [answer], and the names to choose from. */
data class QuizQuestion(val answer: Song, val choices: List<Song>, val from: Float)

object Quiz {
    const val QUESTIONS = 10
    const val CHOICES = 4
    const val CLIP_SECONDS = 15

    /** Ten questions out of [history], favourites likelier; null when too little has been heard to ask about. */
    fun make(history: List<PlayedSong>, random: Random = Random.Default): List<QuizQuestion>? {
        val pool = history.filter { it.plays >= 2 && !it.song.isPodcast }
            .distinctBy { twinKey(it.song.title, it.song.artist) }
            .sortedByDescending { it.plays }
            .take(300)
            .map { it.song }
        if (pool.size < QUESTIONS * 2) return null
        // A lower draw is asked sooner; the ones played most draw from a smaller hat.
        val asked = pool.mapIndexed { index, song -> random.nextFloat() * (index + 20) to song }
            .sortedBy { it.first }.take(QUESTIONS).map { it.second }.shuffled(random)
        return asked.map { answer ->
            val others = pool.filter { twinKey(it.title, "") != twinKey(answer.title, "") }.shuffled(random)
            // One by the same artist makes it a question worth asking.
            val near = others.firstOrNull { leadArtistKey(it.artist) == leadArtistKey(answer.artist) }
            val wrong = (listOfNotNull(near) + others).distinctBy { twinKey(it.title, "") }.take(CHOICES - 1)
            QuizQuestion(answer, (wrong + answer).shuffled(random), 0.2f + random.nextFloat() * 0.45f)
        }
    }

    /** 1000 for an answer at once, 500 at the end of the clip, none for a wrong one. */
    fun points(right: Boolean, afterMs: Long): Int =
        if (!right) 0 else (1000 - 500 * (afterMs.coerceIn(0, CLIP_SECONDS * 1000L)) / (CLIP_SECONDS * 1000L)).toInt()
}
