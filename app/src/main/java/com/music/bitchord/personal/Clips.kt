package com.music.bitchord.personal

import com.music.bitchord.data.innertube.Innertube
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import java.util.concurrent.ConcurrentHashMap

/** A channel of youtube.com the listener follows, with its newest videos as they were at the last look. */
@Serializable
data class FollowedChannel(
    val id: String,
    val name: String,
    val art: String? = null,
    val videos: List<Video> = emptyList(),
)

/** What is known of the videos of youtube.com: which ones aren't music, and which channels are followed. */
@Serializable
data class ClipBook(
    /**
     * The clips: videos that were played or queued here and aren't music. What
     * is in here stays out of the history that mixes, charts and suggestions
     * are made from. The last one added is the last one in.
     */
    val clips: Map<String, Video> = emptyMap(),
    /** Videos the listener said are music, whatever their title looks like. */
    val music: Set<String> = emptySet(),
    val channels: Map<String, FollowedChannel> = emptyMap(),
    /** Words looked for on YouTube, the newest first. */
    val searches: List<String> = emptyList(),
    /** When the followed channels were last looked at. */
    val checked: Long = 0L,
) {
    /** Takes in those of [videos] that aren't music. */
    fun with(videos: List<Video>): ClipBook {
        val found = videos.filterNot { it.isMusic || it.id in music }
        if (found.isEmpty()) return this
        val all = LinkedHashMap(clips)
        found.forEach {
            all.remove(it.id)
            all[it.id] = it
        }
        val over = all.size - MAX_CLIPS
        if (over > 0) all.keys.take(over).forEach { all.remove(it) }
        return copy(clips = all)
    }

    /** What the listener says about [video], which no guess changes after. */
    fun counted(video: Video, asMusic: Boolean): ClipBook =
        if (asMusic) copy(clips = clips - video.id, music = music + video.id) else copy(clips = clips + (video.id to video), music = music - video.id)

    fun searched(words: String): ClipBook {
        val term = words.trim()
        if (term.isEmpty()) return this
        return copy(searches = (listOf(term) + searches.filterNot { it.equals(term, ignoreCase = true) }).take(MAX_SEARCHES))
    }

    fun following(channel: FollowedChannel, on: Boolean): ClipBook =
        copy(channels = if (on) channels + (channel.id to channel) else channels - channel.id)

    /** Takes in what a followed channel shows now; when a video was put up stays as first read, which is the closest. */
    fun refreshed(channelId: String, found: List<Video>): ClipBook {
        val channel = channels[channelId] ?: return this
        val known = channel.videos.associateBy { it.id }
        val now = found.take(PER_CHANNEL).map { video -> known[video.id]?.let { video.copy(posted = it.posted) } ?: video }
        return copy(channels = channels + (channelId to channel.copy(videos = now)))
    }

    /** The newest videos of every followed channel. */
    val newest: List<Video>
        get() = channels.values.flatMap { it.videos }.distinctBy { it.id }.sortedByDescending { it.posted }

    internal companion object {
        const val MAX_CLIPS = 1_500
        const val MAX_SEARCHES = 12
        const val PER_CHANNEL = 15
    }
}

/** How far a clip was heard. */
@Serializable
data class ClipMark(val ms: Long, val length: Long, val at: Long) {
    val part: Float get() = if (length <= 0L) 0f else (ms.toFloat() / length).coerceIn(0f, 1f)

    /** Where to go on from, or null where starting over is as good: a short clip, or one barely begun or all but over. */
    val resume: Long?
        get() = (ms - STEP_BACK_MS).takeIf { length >= LONG_MS && ms >= BEGUN_MS && part < DONE }

    internal companion object {
        const val LONG_MS = 5 * 60_000L
        const val BEGUN_MS = 30_000L
        const val STEP_BACK_MS = 3_000L
        const val DONE = 0.95f
    }
}

/** Kept apart from [ClipBook], since it is written every few seconds while a clip plays. */
@Serializable
data class ClipMarks(val marks: Map<String, ClipMark> = emptyMap()) {
    fun with(id: String, mark: ClipMark): ClipMarks {
        val all = marks + (id to mark)
        if (all.size <= MAX) return ClipMarks(all)
        return ClipMarks(all.entries.sortedByDescending { it.value.at }.take(MAX).associate { it.key to it.value })
    }

    internal companion object {
        const val MAX = 200
    }
}

/** The videos that aren't music: what the rest of the app asks about them. */
object Clips {
    private val chapters = ConcurrentHashMap<String, List<SongBookmark>>()

    val book: ClipBook get() = PersonalStores.clips.value

    /** Whether this is a clip: a video, and not music. */
    fun has(id: String?): Boolean = id != null && id in book.clips

    /** [videos] as songs to play or queue, remembering which of them are clips. */
    fun songs(videos: List<Video>): List<Song> {
        PersonalStores.clips.update { it.with(videos) }
        return videos.map { it.toSong() }
    }

    fun count(song: Song, asMusic: Boolean) = PersonalStores.clips.update { it.counted(Video.of(song), asMusic) }

    fun resumeAt(id: String?): Long? = if (has(id)) PersonalStores.clipMarks.value.marks[id]?.resume else null

    fun mark(id: String, ms: Long, length: Long) {
        // A broadcast has no length, and nothing to go back to.
        if (length <= 0L || Personal.privateSession.value) return
        PersonalStores.clipMarks.update { it.with(id, ClipMark(ms, length, System.currentTimeMillis())) }
    }

    /** The clips begun and not finished, the last one heard first. */
    fun unfinished(book: ClipBook, marks: ClipMarks): List<Pair<Video, ClipMark>> = marks.marks.entries
        .filter { it.value.resume != null }
        .sortedByDescending { it.value.at }
        .mapNotNull { (id, mark) -> book.clips[id]?.let { it to mark } }

    suspend fun chaptersOf(id: String): List<SongBookmark> {
        chapters[id]?.let { return it }
        val answer = quietly { Innertube.webNext(id) } ?: return emptyList()
        return VideoReader.chapters(answer).also { chapters[id] = it }
    }

    /**
     * A link to youtube.com itself, as a song to play: what its page says of
     * it, as it may be in no music catalogue. Null for music, which the
     * catalogue knows better.
     */
    suspend fun fromLink(id: String): Song? {
        val answer = quietly { Innertube.webNext(id) } ?: return null
        chapters[id] = VideoReader.chapters(answer)
        val video = VideoReader.about(id, answer) ?: return null
        return songs(listOf(video)).first().takeIf { has(id) }
    }

    /** [ask]'s answer, or null when it fails for any reason but being called off. */
    internal suspend fun <T> quietly(ask: suspend () -> T): T? = try {
        ask()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
