package com.music.bitchord.personal

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A video of youtube.com, which may or may not be music. */
@Serializable
data class Video(
    val id: String,
    val title: String,
    val channel: String = "",
    val channelId: String? = null,
    val art: String? = null,
    val length: String? = null,
    /** "1.2M views", as YouTube words it. */
    val views: String? = null,
    /** "3 days ago", as YouTube words it. */
    val age: String? = null,
    val live: Boolean = false,
    /** Its channel is an artist's own. */
    val artist: Boolean = false,
    /** About when it was put up, or 0 where nobody said. */
    val posted: Long = 0L,
) {
    /** A catalogue song on the channel YouTube makes for its artist: a still cover, with no picture to show. */
    val isTrack: Boolean get() = channel.endsWith(TOPIC)

    /**
     * Whether it counts as music, going by whose channel it is on and by its
     * title. A guess where the title is all there is, so the listener can
     * overrule it: see [ClipBook].
     */
    val isMusic: Boolean
        get() = isTrack || artist || (MUSIC_TITLE.containsMatchIn(title) && length.durationMillis() < LONGEST_SONG_MS)

    fun toSong() = Song(
        videoId = id,
        title = title,
        artist = channel.removeSuffix(TOPIC),
        thumbnailUrl = art,
        durationText = length,
        artistId = channelId,
        isVideo = !isTrack,
    )

    companion object {
        fun of(song: Song) = Video(
            id = song.videoId,
            title = song.title,
            channel = song.artist,
            channelId = song.artistId,
            art = song.thumbnailUrl,
            length = song.durationText,
        )

        private const val TOPIC = " - Topic"
        private const val LONGEST_SONG_MS = 20 * 60_000L
        private val MUSIC_TITLE = Regex(
            """\bofficial\s+(?:\w+\s+)?(?:video|audio|visuali[sz]er)\b|\blyrics?\s+video\b|\blyrics$|[(\[](?:[^)\]]*\s)?(?:lyrics?|audio|visuali[sz]er)[)\]]""",
            RegexOption.IGNORE_CASE,
        )
    }
}

/** One row of a page of youtube.com. */
sealed interface Found {
    val key: String

    data class Clip(val video: Video) : Found {
        override val key get() = video.id
    }

    data class Channel(val id: String, val name: String, val art: String?, val about: String?) : Found {
        override val key get() = id
    }

    /** A playlist or a podcast, which YouTube keeps as a playlist. */
    data class Playlist(val id: String, val title: String, val by: String, val art: String?, val count: String?) : Found {
        override val key get() = id
    }
}

/** Whose page it is: a channel's, or a playlist's, which has no [id] of its own here. */
data class VideoHeading(val name: String, val id: String? = null, val art: String? = null, val about: String? = null)

/** [next] asks for the page after this one, or is null at the end. */
data class VideoPage(val rows: List<Found>, val next: String?, val heading: VideoHeading? = null) {
    val videos: List<Video> get() = rows.mapNotNull { (it as? Found.Clip)?.video }
}

/**
 * Reads what youtube.com answers.
 *
 * Rows are looked for by their kind wherever they are, not by the way to them:
 * the boxes around them change from page to page, and from month to month.
 */
object VideoReader {
    fun page(answer: JsonObject, now: Long): VideoPage {
        val rows = LinkedHashMap<String, Found>()
        var next: String? = null

        fun walk(node: JsonElement?) {
            when (node) {
                is JsonArray -> node.forEach(::walk)
                is JsonObject -> node.forEach { (key, value) ->
                    val row: Found? = when (key) {
                        "videoRenderer", "gridVideoRenderer", "playlistVideoRenderer" -> video(value, now)
                        "channelRenderer" -> channel(value)
                        "lockupViewModel" -> lockup(value, now)
                        "continuationItemRenderer" -> {
                            next = value.at("continuationEndpoint", "continuationCommand", "token").string ?: next
                            null
                        }
                        in LEFT_OUT -> null
                        else -> {
                            walk(value)
                            null
                        }
                    }
                    if (row != null) rows.putIfAbsent(row.key, row)
                }
                else -> Unit
            }
        }
        // Never the heading: it leads to pages of its own.
        ANSWERS.forEach { walk(answer[it]) }
        val heading = heading(answer)
        val named = if (heading?.id == null) {
            rows.values.toList()
        } else {
            // A channel's own page doesn't say on each row whose it is.
            rows.values.map { row ->
                if (row is Found.Clip && row.video.channel.isEmpty()) {
                    Found.Clip(row.video.copy(channel = heading.name, channelId = heading.id))
                } else {
                    row
                }
            }
        }
        return VideoPage(named, next, heading)
    }

