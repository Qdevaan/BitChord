package com.music.bitchord.personal

import com.music.bitchord.data.model.Song
import java.util.Locale

/** Copies of one song in a list, by their place in it. The first is the one to keep. */
data class DuplicateGroup(val keep: Int, val extras: List<Int>)

/**
 * Finds the songs [songs] holds more than once.
 *
 * The same id twice is a duplicate, and so is the same title by the same
 * artists under another id. A live take, a remix or a sped-up cut says so in
 * its title and stays; the words that only describe the upload do not count.
 */
fun findDuplicates(songs: List<Song>): List<DuplicateGroup> {
    val firstOf = HashMap<String, Int>()
    val extras = LinkedHashMap<Int, MutableList<Int>>()
    songs.forEachIndexed { index, song ->
        val keys = listOf("id:" + song.videoId, "name:" + songKey(song))
        val first = keys.firstNotNullOfOrNull { firstOf[it] }
        if (first == null) {
            keys.forEach { firstOf[it] = index }
        } else {
            extras.getOrPut(first) { ArrayList() } += index
            keys.forEach { firstOf.putIfAbsent(it, first) }
        }
    }
    return extras.map { (keep, others) -> DuplicateGroup(keep, others) }
}

private fun songKey(song: Song): String {
    val title = song.title.lowercase(Locale.ROOT).replace(UPLOAD_WORDS, " ").replace(NOT_A_LETTER, " ").trim()
    val lead = song.artists.firstOrNull()?.let { artistKey(it.name) } ?: leadArtistKey(song.artist)
    return title.ifEmpty { song.videoId } + "\u0000" + lead
}

private val UPLOAD_WORDS = Regex(
    """[(\[]\s*(?:official\s+)?(?:music\s+|lyrics?\s+|hd\s+|4k\s+)?(?:video|audio|visuali[sz]er|lyrics?)\s*[)\]]""",
)
private val NOT_A_LETTER = Regex("""[^\p{L}\p{N}]+""")
