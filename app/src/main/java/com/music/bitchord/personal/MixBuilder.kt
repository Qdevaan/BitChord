package com.music.bitchord.personal

import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.stats.ArtistFacts
import com.music.bitchord.data.stats.ListeningStats
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.Locale

/** Finds the songs a [MixRequest] is made of: some out of the history, some off YouTube Music. */
object MixBuilder {
    suspend fun build(request: MixRequest): List<Song> = coroutineScope {
        val history = ListeningStats.songHistory().sortedByDescending { it.plays }
        val known = knownSongs(request, history)
        val heard = history.mapTo(HashSet()) { it.song.videoId }

        val fresh = listOfNotNull(
            request.query?.let { query -> async { playlistsFor(query) } },
            request.query?.let { query -> async { songsFor(query) } },
        ) + seeds(request, history).map { seed -> async { radio(seed) } } +
            request.artists.map { artist -> async { if (history.none { artist in it.song.artist }) songsFor(artist) else emptyList() } }
        // Dealt round the sources, so no single one is the whole mix.
        val pools = fresh.awaitAll()
        val dealt = (0 until (pools.maxOfOrNull { it.size } ?: 0)).flatMap { row -> pools.mapNotNull { it.getOrNull(row) } }
        val new = dealt.filterNot { it.videoId in heard }

        val gate = Personal.gate()
        val without = request.without.map(::artistKey)
        assembleMix(
            // Asked for by a mood and not by artist, songs known to fit it lead; the rest only fill.
            known = known.shuffled(),
            fresh = new.ifEmpty { dealt },
            familiar = if (known.size < MIN_KNOWN) 0.1f else request.familiar,
            minutes = request.minutes,
        ) { song ->
            gate.allows(song) && !(request.clean && song.isExplicit == true) &&
                (without.isEmpty() || creditedKeys(song).none { it in without }) && !GenreTaste.muted(song)
        }
    }

    private fun knownSongs(request: MixRequest, history: List<PlayedSong>): List<Song> {
        val words = request.words.lowercase(Locale.ROOT)
        val byArtist = history.filter { played -> request.artists.any { it.equals(played.song.artist, true) || artistKey(it) in creditedKeys(played.song) } }
        val byGenre = if (words.isBlank()) {
            emptyList()
        } else {
            history.filter { played ->
                ArtistFacts.genresFor(lead(played.song)).any { genre ->
                    val name = genre.lowercase(Locale.ROOT)
                    name in words || (words.length > 2 && words in name)
                }
            }
        }
        val asked = request.artists.isNotEmpty() || request.query != null
        return (if (asked) byArtist + byGenre else history).distinctBy { it.song.videoId }.take(MAX_KNOWN).map { it.song }
    }

    /** Songs whose radio leads to more of what was asked for. */
    private fun seeds(request: MixRequest, history: List<PlayedSong>): List<Song> = when {
        request.artists.isNotEmpty() -> request.artists.take(3).mapNotNull { artist ->
            history.firstOrNull { artistKey(artist) in creditedKeys(it.song) }?.song
        }
        request.query != null -> emptyList()
        else -> history.take(30).shuffled().take(4).map { it.song }
    }.filter { it.videoId.length == YOUTUBE_ID }

    private suspend fun radio(seed: Song): List<Song> = YtMusicRepository.radio(seed.videoId).getOrDefault(emptyList())

    private suspend fun songsFor(query: String): List<Song> =
        YtMusicRepository.search(query, SearchFilter.SONGS).getOrDefault(emptyList())
            .filterIsInstance<SearchResult.Track>().map { it.song }

    private suspend fun playlistsFor(query: String): List<Song> = coroutineScope {
        YtMusicRepository.search(query, SearchFilter.PLAYLISTS).getOrDefault(emptyList())
            .filterIsInstance<SearchResult.Browse>()
            .take(3)
            .map { found -> async { YtMusicRepository.browseSongs(found.item.browseId).getOrNull()?.songs.orEmpty().take(60) } }
            .awaitAll()
            .flatten()
            .shuffled()
    }

    private fun lead(song: Song) = ListeningStats.primaryArtist(song.artist) ?: song.artist

    private const val MAX_KNOWN = 200
    private const val MIN_KNOWN = 5
    private const val YOUTUBE_ID = 11
}

/** The genres the listener has switched off for suggestions. */
object GenreTaste {
    fun muted(song: Song): Boolean {
        val muted = Personal.prefs.mutedGenres
        if (muted.isEmpty()) return false
        val genres = ArtistFacts.genresFor(ListeningStats.primaryArtist(song.artist) ?: song.artist)
        // Only when nothing else about the artist is wanted.
        return genres.isNotEmpty() && genres.all { it.lowercase(Locale.ROOT) in muted }
    }
}