    /** The chapters of the video an answer is about; the uploader's own before the ones YouTube made up. */
    fun chapters(answer: JsonObject): List<SongBookmark> {
        val maps = (answer.first("multiMarkersPlayerBarRenderer").at("markersMap") as? JsonArray).orEmpty()
            .mapNotNull { map ->
                val chapters = (map.at("value", "chapters") as? JsonArray).orEmpty().mapNotNull { entry ->
                    val chapter = entry.at("chapterRenderer")
                    val at = chapter.at("timeRangeStartMillis").string?.toLongOrNull() ?: return@mapNotNull null
                    SongBookmark(at, chapter.at("title").text.orEmpty())
                }
                if (chapters.isEmpty()) null else map.at("key").string.orEmpty() to chapters
            }
        return (maps.firstOrNull { it.first.startsWith("DESCRIPTION") } ?: maps.firstOrNull())?.second.orEmpty()
    }

    /** The video [answer], a watch page, is about. Its length is not on the page. */
    fun about(id: String, answer: JsonObject): Video? {
        val title = answer.first("videoPrimaryInfoRenderer").at("title").text?.takeIf { it.isNotBlank() } ?: return null
        val owner = answer.first("videoOwnerRenderer")
        return Video(
            id = id,
            title = title,
            channel = owner.at("title").text.orEmpty(),
            channelId = owner.first("browseId").string,
            art = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
            artist = owner.at("badges").badges().any { "ARTIST" in it },
        )
    }

    /** About when "3 weeks ago" was, or 0 if [age] says no such thing. */
    fun postedAt(age: String?, now: Long): Long {
        val (number, unit) = AGE.find(age.orEmpty())?.destructured ?: return 0L
        return now - number.toLong() * UNITS.getValue(unit.lowercase())
    }

    private fun video(node: JsonElement, now: Long): Found? {
        val id = node.at("videoId").string ?: return null
        val title = node.at("title").text ?: return null
        // Announced, and not there yet.
        if (node.at("upcomingEventData") != null) return null
        val owner = node.at("ownerText") ?: node.at("shortBylineText") ?: node.at("longBylineText")
        val age = node.at("publishedTimeText").text
        return Found.Clip(
            Video(
                id = id,
                title = title,
                channel = owner.text.orEmpty(),
                channelId = owner.first("browseId").string,
                art = node.at("thumbnail", "thumbnails").picture(),
                length = node.at("lengthText").text,
                views = (node.at("shortViewCountText") ?: node.at("viewCountText")).text,
                age = age,
                live = node.at("badges").badges().any { "LIVE" in it },
                artist = node.at("ownerBadges").badges().any { "ARTIST" in it },
                posted = postedAt(age, now),
            ),
        )
    }

    private fun channel(node: JsonElement): Found? {
        val id = node.at("channelId").string ?: return null
        val name = node.at("title").text ?: return null
        val about = listOf(node.at("videoCountText").text, node.at("subscriberCountText").text)
            .firstOrNull { it?.contains("subscriber") == true } ?: node.at("descriptionSnippet").text
        return Found.Channel(id, name, node.at("thumbnail", "thumbnails").picture(), about)
    }

