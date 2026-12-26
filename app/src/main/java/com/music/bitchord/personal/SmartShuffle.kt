package com.music.bitchord.personal

import kotlin.random.Random

/**
 * A shuffle that sounds shuffled.
 *
 * Pure chance puts one artist three times in a row and brings back what played
 * this morning, and both are heard as a broken shuffle. Here each artist's
 * songs are dealt out evenly over the whole list from a random start, and songs
 * heard lately wait in its second half.
 */
object SmartShuffle {
    fun <T> order(items: List<T>, artistOf: (T) -> String, heardLately: (T) -> Boolean, random: Random): List<T> {
        if (items.size < 3) return items.shuffled(random)
        val (rested, recent) = items.shuffled(random).partition { !heardLately(it) }
        // With nearly everything heard lately there is no rested half to lead with.
        if (rested.size < items.size / 4) return spread(items.shuffled(random), artistOf, random)
        return spread(rested, artistOf, random) + spread(recent, artistOf, random)
    }

    private fun <T> spread(items: List<T>, artistOf: (T) -> String, random: Random): List<T> {
        val places = ArrayList<Pair<Double, T>>(items.size)
        items.groupBy(artistOf).values.forEach { songs ->
            val gap = 1.0 / songs.size
            val start = random.nextDouble() * gap
            songs.forEachIndexed { index, song ->
                places += start + gap * index + (random.nextDouble() - 0.5) * gap * JITTER to song
            }
        }
        val dealt = places.sortedBy { it.first }.map { it.second }.toMutableList()
        // Two neighbours by one artist swap with the next that is by another.
        for (i in 1 until dealt.size) {
            if (artistOf(dealt[i]) != artistOf(dealt[i - 1])) continue
            val other = (i + 1 until dealt.size).firstOrNull { artistOf(dealt[it]) != artistOf(dealt[i]) } ?: break
            dealt.add(i, dealt.removeAt(other))
        }
        return dealt
    }

    private const val JITTER = 0.4
}
