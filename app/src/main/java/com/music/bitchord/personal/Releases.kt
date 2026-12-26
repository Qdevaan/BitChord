package com.music.bitchord.personal

import com.music.bitchord.data.model.HomeShelf
import kotlinx.serialization.Serializable

@Serializable
data class Release(
    val browseId: String,
    val title: String,
    val artist: String,
    val art: String? = null,
    val year: Int = 0,
    /** When it was first seen on the artist's page, or 0 if it was there from the start. */
    val seen: Long = 0L,
)

/** What is known of the artists' releases, by the artist's page. */
@Serializable
data class ReleaseShelf(
    val artists: Map<String, List<Release>> = emptyMap(),
    val checked: Long = 0L,
) {
    /**
     * This year's releases and everything that has turned up since the artist
     * was first looked at, newest first.
     */
    fun fresh(year: Int, now: Long): List<Release> = artists.values.flatten()
        .filter { it.year >= year || now - it.seen < KEEP_MS }
        .distinctBy { it.browseId }
        .sortedWith(compareByDescending<Release> { it.seen }.thenByDescending { it.year })

    /** Takes in what an artist's page shows now. The first look marks nothing as just out. */
    fun merged(artistId: String, found: List<Release>, now: Long): ReleaseShelf {
        val before = artists[artistId]
        val known = before.orEmpty().associateBy { it.browseId }
        val current = found.map { release ->
            known[release.browseId]?.let { release.copy(seen = it.seen) } ?: release.copy(seen = if (before == null) 0L else now)
        }
        return copy(artists = artists + (artistId to current))
    }

    private companion object {
        const val KEEP_MS = 60L * 86_400_000L
    }
}

/** The albums and singles on an artist's page, with the year each is billed under. */
internal fun releasesOn(sections: List<HomeShelf>, artist: String): List<Release> =
    sections.flatMap { it.items }
        .filter { it.browseId?.startsWith("MPREb") == true }
        .map { item ->
            Release(
                browseId = item.browseId!!,
                title = item.title,
                artist = artist,
                art = item.thumbnailUrl,
                year = YEAR.findAll(item.subtitle).lastOrNull()?.value?.toInt() ?: 0,
            )
        }
        .distinctBy { it.browseId }

private val YEAR = Regex("""\b(?:19|20)\d\d\b""")