    /** The newer kind of row, which is a video or a list depending on what it says it is. */
    private fun lockup(node: JsonElement, now: Long): Found? {
        val id = node.at("contentId").string ?: return null
        val kind = node.at("contentType").string.orEmpty()
        val about = node.at("metadata", "lockupMetadataViewModel")
        val title = about.at("title").text ?: return null
        val parts = (about.at("metadata", "contentMetadataViewModel", "metadataRows") as? JsonArray).orEmpty()
            .flatMap { (it.at("metadataParts") as? JsonArray).orEmpty() }
            .mapNotNull { it.at("text") }
        val by = parts.firstOrNull { it.first("browseId").string?.startsWith("UC") == true }
        val image = node.at("contentImage")
        val badges = image.all("thumbnailBadgeViewModel").mapNotNull { it.at("text").string }
        val art = image.first("image").at("sources").picture()
        return when {
            kind.endsWith("_VIDEO") -> {
                val texts = parts.filter { it !== by }.mapNotNull { it.text }
                val age = texts.firstOrNull { AGE.containsMatchIn(it) }
                val length = badges.firstOrNull { LENGTH.matches(it) }
                val live = badges.any { it.equals("LIVE", ignoreCase = true) }
                if (length == null && !live && badges.any { it.equals("UPCOMING", true) || it.equals("PREMIERE", true) }) return null
                Found.Clip(
                    Video(
                        id = id,
                        title = title,
                        channel = by.text.orEmpty(),
                        channelId = by.first("browseId").string,
                        art = art,
                        length = length,
                        views = texts.firstOrNull { "view" in it || "watching" in it },
                        age = age,
                        live = live,
                        posted = postedAt(age, now),
                    ),
                )
            }
            kind.endsWith("_PLAYLIST") || kind.endsWith("_PODCAST") -> Found.Playlist(id, title, by.text.orEmpty(), art, badges.firstOrNull())
            else -> null
        }
    }

    private fun heading(answer: JsonObject): VideoHeading? {
        val channel = answer.at("metadata", "channelMetadataRenderer")
        if (channel != null) {
            val name = channel.at("title").string ?: return null
            val about = answer.at("header").first("contentMetadataViewModel").all("text").mapNotNull { it.text }
                .filter { "subscriber" in it || "video" in it }
            return VideoHeading(name, channel.at("externalId").string, channel.at("avatar", "thumbnails").picture(), about.joinToString(" • "))
        }
        return answer.at("metadata", "playlistMetadataRenderer", "title").string?.let { VideoHeading(it) }
    }

    private fun JsonElement?.at(vararg path: String): JsonElement? =
        path.fold(this) { node, key -> (node as? JsonObject)?.get(key) }

    private val JsonElement?.string: String? get() = (this as? JsonPrimitive)?.contentOrNull

    /** A text in any of the three ways YouTube writes one. */
    private val JsonElement?.text: String?
        get() = at("simpleText").string ?: at("content").string
            ?: (at("runs") as? JsonArray)?.joinToString("") { it.at("text").string.orEmpty() }

    private fun JsonElement?.badges(): List<String> = all("style").mapNotNull { it.string }

    /** The largest of several sizes of one picture. */
    private fun JsonElement?.picture(): String? = (this as? JsonArray)
        ?.maxByOrNull { it.at("width").string?.toIntOrNull() ?: 0 }
        .at("url").string
        ?.let { if (it.startsWith("//")) "https:$it" else it }

    /** Everything called [name] anywhere under here, in its order. */
    private fun JsonElement?.all(name: String): List<JsonElement> = buildList {
        fun walk(node: JsonElement?) {
            when (node) {
                is JsonArray -> node.forEach(::walk)
                is JsonObject -> node.forEach { (key, value) -> if (key == name) add(value) else walk(value) }
                else -> Unit
            }
        }
        walk(this@all)
    }

    private fun JsonElement?.first(name: String): JsonElement? {
        when (this) {
            is JsonArray -> forEach { node -> node.first(name)?.let { return it } }
            is JsonObject -> forEach { (key, value) -> (if (key == name) value else value.first(name))?.let { return it } }
            else -> Unit
        }
        return null
    }

    /** Where an answer keeps its rows: a first page, and the ones after it. */
    private val ANSWERS = listOf("contents", "onResponseReceivedCommands", "onResponseReceivedActions")

    /** Shorts, which are no use to listen to, and menus, which name videos again. */
    private val LEFT_OUT = setOf("reelShelfRenderer", "gridShelfViewModel", "shortsLockupViewModel", "menu")

    private val LENGTH = Regex("""\d+(?::\d\d)+""")
    private val AGE = Regex("""(\d+) (second|minute|hour|day|week|month|year)s? ago""", RegexOption.IGNORE_CASE)
    private val UNITS = mapOf(
        "second" to 1_000L,
        "minute" to 60_000L,
        "hour" to 3_600_000L,
        "day" to 86_400_000L,
        "week" to 7 * 86_400_000L,
        "month" to 30 * 86_400_000L,
        "year" to 365 * 86_400_000L,
    )
}
