package com.music.bitchord.personal

import com.music.bitchord.data.model.Song
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.random.Random

/** One song of the listening history, with the days it was heard on. */
data class PlayedSong(
    val song: Song,
    val ms: Long,
    val plays: Int,
    val lastPlayed: Long,
    /** Plays by day; a day it was only heard in passing counts none. */
    val days: Map<LocalDate, Int>,
    /** Plays by quarter of the day, night first. See [dayPart]. */
    val parts: Map<Int, Int> = emptyMap(),
) {
    val firstDay: LocalDate? get() = days.keys.minOrNull()
    val lastDay: LocalDate? get() = days.keys.maxOrNull()

    fun playsSince(day: LocalDate): Int = days.entries.sumOf { if (it.key >= day) it.value else 0 }
}

/** Night, morning, afternoon, evening: six hours each from midnight. */
internal fun dayPart(hour: Int): Int = (hour / 6).coerceIn(0, 3)

/** The self-filling playlists that are always there. */
enum class SmartList(val id: String) {
    REPEAT("repeat"),
    FAVOURITES("favourites"),
    TOP_RATED("rated"),
    FORGOTTEN("forgotten"),
    DISCOVERED("discovered"),
    NOW("now"),
    ON_THIS_DAY("day"),
}

enum class SmartOrder { MOST_PLAYED, RECENT, OLDEST, RATING, SHUFFLED }

/**
 * A self-filling playlist of the listener's own: every condition that is set
 * has to hold.
 */
@Serializable
data class SmartRule(
    val id: String,
    val name: String,
    val minRating: Int = 0,
    val tag: String? = null,
    val artist: String = "",
    val minPlays: Int = 0,
    /** Heard within this many days, or 0 for any time. */
    val heardWithinDays: Int = 0,
    /** Not heard for this many days, or 0 for no matter. */
    val restedDays: Int = 0,
    val order: SmartOrder = SmartOrder.MOST_PLAYED,
    val limit: Int = 100,
)

@Serializable
data class SmartRules(val rules: List<SmartRule> = emptyList())

