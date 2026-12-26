package com.music.bitchord.personal

import androidx.annotation.StringRes
import com.music.bitchord.R
import com.music.bitchord.data.innertube.Innertube
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What to look for on YouTube; [params] is how YouTube writes the choice. */
enum class VideoFilter(@StringRes val title: Int, val params: String?) {
    ALL(R.string.personal_video_all, null),
    VIDEOS(R.string.personal_video_videos, "EgIQAQ=="),
    LONG(R.string.personal_video_long, "EgQQARgC"),
    LIVE(R.string.personal_video_live, "EgJAAQ=="),
    CHANNELS(R.string.personal_video_channels, "EgIQAg=="),
    PLAYLISTS(R.string.personal_video_lists, "EgIQAw=="),
}

/** Rows as far as they have come in. */
data class VideoRows(
    val rows: List<Found> = emptyList(),
    val next: String? = null,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val heading: VideoHeading? = null,
) {
    fun plus(page: VideoPage): VideoRows {
        val known = rows.mapTo(HashSet()) { it.key }
        val fresh = page.rows.filter { it.key !in known }
        // A page with nothing new on it is the end, whatever it promises.
        return copy(rows = rows + fresh, next = page.next.takeIf { fresh.isNotEmpty() }, loading = false, failed = false, heading = heading ?: page.heading)
    }
}

/** Pages of youtube.com, read off the main thread. */
object VideoPages {
    private const val VIDEOS_TAB = "EgZ2aWRlb3PyBgQKAjoA"

    suspend fun search(words: String, filter: VideoFilter, next: String? = null): VideoPage? =
        read { Innertube.webSearch(words, filter.params, next) }

    /** A channel's videos, the newest first, by a `UC…` id; or a playlist's, by any other. */
    suspend fun of(id: String, next: String? = null): VideoPage? = read {
        if (id.startsWith("UC")) Innertube.webBrowse(id, VIDEOS_TAB, next) else Innertube.webBrowse("VL" + id.removePrefix("VL"), null, next)
    }

    private suspend fun read(ask: suspend () -> kotlinx.serialization.json.JsonObject): VideoPage? = Clips.quietly {
        withContext(Dispatchers.Default) { VideoReader.page(ask(), System.currentTimeMillis()) }
    }
}

/** The search of all YouTube, which goes on while its page is away. */
object VideoSearch {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var words = ""
    private var asking: Job? = null

    private val _filter = MutableStateFlow(VideoFilter.ALL)
    val filter = _filter.asStateFlow()

    /** Null while nothing is looked for. */
    private val _found = MutableStateFlow<VideoRows?>(null)
    val found = _found.asStateFlow()

    /** Looks for [query]: at once when it is [submitted], and otherwise when the typing pauses. */
    fun ask(query: String, submitted: Boolean = false) {
        val term = query.trim()
        if (term.isEmpty()) {
            clear()
            return
        }
        if (submitted) PersonalStores.clips.update { it.searched(term) }
        val current = _found.value
        if (term == words && current != null && !current.failed) return
        words = term
        load(if (submitted) 0L else PAUSE_MS)
    }

    fun pick(filter: VideoFilter) {
        if (_filter.value == filter) return
        _filter.value = filter
        if (words.isNotEmpty()) load(0L)
    }

    fun again() = load(0L)

    fun more() {
        val current = _found.value ?: return
        val next = current.next ?: return
        if (current.loading) return
        _found.value = current.copy(loading = true)
        asking = scope.launch {
            val page = VideoPages.search(words, _filter.value, next)
            // A page further on that doesn't come is the end of the list, not of the search.
            _found.value = if (page == null) current.copy(loading = false, next = null) else current.plus(page)
        }
    }

    fun clear() {
        asking?.cancel()
        words = ""
        _found.value = null
    }

    private fun load(pause: Long) {
        asking?.cancel()
        asking = scope.launch {
            delay(pause)
            _found.value = VideoRows(loading = true)
            val page = VideoPages.search(words, _filter.value)
            _found.value = if (page == null) VideoRows(failed = true) else VideoRows().plus(page)
        }
    }

    private const val PAUSE_MS = 600L
}

/** Keeps the followed channels' newest videos up to date. */
object NewVideos {
    private var looking = false

    /** Looks again when the last look is old enough, or [force]d. False when nothing answered. */
    suspend fun refresh(force: Boolean = false): Boolean {
        val store = PersonalStores.clips
        val now = System.currentTimeMillis()
        val channels = store.value.channels.keys
        if (looking || channels.isEmpty() || (!force && now - store.value.checked < EVERY_MS)) return true
        looking = true
        try {
            var answered = false
            // A few at a time: one request a channel, and no hurry.
            channels.chunked(AT_ONCE).forEach { few ->
                coroutineScope { few.map { id -> async { id to VideoPages.of(id) } }.awaitAll() }.forEach { (id, page) ->
                    if (page == null) return@forEach
                    answered = true
                    store.update { it.refreshed(id, page.videos) }
                }
            }
            if (answered) store.update { it.copy(checked = now) }
            return answered
        } finally {
            looking = false
        }
    }

    private const val AT_ONCE = 4
    private const val EVERY_MS = 2 * 3_600_000L
}
