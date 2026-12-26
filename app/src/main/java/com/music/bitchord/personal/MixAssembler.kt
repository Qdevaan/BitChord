package com.music.bitchord.personal

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis

/**
 * Puts a mix together out of songs the listener [known] and [fresh] ones,
 * best first in both, until it is long enough.
 */
fun assembleMix(
    known: List<Song>,
    fresh: List<Song>,
    familiar: Float,
    minutes: Int,
    allows: (Song) -> Boolean,
): List<Song> {
    val goal = minutes * 60_000L
    val seen = HashSet<String>()
    val pools = listOf(known, fresh).map { pool ->
        ArrayDeque(pool.filter { song -> allows(song) && fits(song) })
    }
    val mix = ArrayList<Song>()
    var length = 0L
    var takenKnown = 0
    while (length < goal && pools.any { it.isNotEmpty() }) {
        // Whichever side has fallen behind its share goes next.
        val wantsKnown = takenKnown < familiar * (mix.size + 1)
        val pool = pools[if (wantsKnown) 0 else 1].ifEmpty { pools[if (wantsKnown) 1 else 0] }
        // The next one by somebody not heard in the last few, if there is one near the top.
        val recent = mix.takeLast(ARTIST_GAP).mapTo(HashSet()) { leadArtistKey(it.artist) }
        val at = (0 until minOf(LOOK_AHEAD, pool.size)).firstOrNull { leadArtistKey(pool[it].artist) !in recent } ?: 0
        val song = pool.removeAt(at)
        if (!seen.add(song.videoId) || !seen.add(twinKey(song.title, song.artist))) continue
        if (pool === pools[0]) takenKnown++
        mix += song
        length += lengthOf(song)
    }
    return mix
}

/** Neither an hour-long upload nor a jingle belongs in a mix of songs. */
private fun fits(song: Song): Boolean = lengthOf(song) in MIN_SONG_MS..MAX_SONG_MS && !song.isPodcast

private fun lengthOf(song: Song): Long = song.durationMillis().takeIf { it > 0 } ?: USUAL_SONG_MS

private const val ARTIST_GAP = 3
private const val LOOK_AHEAD = 12
private const val USUAL_SONG_MS = 210_000L
private const val MIN_SONG_MS = 60_000L
private const val MAX_SONG_MS = 12 * 60_000L