/** Fills the self-filling playlists out of the listening history and the song book. */
class SmartPlaylists(
    private val history: List<PlayedSong>,
    private val book: SongBook,
    private val today: LocalDate,
    private val hour: Int,
) {
    fun songs(list: SmartList): List<Song> =
        if (list == SmartList.TOP_RATED) topRated() else fromHistory(list)

    private fun topRated(): List<Song> = book.notes.values.filter { it.rating >= 4 && !it.never }
        .sortedWith(compareByDescending<SongNote> { it.rating }.thenByDescending { it.changed })
        .map { it.toSong() }
        .take(LIMIT)

    private fun fromHistory(list: SmartList): List<Song> = when (list) {
        SmartList.TOP_RATED -> emptyList()
        SmartList.REPEAT -> {
            val since = today.minusDays(30)
            history.map { it to it.playsSince(since) }
                .filter { it.second >= 2 }
                .sortedWith(compareByDescending<Pair<PlayedSong, Int>> { it.second }.thenByDescending { it.first.lastPlayed })
                .map { it.first }
        }
        SmartList.FAVOURITES -> history.filter { it.plays >= 3 }
            .sortedWith(compareByDescending<PlayedSong> { it.plays }.thenByDescending { it.ms })
        SmartList.FORGOTTEN -> {
            val before = today.minusDays(45)
            history.filter { it.plays >= 4 && (it.lastDay ?: today) < before }.sortedByDescending { it.plays }
        }
        SmartList.DISCOVERED -> {
            val since = today.minusDays(30)
            history.filter { it.plays >= 1 && (it.firstDay ?: LocalDate.MIN) >= since }.sortedByDescending { it.firstDay }
        }
        SmartList.NOW -> {
            // What this part of the day usually sounds like, in a new order each day.
            val part = dayPart(hour)
            history.filter { (it.parts[part] ?: 0) >= 1 }
                .sortedByDescending { played ->
                    val here = played.parts[part] ?: 0
                    here * here.toDouble() / played.parts.values.sum().coerceAtLeast(1)
                }
                .take(NOW_POOL)
                .shuffled(Random(today.toEpochDay() * 4 + part))
        }
        SmartList.ON_THIS_DAY -> memories().flatMap { it.songs }.distinctBy { it.song.videoId }
    }.asSequence().map { it.song }.filterNot { book.notes[it.videoId]?.never == true }.take(LIMIT).toList()

    /** What was playing on this date before: a month, half a year and each whole year ago. */
    fun memories(): List<Memory> {
        val spans = listOf(1L, 6L) + (1L..10L).map { it * 12 }
        return spans.mapNotNull { months ->
            val day = today.minusMonths(months)
            // A day either side, for the evening before that ran past midnight.
            val near = setOf(day.minusDays(1), day, day.plusDays(1))
            val songs = history
                .mapNotNull { played ->
                    val plays = played.days.entries.sumOf { if (it.key in near) it.value.coerceAtLeast(0) else 0 }
                    if (plays > 0) played to plays else null
                }
                .sortedByDescending { it.second }
                .map { it.first }
                .take(MEMORY_SONGS)
            if (songs.isEmpty()) null else Memory(months.toInt(), day, songs)
        }
    }

    data class Memory(val monthsAgo: Int, val day: LocalDate, val songs: List<PlayedSong>)

    fun songs(rule: SmartRule): List<Song> {
        val played = history.associateBy { it.song.videoId }
        // Rated and tagged songs count even when they were never played here.
        val pool = LinkedHashMap<String, Song>()
        history.forEach { pool[it.song.videoId] = it.song }
        book.notes.values.forEach { pool.putIfAbsent(it.id, it.toSong()) }
        val artist = rule.artist.trim().lowercase(Locale.ROOT)
        val found = pool.values.filter { song ->
            val note = book.notes[song.videoId]
            val heard = played[song.videoId]
            val rested = heard?.lastDay?.let { ChronoUnit.DAYS.between(it, today) }
            note?.never != true &&
                (note?.rating ?: 0) >= rule.minRating &&
                (rule.tag == null || rule.tag in note?.tags.orEmpty()) &&
                (artist.isEmpty() || artist in song.artist.lowercase(Locale.ROOT)) &&
                (heard?.plays ?: 0) >= rule.minPlays &&
                (rule.heardWithinDays == 0 || (rested != null && rested <= rule.heardWithinDays)) &&
                (rule.restedDays == 0 || rested == null || rested >= rule.restedDays)
        }
        val last = { song: Song -> played[song.videoId]?.lastPlayed ?: 0L }
        return when (rule.order) {
            SmartOrder.MOST_PLAYED -> found.sortedByDescending { played[it.videoId]?.plays ?: 0 }
            SmartOrder.RECENT -> found.sortedByDescending(last)
            SmartOrder.OLDEST -> found.sortedBy(last)
            SmartOrder.RATING -> found.sortedByDescending { book.notes[it.videoId]?.rating ?: 0 }
            SmartOrder.SHUFFLED -> found.shuffled(Random(today.toEpochDay()))
        }.take(rule.limit.coerceIn(1, LIMIT))
    }

    companion object {
        const val LIMIT = 500
        private const val NOW_POOL = 80
        private const val MEMORY_SONGS = 30

        /** The [count] songs played most over the last weeks, topped up from all time. */
        fun most(history: List<PlayedSong>, count: Int, today: LocalDate = LocalDate.now()): List<Song> {
            val since = today.minusDays(60)
            val lately = history.map { it to it.playsSince(since) }.filter { it.second >= 2 }.sortedByDescending { it.second }.map { it.first }
            return (lately + history.filter { it.plays >= 3 }.sortedByDescending { it.plays })
                .distinctBy { it.song.videoId }.take(count).map { it.song }
        }

        /** Under `local:` like every page this device fills by itself. */
        const val PREFIX = "local:smart:"
        private const val RULE = "rule:"
        private const val TAG = "tag:"

        fun browseId(list: SmartList) = PREFIX + list.id
        fun browseId(rule: SmartRule) = PREFIX + RULE + rule.id
        fun tagBrowseId(tag: String) = PREFIX + TAG + tag

        fun isSmart(browseId: String?): Boolean = browseId?.startsWith(PREFIX) == true

        fun listOf(browseId: String): SmartList? =
            browseId.removePrefix(PREFIX).let { id -> SmartList.entries.firstOrNull { it.id == id } }

        fun ruleIdOf(browseId: String): String? =
            browseId.removePrefix(PREFIX).takeIf { it.startsWith(RULE) }?.removePrefix(RULE)

        fun tagOf(browseId: String): String? =
            browseId.removePrefix(PREFIX).takeIf { it.startsWith(TAG) }?.removePrefix(TAG)
    }
}

/** Reads one of the pages above, or null when [browseId] names none. */
fun SmartPlaylists.songsOf(browseId: String, rules: SmartRules): List<Song>? {
    SmartPlaylists.listOf(browseId)?.let { return songs(it) }
    SmartPlaylists.ruleIdOf(browseId)?.let { id -> return rules.rules.firstOrNull { it.id == id }?.let(::songs) }
    SmartPlaylists.tagOf(browseId)?.let { tag ->
        return songs(SmartRule(id = "", name = tag, tag = tag, order = SmartOrder.RATING, limit = SmartPlaylists.LIMIT))
    }
    return null
}
