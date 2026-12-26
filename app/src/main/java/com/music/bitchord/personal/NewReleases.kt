package com.music.bitchord.personal

import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.stats.ArtistFacts
import com.music.bitchord.data.stats.ListeningStats
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Keeps [ReleaseShelf] up to date with the artists played most. */
object NewReleases {
    /** Looks the artists up again when the last look is old enough, or [force]d. False when nothing answered. */
    suspend fun refresh(force: Boolean = false): Boolean = coroutineScope {
        val store = PersonalStores.releases
        val now = System.currentTimeMillis()
        if (!force && now - store.value.checked < EVERY_MS) return@coroutineScope true
        var answered = false
        // A few at a time: one request an artist, and no hurry.
        artists().chunked(AT_ONCE).forEach { few ->
            few.map { (id, name) -> async { Triple(id, name, YtMusicRepository.artistLanding(id).getOrNull()) } }
                .awaitAll()
                .forEach { (id, name, page) ->
                    if (page == null) return@forEach
                    answered = true
                    store.update { it.merged(id, releasesOn(page.sections, page.name ?: name), now) }
                }
        }
        if (answered) store.update { it.copy(checked = now) }
        answered
    }

    private suspend fun artists(): List<Pair<String, String>> {
        val blocked = Personal.book.blockedArtists.keys
        val minutes = HashMap<String, Long>()
        val ids = HashMap<String, String>()
        ListeningStats.songHistory().forEach { played ->
            val name = ListeningStats.primaryArtist(played.song.artist) ?: return@forEach
            minutes.merge(name, played.ms, Long::plus)
            (ArtistFacts.browseIdFor(name) ?: played.song.artistId)?.takeIf { it.startsWith("UC") }?.let { ids.putIfAbsent(name, it) }
        }
        return minutes.entries.sortedByDescending { it.value }
            .mapNotNull { (name, _) -> ids[name]?.takeIf { artistKey(name) !in blocked }?.let { it to name } }
            .distinctBy { it.first }
            .take(ARTISTS)
    }

    private const val ARTISTS = 30
    private const val AT_ONCE = 4
    private const val EVERY_MS = 12 * 3_600_000L
}
