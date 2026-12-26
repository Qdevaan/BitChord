package com.music.bitchord.personal

import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.TrackMatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger

/** Turns the lines of a playlist file back into songs that can be played. */
object PlaylistImport {
    /** The song for every one of [lines], null where none was found, in order. */
    suspend fun match(lines: List<FileSong>, onProgress: (Int) -> Unit): List<Song?> = coroutineScope {
        val gate = Semaphore(AT_ONCE)
        val done = AtomicInteger()
        lines.map { line ->
            async {
                gate.withPermit { find(line) }.also { onProgress(done.incrementAndGet()) }
            }
        }.awaitAll()
    }

    private suspend fun find(line: FileSong): Song? {
        // A link names the song outright.
        line.videoId?.let { id -> YtMusicRepository.trackLinks(id).getOrNull()?.takeIf { it.title.isNotBlank() }?.let { return it } }
        if (line.title.isBlank()) return null
        val target = TrackMatcher.Target(line.title, line.artist, line.seconds, line.album)
        for (query in TrackMatcher.queries(target).take(2)) {
            val songs = YtMusicRepository.search(query, SearchFilter.SONGS).getOrNull().orEmpty().mapNotNull {
                when (it) {
                    is SearchResult.Track -> it.song
                    is SearchResult.TopTrack -> it.song
                    else -> null
                }
            }
            TrackMatcher.best(songs, target)?.let { return it }
        }
        return null
    }

    private const val AT_ONCE = 3
}
